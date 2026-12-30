package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.data.local.BundledAssetsImporter
import com.example.data.local.CachedKitabEntryEntity
import com.example.data.local.ChatRepository
import com.example.data.local.KitabCatalogData
import com.example.data.local.OfflineSyncPreferences
import com.example.data.local.OfflineSyncSettings
import com.example.data.local.SyncedJsonSourceEntity
import com.example.data.remote.TautHadisStudioSyncRepository
import com.example.data.sync.OfflineKitabSyncWorker
import com.example.ui.model.KitabModuleCategory
import com.example.ui.model.OfflineDownloadProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ModuleCacheStat(
    val module: KitabModuleCategory,
    val totalKitab: Int,
    val cachedKitab: Int
)

data class SettingsDatabaseUiState(
    val cachedKitabCount: Int = 0,
    val cachedEntryCount: Int = 0,
    val structuredKitabCount: Int = 0,
    val translatedKitabCount: Int = 0,
    val translatedPageCount: Int = 0,
    val totalKitabTarget: Int = KitabModuleCategory.TOTAL_KITAB_COUNT,
    val moduleStats: List<ModuleCacheStat> = emptyList(),
    val downloadProgress: OfflineDownloadProgress = OfflineDownloadProgress(),
    val studioBaseUrl: String = TautHadisStudioSyncRepository.DEFAULT_STUDIO_BASE_URL,
    val backgroundDownloadEnabled: Boolean = true,
    val isInitialFullSyncComplete: Boolean = false,
    val syncProgressPercent: Int = 0,
    val isWaitingForNetwork: Boolean = false,
    val isScanningStudio: Boolean = false,
    val studioDiagnosticMessage: String = "",
    val syncedJsonSources: List<SyncedJsonSourceEntity> = emptyList(),
    val importExportFeedback: String? = null
)

