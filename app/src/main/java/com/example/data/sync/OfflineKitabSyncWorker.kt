package com.example.data.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.local.CachedKitabEntryEntity
import com.example.data.local.CachedPageTranslationEntity
import com.example.data.local.ChatRepository
import com.example.data.local.KitabCatalogData
import com.example.data.local.OfflineSyncPreferences
import com.example.data.local.SyncedJsonSourceEntity
import com.example.data.local.TurathDatabase
import com.example.data.remote.MalayTranslationRepository
import com.example.data.remote.TautHadisStudioSyncRepository
import com.example.data.remote.TurathRepository
import com.example.ui.model.KitabBookStructure
import com.example.ui.model.TurathPageContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.TimeUnit

/**
 * Background CoroutineWorker that downloads genuine book structures (volumes/TOC)
 * and real Arabic page content from Turath.io (api.turath.io + files.turath.io CDN),
 * plus verified open Malay translations, and optional custom JSON/IndexedDB sources.
 */
class OfflineKitabSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = OfflineSyncPreferences.getInstance(applicationContext)
        val dao = TurathDatabase.getInstance(applicationContext).turathDao()
        val chatRepository = ChatRepository(dao)
        val studioSyncRepo = TautHadisStudioSyncRepository()
        val rawStudioUrl = inputData.getString(KEY_STUDIO_URL)
            ?.takeIf { it.isNotBlank() }
            ?: prefs.getSnapshot().studioBaseUrl
        val normalizedApiBase = studioSyncRepo.normalizeBaseUrl(rawStudioUrl)
        val turathRepo = TurathRepository(baseUrlProvider = { normalizedApiBase })
        val effectiveApiBase = turathRepo.getBaseUrl()
        val translationRepo = MalayTranslationRepository()

        val catalog = KitabCatalogData.all110Kitab
        val totalCatalog = catalog.size

        try {
            reportProgress(
                prefs = prefs,
                percent = 2,
                completedKitab = 0,
                totalKitab = totalCatalog,
                status = "Menyambung ke $effectiveApiBase untuk memuat turun $totalCatalog kitab…"
            )

            // Phase 1: Seed 110 starter catalog entries so offline library browsing is always available
            val existingCount = chatRepository.getCachedBookCountOnce()
            if (existingCount < totalCatalog) {
                chatRepository.insertCachedEntries(KitabCatalogData.getStarterEntriesForDatabase())
            }

            // Phase 2: Only scan custom non-Turath HTTP URLs for IndexedDB / JSON dumps
            var customImportedRecords = 0
            val isDefaultTurathHost = effectiveApiBase.contains("api.turath.io", ignoreCase = true) ||
                effectiveApiBase.contains("files.turath.io", ignoreCase = true)

            if (!isDefaultTurathHost) {
                val discovery = studioSyncRepo.discoverLinkedSources(rawStudioUrl)
                prefs.updateSyncProgress(
                    percent = 5,
                    statusMessage = discovery.diagnosticMessage,
                    diagnosticMessage = discovery.diagnosticMessage
                )
                if (discovery.discoveredLinks.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    chatRepository.upsertSyncedJsonSources(
                        discovery.discoveredLinks.map { link ->
                            SyncedJsonSourceEntity(
                                url = link.url,
                                fileName = link.fileName,
                                sourceType = link.sourceType,
                                status = "DISCOVERED",
                                recordCount = 0,
                                syncedAt = now
                            )
                        }
                    )

                    val queue = ArrayDeque(discovery.discoveredLinks.map { it.url to it.sourceType })
                    val visited = mutableSetOf<String>()

                    while (queue.isNotEmpty() && visited.size < MAX_STUDIO_JSON_FILES) {
                        val (url, srcType) = queue.removeFirst()
                        if (!visited.add(url)) continue
                        val fileName = url.substringAfterLast('/').substringBefore('?').ifBlank { "data.json" }

                        val downloadResult = studioSyncRepo.downloadAndParseJsonUrl(url)
                        downloadResult.onSuccess { bundle ->
                            if (bundle.structures.isNotEmpty()) {
                                chatRepository.saveBookStructures(bundle.structures)
                            }
                            if (bundle.entries.isNotEmpty()) {
                                chatRepository.insertCachedEntries(bundle.entries)
                            }
                            if (bundle.translations.isNotEmpty()) {
                                chatRepository.savePageTranslations(bundle.translations)
                            }
                            customImportedRecords += bundle.totalRecords
                            chatRepository.upsertSyncedJsonSource(
                                SyncedJsonSourceEntity(
                                    url = url,
                                    fileName = fileName,
                                    sourceType = srcType,
                                    status = "DOWNLOADED",
                                    recordCount = bundle.totalRecords,
                                    lastError = "",
                                    syncedAt = System.currentTimeMillis()
                                )
                            )
                            bundle.childJsonUrls.forEach { childUrl ->
                                if (childUrl !in visited) queue.addLast(childUrl to "KITAB_JSON")
                            }
                        }.onFailure { err ->
                            chatRepository.upsertSyncedJsonSource(
                                SyncedJsonSourceEntity(
                                    url = url,
                                    fileName = fileName,
                                    sourceType = srcType,
                                    status = "FAILED",
                                    recordCount = 0,
                                    lastError = err.message ?: "Gagal memuat turun fail JSON",
                                    syncedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
            }

            // Phase 3: Download real structures (volumes/TOC) + real Arabic pages + verified Malay translations
            val batchSize = 4
            var processedBooks = 0
            var newlyDownloadedBooks = 0
            var failedBooks = 0
            var totalPagesDownloaded = 0

            for (chunk in catalog.chunked(batchSize)) {
                val batchResults = coroutineScope {
                    chunk.map { item ->
                        async(Dispatchers.IO) {
                            val bookId = item.turathBookIdHint

                            val existingEntries = chatRepository.getCachedEntriesForBook(bookId)
                            val realExistingPages = existingEntries.filter {
                                it.sourceUrl.isNotBlank() && it.arabicExcerpt.length > 80
                            }
                            val existingStructure = chatRepository.getBookStructure(bookId)
                            val hasVerifiedStructure = existingStructure != null &&
                                existingStructure.isRemoteVerified &&
                                existingStructure.volumes.isNotEmpty() &&
                                existingStructure.tocTree.none { it.id.startsWith("fb_") }

                            if (hasVerifiedStructure && realExistingPages.size >= MIN_REAL_PAGES_PER_BOOK) {
                                turathRepo.registerResolvedBookId(bookId, existingStructure!!.resolvedBookId)
                                return@async BookSyncResult(
                                    entries = emptyList(),
                                    translations = emptyList(),
                                    hasRealContent = true,
                                    hasVerifiedStructure = true,
                                    pagesFetched = 0
                                )
                            }

                            // Step A: Resolve verified book structure (volumes + TOC)
                            var activeStructure: KitabBookStructure? = if (hasVerifiedStructure) {
                                turathRepo.registerResolvedBookId(bookId, existingStructure!!.resolvedBookId)
                                existingStructure
                            } else {
                                runCatching {
                                    val fetched = turathRepo.getBookStructure(bookId, item)
                                    if (fetched.isRemoteVerified) {
                                        chatRepository.saveBookStructure(
                                            structure = fetched,
                                            sourceUrl = "${TurathRepository.WEB_APP_BASE_URL}/book/${fetched.resolvedBookId}"
                                        )
                                    }
                                    fetched
                                }.onFailure {
                                    if (it is CancellationException) throw it
                                }.getOrNull()
                            }

                            val effectiveBookId = activeStructure?.resolvedBookId ?: bookId
                            turathRepo.registerResolvedBookId(bookId, effectiveBookId)

                            // Step B: Download genuine Arabic pages via fast files.turath.io CDN JSON (<= 8 MB)
                            // with graceful fallback to api.turath.io/page API for large multi-volume books.
                            val fetchedPages = mutableListOf<TurathPageContent>()
                            val cdnPayload = runCatching {
                                turathRepo.fetchBookPagesFromCdnJson(
                                    bookId = effectiveBookId,
                                    maxPagesToExtract = PAGES_FROM_CDN_JSON
                                )
                            }.onFailure {
                                if (it is CancellationException) throw it
                            }.getOrNull()

                            if (cdnPayload != null) {
                                val (cdnInfo, cdnPages) = cdnPayload
                                if (cdnInfo != null && activeStructure?.isRemoteVerified != true) {
                                    val verifiedStruct = KitabBookStructure(
                                        bookId = bookId,
                                        resolvedBookId = cdnInfo.bookId,
                                        titleArabic = cdnInfo.titleArabic.ifBlank { item.titleArabic },
                                        titleMalay = item.titleMalay,
                                        author = cdnInfo.authorArabic.ifBlank { item.author },
                                        totalPages = cdnInfo.totalPages.coerceAtLeast(1),
                                        tocTree = cdnInfo.tocTree,
                                        volumes = cdnInfo.volumes,
                                        flatToc = flattenToc(cdnInfo.tocTree),
                                        isRemoteVerified = cdnInfo.totalPages > 1 || cdnInfo.tocTree.isNotEmpty()
                                    )
                                    if (verifiedStruct.isRemoteVerified) {
                                        chatRepository.saveBookStructure(
                                            structure = verifiedStruct,
                                            sourceUrl = "${TurathRepository.FILES_CDN_BASE_URL}/books-v3/${cdnInfo.bookId}.json"
                                        )
                                        activeStructure = verifiedStruct
                                    }
                                }
                                fetchedPages.addAll(cdnPages)
                            }

                            if (fetchedPages.isEmpty()) {
                                val maxPg = (activeStructure?.totalPages ?: 1).coerceAtLeast(1)
                                val targetPages = (1..minOf(FALLBACK_API_PAGES_PER_BOOK, maxPg)).toList()
                                val apiPages = coroutineScope {
                                    targetPages.map { pg ->
                                        async(Dispatchers.IO) {
                                            runCatching { turathRepo.getPage(effectiveBookId, pg).getOrNull() }
                                                .onFailure { if (it is CancellationException) throw it }
                                                .getOrNull()
                                        }
                                    }.awaitAll().filterNotNull()
                                }
                                fetchedPages.addAll(apiPages)
                            }

                            val page1Arabic = fetchedPages.firstOrNull { it.pageNumber == 1 }?.text
                                ?: fetchedPages.firstOrNull()?.text
                                ?: item.starterArabicExcerpt

                            // Step C: Fetch verified Malay translations for books with open scholarly editions
                            val verifiedTranslations = runCatching {
                                translationRepo.fetchInitialOfflineTranslationsForBook(
                                    item = item,
                                    page1ArabicText = page1Arabic
                                )
                            }.onFailure {
                                if (it is CancellationException) throw it
                            }.getOrDefault(emptyList())

                            val transMap = verifiedTranslations.associateBy { it.pageNumber }

                            val entriesToPersist = fetchedPages.map { pg ->
                                val trans = transMap[pg.pageNumber]
                                CachedKitabEntryEntity(
                                    bookId = bookId,
                                    moduleId = item.module.id,
                                    bookTitle = item.titleMalay,
                                    bookTitleArabic = pg.bookTitle.ifBlank { item.titleArabic },
                                    authorName = pg.authorName.ifBlank { item.author },
                                    pageNumber = pg.pageNumber,
                                    volume = pg.volume.ifBlank { "1" },
                                    heading = pg.heading,
                                    arabicExcerpt = pg.text,
                                    malaySummary = item.starterMalaySummary,
                                    malayTranslation = trans?.malayTranslation.orEmpty(),
                                    translationSource = trans?.sourceLabel.orEmpty(),
                                    keywords = item.keywords,
                                    sourceUrl = pg.turathUrl.ifBlank { "${TurathRepository.WEB_APP_BASE_URL}/book/$effectiveBookId/${pg.pageNumber}" }
                                )
                            }

                            val structureOk = activeStructure?.isRemoteVerified == true
                            val contentOk = entriesToPersist.isNotEmpty() || realExistingPages.isNotEmpty()
                            BookSyncResult(
                                entries = entriesToPersist,
                                translations = verifiedTranslations,
                                hasRealContent = contentOk,
                                hasVerifiedStructure = structureOk,
                                pagesFetched = entriesToPersist.size
                            )
                        }
                    }.awaitAll()
                }

                val entriesToSave = batchResults.flatMap { it.entries }
                val translationsToSave = batchResults.flatMap { it.translations }
                newlyDownloadedBooks += batchResults.count { it.hasRealContent }
                failedBooks += batchResults.count { !it.hasRealContent }
                totalPagesDownloaded += batchResults.sumOf { it.pagesFetched }

                if (entriesToSave.isNotEmpty()) {
                    chatRepository.insertCachedEntries(entriesToSave)
                }
                if (translationsToSave.isNotEmpty()) {
                    chatRepository.savePageTranslations(translationsToSave)
                }

                processedBooks += chunk.size
                val overallPercent = (5 + ((processedBooks.toFloat() / totalCatalog.coerceAtLeast(1)) * 95f))
                    .toInt()
                    .coerceIn(5, 99)

                reportProgress(
                    prefs = prefs,
                    percent = overallPercent,
                    completedKitab = newlyDownloadedBooks,
                    totalKitab = totalCatalog,
                    status = "Memuat turun kitab Turath.io ($processedBooks/$totalCatalog · $newlyDownloadedBooks berjaya · +$totalPagesDownloaded halaman): ${chunk.lastOrNull()?.titleMalay.orEmpty()}"
                )
            }

            val finalDownloadedBooks = chatRepository.getDownloadedBookCountOnce()
            val finalVerifiedStructures = chatRepository.getVerifiedStructuredBookCountOnce()
            val finalTranslated = chatRepository.getTranslatedBookCountOnce()

            // Honesty check: if ZERO books actually downloaded real content, fail & retry instead of faking 100%!
            if (finalDownloadedBooks == 0 && finalVerifiedStructures == 0) {
                val errMsg = "Gagal memuat turun isi kitab daripada $effectiveApiBase. Sila pastikan sambungan internet aktif dan cuba semula."
                prefs.updateSyncProgress(
                    percent = 0,
                    statusMessage = errMsg,
                    diagnosticMessage = errMsg,
                    isComplete = false
                )
                return if (runAttemptCount < 5 && prefs.getSnapshot().backgroundDownloadEnabled) {
                    Result.retry()
                } else {
                    Result.failure(workDataOf(PROGRESS_STATUS to errMsg))
                }
            }

            val actualPct = ((finalDownloadedBooks.toFloat() / totalCatalog.coerceAtLeast(1)) * 100f)
                .toInt()
                .coerceIn(1, 100)
            val isTrulyComplete = finalDownloadedBooks >= (totalCatalog * 0.85f).toInt()
            val finalStatus = buildString {
                if (isTrulyComplete) {
                    append("Selesai! ")
                } else {
                    append("Separa selesai ($actualPct%): ")
                }
                append("$finalDownloadedBooks/$totalCatalog kitab mengandungi teks sebenar · $finalVerifiedStructures struktur jilid/bab penuh")
                if (customImportedRecords > 0) {
                    append(" · $customImportedRecords rekod JSON tersuai")
                }
                if (failedBooks > 0) {
                    append(" · $failedBooks gagal dimuat")
                }
                append(" · $finalTranslated kitab terjemahan BM rasmi.")
            }

            prefs.updateSyncProgress(
                percent = if (isTrulyComplete) 100 else actualPct,
                statusMessage = finalStatus,
                diagnosticMessage = finalStatus,
                isComplete = isTrulyComplete
            )
            setProgress(
                workDataOf(
                    PROGRESS_PERCENT to if (isTrulyComplete) 100 else actualPct,
                    PROGRESS_COMPLETED to finalDownloadedBooks,
                    PROGRESS_TOTAL to totalCatalog,
                    PROGRESS_STATUS to finalStatus
                )
            )
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Offline sync worker interrupted; scheduling background retry", e)
            val currentDownloaded = runCatching { chatRepository.getDownloadedBookCountOnce() }.getOrDefault(0)
            val pct = ((currentDownloaded.toFloat() / totalCatalog.coerceAtLeast(1)) * 100f).toInt().coerceIn(0, 99)
            prefs.updateSyncProgress(
                percent = pct,
                statusMessage = "Muat turun tergendala ($pct%). Akan disambung automatik apabila internet stabil.",
                isComplete = false
            )
            return if (runAttemptCount < 6 && prefs.getSnapshot().backgroundDownloadEnabled) {
                Result.retry()
            } else {
                Result.failure(workDataOf(PROGRESS_STATUS to (e.localizedMessage ?: "Ralat rangkaian.")))
            }
        }
    }

    private data class BookSyncResult(
        val entries: List<CachedKitabEntryEntity>,
        val translations: List<CachedPageTranslationEntity>,
        val hasRealContent: Boolean,
        val hasVerifiedStructure: Boolean,
        val pagesFetched: Int
    )

    private fun flattenToc(items: List<com.example.ui.model.KitabTocItem>): List<com.example.ui.model.KitabTocItem> {
        val out = mutableListOf<com.example.ui.model.KitabTocItem>()
        fun walk(list: List<com.example.ui.model.KitabTocItem>) {
            for (item in list) {
                out.add(item)
                if (item.children.isNotEmpty()) walk(item.children)
            }
        }
        walk(items)
        return out
    }

    private suspend fun reportProgress(
        prefs: OfflineSyncPreferences,
        percent: Int,
        completedKitab: Int,
        totalKitab: Int,
        status: String
    ) {
        prefs.updateSyncProgress(percent = percent, statusMessage = status)
        setProgress(
            workDataOf(
                PROGRESS_PERCENT to percent,
                PROGRESS_COMPLETED to completedKitab,
                PROGRESS_TOTAL to totalKitab,
                PROGRESS_STATUS to status
            )
        )
    }

    companion object {
        private const val TAG = "OfflineKitabSyncWorker"
        const val UNIQUE_WORK_NAME = "tauthadis_full_offline_sync_worker"
        const val KEY_STUDIO_URL = "studio_url"
        const val PROGRESS_PERCENT = "progress_percent"
        const val PROGRESS_COMPLETED = "progress_completed"
        const val PROGRESS_TOTAL = "progress_total"
        const val PROGRESS_STATUS = "progress_status"
        private const val MAX_STUDIO_JSON_FILES = 250
        private const val MIN_REAL_PAGES_PER_BOOK = 3
        private const val PAGES_FROM_CDN_JSON = 15
        private const val FALLBACK_API_PAGES_PER_BOOK = 5

        fun enqueueSync(
            context: Context,
            studioBaseUrl: String,
            forceRestart: Boolean = false
        ) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<OfflineKitabSyncWorker>()
                .setConstraints(constraints)
                .setInputData(workDataOf(KEY_STUDIO_URL to studioBaseUrl))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()

            val policy = if (forceRestart) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, policy, request)
        }

        fun cancelSync(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