class SettingsDatabaseViewModel(
    private val app: Application,
    private val chatRepository: ChatRepository,
    private val studioSyncRepository: TautHadisStudioSyncRepository = TautHadisStudioSyncRepository(),
    private val syncPrefs: OfflineSyncPreferences = OfflineSyncPreferences.getInstance(app)
) : ViewModel() {

    private val workManager = WorkManager.getInstance(app)
    private val _isScanningStudio = MutableStateFlow(false)
    private val _importExportFeedback = MutableStateFlow<String?>(null)
    private val _localError = MutableStateFlow<String?>(null)

    private val workInfoFlow = workManager
        .getWorkInfosForUniqueWorkFlow(OfflineKitabSyncWorker.UNIQUE_WORK_NAME)
        .map { list -> list.firstOrNull() }

    private val databaseStatsFlow = combine(
        chatRepository.observeDownloadedBookCount(),
        chatRepository.observeDownloadedPageCount(),
        chatRepository.observeCachedEntries(),
        chatRepository.observeVerifiedStructuredBookCount(),
        combine(
            chatRepository.observeTranslatedBookCount(),
            chatRepository.observeTranslatedPageCount()
        ) { tb, tp -> tb to tp }
    ) { downloadedBooks, downloadedPagesCount, entriesList, verifiedStructures, transCounts ->
        DatabaseCoreSnapshot(
            cachedBooks = downloadedBooks,
            cachedEntriesCount = downloadedPagesCount,
            entriesList = entriesList,
            structuredBooks = verifiedStructures,
            translatedBooks = transCounts.first,
            translatedPages = transCounts.second
        )
    }

    private data class DatabaseCoreSnapshot(
        val cachedBooks: Int,
        val cachedEntriesCount: Int,
        val entriesList: List<CachedKitabEntryEntity>,
        val structuredBooks: Int,
        val translatedBooks: Int,
        val translatedPages: Int
    )

    private val studioStateFlow = combine(
        syncPrefs.settings,
        chatRepository.observeSyncedJsonSources(),
        _isScanningStudio,
        _importExportFeedback,
        _localError
    ) { prefs, sources, scanning, feedback, err ->
        StudioUiBundle(prefs, sources, scanning, feedback, err)
    }

    private data class StudioUiBundle(
        val prefs: OfflineSyncSettings,
        val sources: List<SyncedJsonSourceEntity>,
        val scanning: Boolean,
        val feedback: String?,
        val localError: String?
    )

    val uiState: StateFlow<SettingsDatabaseUiState> = combine(
        databaseStatsFlow,
        workInfoFlow,
        studioStateFlow
    ) { core, workInfo, studio ->
        val cachedIdsByModule = core.entriesList
            .filter { it.sourceUrl.isNotBlank() }
            .groupBy { it.moduleId }
            .mapValues { (_, list) -> list.map { it.bookId }.distinct().size }

        val stats = KitabModuleCategory.entries.map { module ->
            ModuleCacheStat(
                module = module,
                totalKitab = module.declaredKitabCount,
                cachedKitab = cachedIdsByModule[module.id] ?: 0
            )
        }

        val workerState = workInfo?.state
        val isRunning = workerState == WorkInfo.State.RUNNING
        val isWaiting = workerState == WorkInfo.State.ENQUEUED || workerState == WorkInfo.State.BLOCKED
        val isDownloading = isRunning || studio.scanning

        val workerPercent = workInfo?.progress?.getInt(OfflineKitabSyncWorker.PROGRESS_PERCENT, -1) ?: -1
        val workerCompleted = workInfo?.progress?.getInt(OfflineKitabSyncWorker.PROGRESS_COMPLETED, -1) ?: -1
        val workerStatus = workInfo?.progress?.getString(OfflineKitabSyncWorker.PROGRESS_STATUS).orEmpty()

        val computedPercent = when {
            isRunning && workerPercent >= 0 -> workerPercent
            core.cachedBooks >= KitabModuleCategory.TOTAL_KITAB_COUNT -> 100
            core.cachedBooks > 0 -> ((core.cachedBooks.toFloat() / KitabModuleCategory.TOTAL_KITAB_COUNT.coerceAtLeast(1)) * 100f)
                .toInt()
                .coerceIn(1, 99)
            studio.prefs.progressPercent > 0 && isRunning -> studio.prefs.progressPercent
            else -> 0
        }

        val statusTitle = when {
            isRunning && workerStatus.isNotBlank() -> workerStatus
            isWaiting -> "Menunggu sambungan internet untuk menyambung muat turun latar belakang ($computedPercent%)…"
            studio.prefs.lastStatusMessage.isNotBlank() -> studio.prefs.lastStatusMessage
            else -> ""
        }

        val completedCount = when {
            isRunning && workerCompleted >= 0 -> workerCompleted
            else -> core.cachedBooks
        }

        val workerError = if (workerState == WorkInfo.State.FAILED) {
            workInfo.outputData.getString(OfflineKitabSyncWorker.PROGRESS_STATUS)
        } else null

        SettingsDatabaseUiState(
            cachedKitabCount = core.cachedBooks,
            cachedEntryCount = core.cachedEntriesCount,
            structuredKitabCount = core.structuredBooks,
            translatedKitabCount = core.translatedBooks,
            translatedPageCount = core.translatedPages,
            totalKitabTarget = KitabModuleCategory.TOTAL_KITAB_COUNT,
            moduleStats = stats,
            downloadProgress = OfflineDownloadProgress(
                isDownloading = isDownloading,
                completedKitab = completedCount,
                totalKitab = KitabModuleCategory.TOTAL_KITAB_COUNT,
                translatedKitabFound = core.translatedBooks,
                currentTitle = statusTitle,
                errorMessage = studio.localError ?: workerError
            ),
            studioBaseUrl = studio.prefs.studioBaseUrl,
            backgroundDownloadEnabled = studio.prefs.backgroundDownloadEnabled,
            isInitialFullSyncComplete = studio.prefs.isInitialFullSyncComplete &&
                core.cachedBooks >= KitabModuleCategory.TOTAL_KITAB_COUNT,
            syncProgressPercent = computedPercent,
            isWaitingForNetwork = isWaiting,
            isScanningStudio = studio.scanning,
            studioDiagnosticMessage = studio.prefs.lastDiagnosticMessage,
            syncedJsonSources = studio.sources,
            importExportFeedback = studio.feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SettingsDatabaseUiState()
    )

    val activeBackgroundSyncBanner: StateFlow<Pair<Boolean, Int>> = uiState
        .map { state ->
            val active = (state.downloadProgress.isDownloading || state.isWaitingForNetwork) &&
                !state.isInitialFullSyncComplete
            active to state.syncProgressPercent
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = false to 0
        )

    /**
     * Triggered automatically on first app launch and whenever offline data is not yet complete.
     * 1. Imports any JSON files bundled in `app/src/main/assets/data/` (100% offline, zero internet).
     * 2. Seeds the 110-kitab catalog for offline browsing.
     * 3. Runs WorkManager sync from Turath.io only if books are still missing.
     */
    fun ensureInitialFullOfflineSync() {
        viewModelScope.launch {
            val prefs = syncPrefs.getSnapshot()
            val importer = BundledAssetsImporter(app, chatRepository, studioSyncRepository)
            val assetSummary = runCatching {
                importer.importBundledDataIfNeeded(force = false)
            }.getOrNull()

            if (assetSummary != null && !assetSummary.skippedAlreadyImported && assetSummary.totalRecords > 0) {
                syncPrefs.updateSyncProgress(
                    percent = 100,
                    statusMessage = "Data offline terbina dalam (${assetSummary.fileCount} fail JSON, ${assetSummary.totalRecords} rekod) berjaya diimport daripada APK.",
                    diagnosticMessage = "100% offline dari app/src/main/assets/data/."
                )
            }

            val cachedCount = chatRepository.getCachedBookCountOnce()
            if (cachedCount < KitabModuleCategory.TOTAL_KITAB_COUNT) {
                chatRepository.insertCachedEntries(KitabCatalogData.getStarterEntriesForDatabase())
            }
            val downloadedCount = chatRepository.getDownloadedBookCountOnce()
            val verifiedStructures = chatRepository.getVerifiedStructuredBookCountOnce()
            val minTarget = (KitabModuleCategory.TOTAL_KITAB_COUNT * 0.85f).toInt()
            val needsSync = !prefs.isInitialFullSyncComplete ||
                downloadedCount < minTarget ||
                verifiedStructures == 0

            if (downloadedCount >= minTarget && verifiedStructures > 0) {
                syncPrefs.updateSyncProgress(
                    percent = 100,
                    statusMessage = "Selesai! $downloadedCount/${KitabModuleCategory.TOTAL_KITAB_COUNT} kitab sedia dibaca 100% offline.",
                    isComplete = true
                )
            } else if (needsSync && prefs.backgroundDownloadEnabled) {
                OfflineKitabSyncWorker.enqueueSync(
                    context = app,
                    studioBaseUrl = prefs.studioBaseUrl,
                    forceRestart = downloadedCount == 0
                )
            }
        }
    }

    fun startDownloadAll110KitabOffline(forceRestart: Boolean = true) {
        _localError.value = null
        val prefs = syncPrefs.getSnapshot()
        syncPrefs.updateSyncProgress(
            percent = 1,
            statusMessage = "Memulakan muat turun penuh 100% daripada ${prefs.studioBaseUrl}…",
            isComplete = false
        )
        OfflineKitabSyncWorker.enqueueSync(
            context = app,
            studioBaseUrl = prefs.studioBaseUrl,
            forceRestart = forceRestart
        )
    }

    fun setBackgroundDownloadEnabled(enabled: Boolean) {
        syncPrefs.setBackgroundDownloadEnabled(enabled)
        if (enabled) {
            val prefs = syncPrefs.getSnapshot()
            if (!prefs.isInitialFullSyncComplete) {
                OfflineKitabSyncWorker.enqueueSync(
                    context = app,
                    studioBaseUrl = prefs.studioBaseUrl,
                    forceRestart = false
                )
            }
        } else {
            OfflineKitabSyncWorker.cancelSync(app)
        }
    }

    fun updateStudioBaseUrl(rawUrl: String) {
        syncPrefs.setStudioBaseUrl(studioSyncRepository.normalizeBaseUrl(rawUrl))
    }

    fun clearImportExportFeedback() {
        _importExportFeedback.value = null
    }

    /**
     * Scans tauthadis.ai.studio (or user-provided URL) for IndexedDB / JSON files,
     * records all discovered links, and downloads them immediately into Room.
     */
    fun discoverAndDownloadStudioJson(urlInput: String) {
        if (_isScanningStudio.value) return
        val normalized = studioSyncRepository.normalizeBaseUrl(urlInput)
        syncPrefs.setStudioBaseUrl(normalized)
        _localError.value = null
        _importExportFeedback.value = null
        _isScanningStudio.value = true

        viewModelScope.launch {
            try {
                val report = studioSyncRepository.discoverLinkedSources(normalized)
                syncPrefs.updateSyncProgress(
                    percent = syncPrefs.getSnapshot().progressPercent,
                    statusMessage = report.diagnosticMessage,
                    diagnosticMessage = report.diagnosticMessage
                )

                if (report.discoveredLinks.isEmpty()) {
                    _importExportFeedback.value = report.diagnosticMessage
                    return@launch
                }

                var totalRecords = 0
                val queue = ArrayDeque(report.discoveredLinks.map { it.url to it.sourceType })
                val visited = mutableSetOf<String>()

                while (queue.isNotEmpty() && visited.size < 150) {
                    val (url, type) = queue.removeFirst()
                    if (!visited.add(url)) continue
                    val fileName = url.substringAfterLast('/').substringBefore('?').ifBlank { "data.json" }

                    val result = studioSyncRepository.downloadAndParseJsonUrl(url)
                    result.onSuccess { bundle ->
                        if (bundle.structures.isNotEmpty()) {
                            chatRepository.saveBookStructures(bundle.structures)
                        }
                        if (bundle.entries.isNotEmpty()) {
                            chatRepository.insertCachedEntries(bundle.entries)
                        }
                        if (bundle.translations.isNotEmpty()) {
                            chatRepository.savePageTranslations(bundle.translations)
                        }
                        totalRecords += bundle.totalRecords
                        chatRepository.upsertSyncedJsonSource(
                            SyncedJsonSourceEntity(
                                url = url,
                                fileName = fileName,
                                sourceType = type,
                                status = "DOWNLOADED",
                                recordCount = bundle.totalRecords,
                                lastError = "",
                                syncedAt = System.currentTimeMillis()
                            )
                        )
                        bundle.childJsonUrls.forEach { child ->
                            if (child !in visited) queue.addLast(child to "KITAB_JSON")
                        }
                    }.onFailure { err ->
                        chatRepository.upsertSyncedJsonSource(
                            SyncedJsonSourceEntity(
                                url = url,
                                fileName = fileName,
                                sourceType = type,
                                status = "FAILED",
                                recordCount = 0,
                                lastError = err.message ?: "Gagal memuat turun JSON",
                                syncedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }

                _importExportFeedback.value = if (totalRecords > 0) {
                    "Berjaya memuat turun $totalRecords rekod kitab/struktur/terjemahan daripada ${visited.size} fail JSON di $normalized."
                } else {
                    "Fail JSON ditemui di $normalized, tetapi tiada rekod kitab/halaman sepadan diekstrak."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Studio JSON scan failed", e)
                _localError.value = e.localizedMessage ?: "Gagal menyambung ke $normalized"
            } finally {
                _isScanningStudio.value = false
            }
        }
    }

    fun downloadSingleJsonSource(url: String) {
        if (_isScanningStudio.value) return
        _isScanningStudio.value = true
        _localError.value = null
        viewModelScope.launch {
            try {
                val fileName = url.substringAfterLast('/').substringBefore('?').ifBlank { "data.json" }
                val res = studioSyncRepository.downloadAndParseJsonUrl(url)
                res.onSuccess { bundle ->
                    if (bundle.structures.isNotEmpty()) chatRepository.saveBookStructures(bundle.structures)
                    if (bundle.entries.isNotEmpty()) chatRepository.insertCachedEntries(bundle.entries)
                    if (bundle.translations.isNotEmpty()) chatRepository.savePageTranslations(bundle.translations)
                    chatRepository.upsertSyncedJsonSource(
                        SyncedJsonSourceEntity(
                            url = url,
                            fileName = fileName,
                            sourceType = "KITAB_JSON",
                            status = "DOWNLOADED",
                            recordCount = bundle.totalRecords,
                            syncedAt = System.currentTimeMillis()
                        )
                    )
                    _importExportFeedback.value = "Berjaya muat turun $fileName (${bundle.totalRecords} rekod disimpan offline)."
                }.onFailure { err ->
                    chatRepository.upsertSyncedJsonSource(
                        SyncedJsonSourceEntity(
                            url = url,
                            fileName = fileName,
                            sourceType = "KITAB_JSON",
                            status = "FAILED",
                            recordCount = 0,
                            lastError = err.message ?: "Ralat muat turun",
                            syncedAt = System.currentTimeMillis()
                        )
                    )
                    _localError.value = err.message ?: "Gagal memuat turun $fileName"
                }
            } finally {
                _isScanningStudio.value = false
            }
        }
    }

    /**
     * Imports a local IndexedDB / JSON backup file selected via Android Storage Access Framework (zero permissions).
     */
    fun importLocalJsonFile(uri: Uri, displayName: String) {
        _isScanningStudio.value = true
        _localError.value = null
        _importExportFeedback.value = null

        viewModelScope.launch {
            try {
                val rawText = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
                if (rawText.isNullOrBlank()) {
                    _localError.value = "Fail JSON kosong atau tidak dapat dibaca."
                    return@launch
                }

                val sourceKey = "local://import/$displayName"
                val bundle = withContext(Dispatchers.Default) {
                    studioSyncRepository.parseJsonPayload(rawText, sourceKey)
                }

                if (bundle.structures.isNotEmpty()) chatRepository.saveBookStructures(bundle.structures)
                if (bundle.entries.isNotEmpty()) chatRepository.insertCachedEntries(bundle.entries)
                if (bundle.translations.isNotEmpty()) chatRepository.savePageTranslations(bundle.translations)

                chatRepository.upsertSyncedJsonSource(
                    SyncedJsonSourceEntity(
                        url = sourceKey,
                        fileName = displayName,
                        sourceType = "LOCAL_JSON_IMPORT",
                        status = if (bundle.totalRecords > 0) "DOWNLOADED" else "FAILED",
                        recordCount = bundle.totalRecords,
                        lastError = if (bundle.totalRecords == 0) "Tiada rekod kitab/terjemahan ditemui dalam JSON" else "",
                        syncedAt = System.currentTimeMillis()
                    )
                )

                _importExportFeedback.value = if (bundle.totalRecords > 0) {
                    "Import berjaya ($displayName): ${bundle.entries.size} halaman kitab, ${bundle.structures.size} struktur jilid/bab, ${bundle.translations.size} terjemahan disimpan ke Room Database."
                } else {
                    "Fail $displayName dibaca, tetapi tiada rekod kitab/IndexedDB sepadan ditemui."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Local JSON import failed", e)
                _localError.value = "Format fail JSON tidak sah: ${e.localizedMessage ?: "Ralat bacaan"}"
            } finally {
                _isScanningStudio.value = false
            }
        }
    }

    /**
     * Exports the current Room offline database to an IndexedDB-compatible JSON file via SAF CreateDocument.
     */
    fun exportOfflineDatabaseJson(uri: Uri) {
        viewModelScope.launch {
            try {
                val jsonString = withContext(Dispatchers.IO) {
                    chatRepository.exportOfflineDatabaseAsJson()
                }
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                        writer.write(jsonString)
                    }
                }
                _importExportFeedback.value = "Pangkalan data offline berjaya dieksport ke fail JSON (serasi IndexedDB tauthadis.ai.studio)."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _localError.value = "Gagal mengeksport JSON: ${e.localizedMessage ?: "Ralat tulis fail"}"
            }
        }
    }

    private companion object {
        const val TAG = "SettingsDatabaseVM"
    }
}
