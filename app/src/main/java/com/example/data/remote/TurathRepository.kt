package com.example.data.remote

import android.util.Log
import com.example.ui.model.CatalogKitabItem
import com.example.ui.model.CuratedKitab
import com.example.ui.model.KitabBookStructure
import com.example.ui.model.KitabTocItem
import com.example.ui.model.KitabVolumeInfo
import com.example.ui.model.TopicMode
import com.example.ui.model.TurathBookInfo
import com.example.ui.model.TurathCitation
import com.example.ui.model.TurathPageContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

class TurathRepository(
    private val client: OkHttpClient = NetworkClient.okHttpClient,
    private val baseUrlProvider: () -> String = { DEFAULT_API_BASE_URL }
) {
    private val bookCache = ConcurrentHashMap<Int, TurathBookInfo>()
    private val pageCache = ConcurrentHashMap<String, TurathPageContent>()
    private val resolvedIdMap = ConcurrentHashMap<Int, Int>()

    @Volatile
    private var preferredApiPrefix: String? = null

    @Volatile
    private var remoteCatalogCache: List<Pair<Int, String>>? = null

    fun registerResolvedBookId(catalogBookId: Int, resolvedBookId: Int) {
        if (catalogBookId > 0 && resolvedBookId > 0) {
            resolvedIdMap[catalogBookId] = resolvedBookId
        }
    }

    fun getResolvedBookId(bookId: Int): Int = resolvedIdMap[bookId] ?: bookId

    fun getBaseUrl(): String {
        val raw = baseUrlProvider().trim()
        if (raw.isBlank() || isLegacyNonApiStudioUrl(raw)) {
            return DEFAULT_API_BASE_URL
        }
        val withScheme = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
            raw
        } else {
            "https://$raw"
        }
        return withScheme.trimEnd('/')
    }

    private fun isLegacyNonApiStudioUrl(url: String): Boolean {
        val clean = url.trim().lowercase().trimEnd('/')
        return clean == "https://tauthadis.ai.studio" ||
            clean == "http://tauthadis.ai.studio" ||
            clean == "tauthadis.ai.studio"
    }

    private fun isTurathApiHost(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("api.turath.io") || lower.contains("files.turath.io")
    }

    val curatedKitabMuktabar: List<CuratedKitab> = listOf(
        CuratedKitab(
            titleIndonesian = "Tafsir Al-Qur'an al-'Azhim (Tafsir Ibnu Katsir)",
            titleArabic = "تفسير القرآن العظيم لابن كثير",
            authorIndonesian = "Imam Ibnu Katsir (w. 774 H)",
            searchQueryArabic = "تفسير ابن كثير",
            discipline = TopicMode.TAFSIR,
            description = "Rujukan utama tafsir bil ma'tsur berbasis ayat, hadis sahih, dan atsar sahabat."
        ),
        CuratedKitab(
            titleIndonesian = "Jami' al-Bayan (Tafsir ath-Thabari)",
            titleArabic = "تفسير الطبري جامع البيان",
            authorIndonesian = "Imam Ibnu Jarir ath-Thabari (w. 310 H)",
            searchQueryArabic = "تفسير الطبري",
            discipline = TopicMode.TAFSIR,
            description = "Ensiklopedia tafsir klasik tertua yang merangkum riwayat salaf dan analisis bahasa."
        ),
        CuratedKitab(
            titleIndonesian = "Al-Jami' li Ahkam al-Qur'an (Tafsir al-Qurthubi)",
            titleArabic = "تفسير القرطبي الجامع لأحكام القرآن",
            authorIndonesian = "Imam al-Qurthubi (w. 671 H)",
            searchQueryArabic = "الجامع لأحكام القرآن",
            discipline = TopicMode.TAFSIR,
            description = "Tafsir ahkam komprehensif yang membahas istinbat hukum fikih dari ayat Al-Qur'an."
        ),
        CuratedKitab(
            titleIndonesian = "Al-Majmu' Syarh al-Muhadzdzab",
            titleArabic = "المجموع شرح المهذب للنووي",
            authorIndonesian = "Imam an-Nawawi (w. 676 H)",
            searchQueryArabic = "المجموع شرح المهذب",
            discipline = TopicMode.FIKIH,
            description = "Kitab induk fikih mazhab Syafi'i sekaligus perbandingan dalil lintas mazhab."
        ),
        CuratedKitab(
            titleIndonesian = "Al-Mughni",
            titleArabic = "المغني لابن قدامة",
            authorIndonesian = "Imam Ibnu Qudamah al-Maqdisi (w. 620 H)",
            searchQueryArabic = "المغني لابن قدامة",
            discipline = TopicMode.FIKIH,
            description = "Referensi puncak fikih muqaran (perbandingan mazhab) dan fikih Hanbali."
        ),
        CuratedKitab(
            titleIndonesian = "Mughni al-Muhtaj ila Ma'rifati Ma'ani Alfazh al-Minhaj",
            titleArabic = "مغني المحتاج إلى معرفة معاني ألفاظ المنهاج",
            authorIndonesian = "Imam al-Khathib asy-Syarbini (w. 977 H)",
            searchQueryArabic = "مغني المحتاج",
            discipline = TopicMode.FIKIH,
            description = "Syarah otoritatif Minhaj ath-Thalibin dalam fikih Syafi'i muta'akhkhirin."
        ),
        CuratedKitab(
            titleIndonesian = "Fath al-Bari Syarh Shahih al-Bukhari",
            titleArabic = "فتح الباري شرح صحيح البخاري",
            authorIndonesian = "Al-Hafizh Ibnu Hajar al-'Asqalani (w. 852 H)",
            searchQueryArabic = "فتح الباري لابن حجر",
            discipline = TopicMode.UMUM,
            description = "Syarah hadis paling muktabar yang mengupas sanad, matan, dan fikih hadis."
        ),
        CuratedKitab(
            titleIndonesian = "Al-Fiqh al-Islami wa Adillatuhu",
            titleArabic = "الفقه الإسلامي وأدلته للزحيلي",
            authorIndonesian = "Prof. Dr. Wahbah az-Zuhaili",
            searchQueryArabic = "الفقه الإسلامي وأدلته",
            discipline = TopicMode.FIKIH,
            description = "Kompendium fikih empat mazhab lengkap dengan dalil dan isu kontemporer."
        )
    )

    private fun buildStudioRequest(url: String): Request {
        val origin = if (isTurathApiHost(url)) WEB_APP_BASE_URL else getBaseUrl()
        return Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "ar,ms,en-US;q=0.9,en;q=0.8")
            .header("Origin", origin)
            .header("Referer", "$origin/")
            .header("User-Agent", BROWSER_USER_AGENT)
            .build()
    }

    private fun buildCandidateApiUrls(pathAndQuery: String, extraPaths: List<String> = emptyList()): List<String> {
        val base = getBaseUrl()
        val normalizedPath = if (pathAndQuery.startsWith("/")) pathAndQuery else "/$pathAndQuery"
        val orderedPrefixes = when {
            isTurathApiHost(base) -> listOf("", "/api")
            preferredApiPrefix == "/api" -> listOf("/api", "")
            preferredApiPrefix == "" -> listOf("", "/api")
            else -> listOf("", "/api")
        }
        val urls = linkedSetOf<String>()
        orderedPrefixes.forEach { prefix ->
            urls.add("$base$prefix$normalizedPath")
        }
        extraPaths.forEach { extra ->
            if (extra.startsWith("http://", true) || extra.startsWith("https://", true)) {
                urls.add(extra)
            } else {
                val p = if (extra.startsWith("/")) extra else "/$extra"
                urls.add("$base$p")
            }
        }
        // Always include official Turath.io API fallback if custom base differs
        if (!isTurathApiHost(base)) {
            urls.add("$DEFAULT_API_BASE_URL$normalizedPath")
        }
        return urls.toList()
    }

    private fun executeJsonFromStudio(candidateUrls: List<String>): Result<String> {
        var lastError: Throwable? = null
        val base = getBaseUrl()
        for (url in candidateUrls) {
            try {
                val request = buildStudioRequest(url)
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = IllegalStateException("HTTP ${response.code} daripada $url")
                        return@use
                    }
                    val body = response.body?.string().orEmpty().trim()
                    if (looksLikeJsonBody(body)) {
                        if (url.startsWith("$base/api/")) {
                            preferredApiPrefix = "/api"
                        } else if (url.startsWith("$base/") && !url.startsWith("$base/data/")) {
                            preferredApiPrefix = ""
                        }
                        return Result.success(body)
                    } else {
                        lastError = IllegalStateException("Respons bukan JSON sah daripada $url")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        return Result.failure(lastError ?: IllegalStateException("Tiada respons JSON daripada $base"))
    }

    private fun looksLikeJsonBody(body: String): Boolean {
        val trimmed = body.trimStart()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("<!DOCTYPE", true) || trimmed.startsWith("<html", true)) return false
        return trimmed.startsWith("{") || trimmed.startsWith("[")
    }

    suspend fun searchAcrossTurath(
        queries: List<String>,
        maxTotalResults: Int = 6
    ): List<TurathCitation> = coroutineScope {
        val cleanQueries = queries.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(3)
        if (cleanQueries.isEmpty()) return@coroutineScope emptyList()

        val allHits = cleanQueries.map { query ->
            async(Dispatchers.IO) {
                runCatching { searchSingleQuery(query, limit = 5) }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrElse {
                        Log.w(TAG, "tauthadis.ai.studio search failed for query=$query", it)
                        emptyList()
                    }
            }
        }.awaitAll().flatten()

        val deduplicated = allHits
            .distinctBy { "${it.bookId}_${it.pageNumber}" }
            .take(maxTotalResults)

        deduplicated.map { citation ->
            async(Dispatchers.IO) {
                if (citation.bookTitle.isBlank() || citation.authorName.isBlank()) {
                    val info = getBookInfo(citation.bookId)
                    citation.copy(
                        bookTitle = citation.bookTitle.ifBlank {
                            info?.titleArabic?.ifBlank { "Kitab #${citation.bookId}" } ?: "Kitab #${citation.bookId}"
                        },
                        authorName = citation.authorName.ifBlank {
                            info?.authorArabic.orEmpty()
                        }
                    )
                } else {
                    citation
                }
            }
        }.awaitAll()
    }

    suspend fun searchInBook(bookId: Int, query: String): List<TurathCitation> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val effectiveBookId = resolvedIdMap[bookId] ?: bookId
        return runCatching {
            searchSingleQuery(query = clean, bookIdFilter = effectiveBookId, limit = 15)
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(TAG, "In-book search failed bookId=$effectiveBookId query=$clean", it)
        }.getOrDefault(emptyList())
    }

    suspend fun searchSingleQuery(
        query: String,
        bookIdFilter: Int? = null,
        limit: Int = 12
    ): List<TurathCitation> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val pathBuilder = StringBuilder("/search?q=$encoded&ver=3")
        if (bookIdFilter != null && bookIdFilter > 0) {
            pathBuilder.append("&book_id=$bookIdFilter")
        }
        val candidates = buildCandidateApiUrls(pathBuilder.toString())
        val rawBody = executeJsonFromStudio(candidates).getOrElse { err ->
            throw IllegalStateException("Carian tauthadis.ai.studio gagal: ${err.message}", err)
        }
        parseSearchResponse(rawBody, limit)
    }

    suspend fun getBookInfo(bookId: Int): TurathBookInfo? = withContext(Dispatchers.IO) {
        if (bookId <= 0) return@withContext null
        bookCache[bookId]?.let { cached ->
            if (cached.tocTree.isNotEmpty() || cached.totalPages > 1) return@withContext cached
        }

        val candidates = buildCandidateApiUrls(
            pathAndQuery = "/book?id=$bookId&include=indexes&ver=3",
            extraPaths = listOf(
                "$DEFAULT_API_BASE_URL/book?id=$bookId&ver=3"
            )
        )

        runCatching {
            val raw = executeJsonFromStudio(candidates).getOrNull() ?: return@runCatching null
            val json = JSONObject(raw)
            // Parse TautHadis JSON format: meta & indexes may be JSONObjects OR serialized JSON Strings
            val meta = optJsonObjectOrParsedString(json, "meta") ?: json
            val indexes = optJsonObjectOrParsedString(json, "indexes")

            val title = meta.optString("name")
                .ifBlank { meta.optString("title") }
                .ifBlank { meta.optString("titleArabic") }
                .ifBlank { json.optString("name") }
                .ifBlank { json.optString("titleArabic") }
                .trim()
            val info = stripHtml(
                meta.optString("info_long")
                    .ifBlank { meta.optString("info") }
            )
            val author = meta.optString("author_name")
                .ifBlank { extractAuthorName(meta) }
                .ifBlank { extractAuthorFromInfoText(info) }
                .trim()
            val cat = meta.optString("cat_name").ifBlank { meta.optString("category") }

            val headingsArray = optJsonArrayOrParsedString(indexes, "headings")
                ?: optJsonArrayOrParsedString(meta, "headings")
                ?: optJsonArrayOrParsedString(json, "headings")
                ?: optJsonArrayOrParsedString(json, "toc")
            val tocTree = parseTocTree(headingsArray)

            val pageMap = optJsonArrayOrParsedString(indexes, "page_map")
                ?: optJsonArrayOrParsedString(meta, "page_map")
                ?: optJsonArrayOrParsedString(json, "page_map")
            val pageHeadingsObj = optJsonObjectOrParsedString(indexes, "page_headings")
                ?: optJsonObjectOrParsedString(json, "page_headings")
            val pageHeadingsArr = optJsonArrayOrParsedString(indexes, "page_headings")
                ?: optJsonArrayOrParsedString(json, "page_headings")
            val maxPageHeadingsKey = pageHeadingsObj?.let { obj ->
                var maxKey = 0
                val iter = obj.keys()
                while (iter.hasNext()) {
                    val k = iter.next().toIntOrNull() ?: 0
                    if (k > maxKey) maxKey = k
                }
                maxKey
            } ?: 0

            val metaPages = maxOf(
                meta.optInt("pages_count", 0),
                meta.optInt("pages", 0),
                meta.optInt("total_pages", 0),
                meta.optInt("totalPages", 0),
                json.optInt("pages_count", 0),
                json.optInt("pages", 0),
                json.optInt("totalPages", 0)
            )
            val maxTocPage = findMaxTocPage(tocTree)
            val pagesMapLen = pageMap?.length() ?: 0
            val pageHeadingsLen = maxOf(pageHeadingsArr?.length() ?: 0, maxPageHeadingsKey)
            val baseTotalPages = maxOf(1, metaPages, maxTocPage, pageHeadingsLen, pagesMapLen)

            val volumeNames = optJsonArrayOrParsedString(indexes, "volumes")
                ?: optJsonArrayOrParsedString(meta, "volumes")
                ?: optJsonArrayOrParsedString(json, "volumes")
            val rawBounds: Any? = optJsonObjectOrParsedString(indexes, "volume_bounds")
                ?: optJsonArrayOrParsedString(indexes, "volume_bounds")
                ?: optJsonObjectOrParsedString(meta, "volume_bounds")
                ?: optJsonArrayOrParsedString(meta, "volume_bounds")
                ?: optJsonObjectOrParsedString(json, "volume_bounds")
                ?: optJsonArrayOrParsedString(json, "volume_bounds")
                ?: indexes?.opt("volume_bounds")
                ?: meta.opt("volume_bounds")
                ?: json.opt("volumes")
                ?: indexes?.opt("parts")
                ?: meta.opt("parts")

            val volumes = parseVolumes(
                rawBounds = rawBounds,
                volumeNames = volumeNames,
                pageMap = pageMap,
                totalPages = baseTotalPages
            )
            val maxVolPage = volumes.maxOfOrNull { it.endPage } ?: 0
            val finalTotalPages = maxOf(baseTotalPages, maxVolPage)

            if (title.isBlank() && tocTree.isEmpty() && finalTotalPages <= 1) {
                return@runCatching null
            }

            TurathBookInfo(
                bookId = bookId,
                titleArabic = title,
                authorArabic = author,
                info = info,
                categoryName = cat,
                totalPages = finalTotalPages,
                tocTree = tocTree,
                volumes = volumes
            ).also { bookCache[bookId] = it }
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(TAG, "Failed to fetch book info id=$bookId from tauthadis.ai.studio", it)
        }.getOrNull()
    }

    suspend fun getBookStructure(
        bookId: Int,
        catalogFallback: CatalogKitabItem? = null
    ): KitabBookStructure {
        val initialTargetId = resolvedIdMap[bookId] ?: bookId
        var remote = getBookInfo(initialTargetId)

        // Match catalog book IDs with full multi-volume editions on tauthadis.ai.studio
        val needsResolution = when {
            remote == null -> true
            remote.totalPages <= 1 && remote.tocTree.isEmpty() -> true
            catalogFallback != null && remote.titleArabic.isNotBlank() &&
                !doesTitleMatchCatalog(remote.titleArabic, catalogFallback) -> true
            else -> false
        }

        if (needsResolution && catalogFallback != null) {
            val resolved = resolveBookFromStudio(catalogFallback)
            if (resolved != null) {
                remote = resolved
                resolvedIdMap[bookId] = resolved.bookId
            } else if (remote != null && remote.totalPages <= 1 && remote.tocTree.isEmpty()) {
                remote = null
            }
        }

        if (remote != null && (remote.totalPages > 1 || remote.tocTree.isNotEmpty())) {
            resolvedIdMap[bookId] = remote.bookId
            val titleArabic = remote.titleArabic.ifBlank { catalogFallback?.titleArabic.orEmpty() }
                .ifBlank { "Kitab #$bookId" }
            val titleMalay = catalogFallback?.titleMalay ?: titleArabic
            val author = remote.authorArabic.ifBlank { catalogFallback?.author.orEmpty() }
                .ifBlank { "Ulama Muktabar" }
            val safeTotal = remote.totalPages.coerceAtLeast(1)
            val tocTree = remote.tocTree
            val volumes = remote.volumes.ifEmpty {
                listOf(
                    KitabVolumeInfo(
                        volumeNumber = 1,
                        label = "Jilid 1",
                        startPage = 1,
                        endPage = safeTotal
                    )
                )
            }
            return KitabBookStructure(
                bookId = bookId,
                resolvedBookId = remote.bookId,
                titleArabic = titleArabic,
                titleMalay = titleMalay,
                author = author,
                totalPages = safeTotal,
                tocTree = tocTree,
                volumes = volumes,
                flatToc = flattenTocTree(tocTree),
                isRemoteVerified = true
            )
        }

        // Offline / unreachable preview only — NEVER marked as verified so it won't overwrite Room cache
        val titleArabic = catalogFallback?.titleArabic ?: "Kitab #$bookId"
        val titleMalay = catalogFallback?.titleMalay ?: titleArabic
        val author = catalogFallback?.author ?: "Ulama Muktabar"
        val fallbackTotal = 1
        val fallbackToc = buildFallbackTocTree(
            titleArabic = titleArabic,
            titleMalay = titleMalay,
            totalPages = fallbackTotal
        )
        val fallbackVolumes = listOf(
            KitabVolumeInfo(
                volumeNumber = 1,
                label = "Jilid 1 (Pratonton Offline)",
                startPage = 1,
                endPage = fallbackTotal
            )
        )
        return KitabBookStructure(
            bookId = bookId,
            resolvedBookId = initialTargetId,
            titleArabic = titleArabic,
            titleMalay = titleMalay,
            author = author,
            totalPages = fallbackTotal,
            tocTree = fallbackToc,
            volumes = fallbackVolumes,
            flatToc = flattenTocTree(fallbackToc),
            isRemoteVerified = false
        )
    }

    /**
     * Matches a catalog book against full multi-volume editions on tauthadis.ai.studio using
     * both the studio books catalog index (/api/books, /books/index.json) and live search (/search?ver=3).
     */
    private suspend fun resolveBookFromStudio(catalog: CatalogKitabItem): TurathBookInfo? =
        withContext(Dispatchers.IO) {
            val scoredCandidateIds = linkedMapOf<Int, Int>()

            // 1. Check remote catalog index on tauthadis.ai.studio if available
            val catalogEntries = fetchRemoteStudioCatalogOnce()
            for ((id, name) in catalogEntries) {
                val score = computeTitleMatchScore(name, catalog)
                if (score > 0) {
                    scoredCandidateIds[id] = maxOf(scoredCandidateIds[id] ?: 0, score)
                }
            }

            // 2. Query tauthadis.ai.studio search endpoint for Arabic title
            val primaryArabic = catalog.titleArabic
                .substringBefore(" - ")
                .substringBefore("(")
                .trim()
            val candidateQueries = listOf(primaryArabic, catalog.searchQueryArabic)
                .map { it.trim() }
                .filter { it.length >= 3 }
                .distinct()

            for (q in candidateQueries) {
                val encoded = URLEncoder.encode(q, "UTF-8")
                val candidates = buildCandidateApiUrls("/search?q=$encoded&ver=3")
                val body = executeJsonFromStudio(candidates).getOrNull() ?: continue
                runCatching {
                    val root = JSONObject(body)
                    val metaObj = optJsonObjectOrParsedString(root, "meta")
                    val metaBooks = optJsonObjectOrParsedString(metaObj, "books")
                        ?: optJsonObjectOrParsedString(root, "books")

                    if (metaBooks != null) {
                        val keys = metaBooks.keys()
                        while (keys.hasNext()) {
                            val idStr = keys.next()
                            val id = idStr.toIntOrNull() ?: continue
                            val bObj = metaBooks.optJSONObject(idStr) ?: continue
                            val bName = bObj.optString("name").ifBlank { bObj.optString("title") }
                            val matchScore = computeTitleMatchScore(bName, catalog)
                            if (matchScore > 0) {
                                scoredCandidateIds[id] = maxOf(scoredCandidateIds[id] ?: 0, matchScore)
                            }
                        }
                    }

                    val dataArr = root.optJSONArray("data") ?: root.optJSONArray("results")
                    if (dataArr != null) {
                        for (i in 0 until minOf(dataArr.length(), 15)) {
                            val item = dataArr.optJSONObject(i) ?: continue
                            val id = item.optInt("book_id", item.optInt("bookId", 0))
                            if (id <= 0) continue
                            val bName = item.optString("book_name").ifBlank { item.optString("title") }
                            val matchScore = computeTitleMatchScore(bName, catalog)
                            if (matchScore > 0) {
                                scoredCandidateIds[id] = maxOf(scoredCandidateIds[id] ?: 0, matchScore)
                            }
                        }
                    }
                }.onFailure {
                    if (it is CancellationException) throw it
                }
                if (scoredCandidateIds.isNotEmpty()) break
            }

            if (scoredCandidateIds.isEmpty()) return@withContext null

            val topCandidateIds = scoredCandidateIds.entries
                .sortedByDescending { it.value }
                .take(4)
                .map { it.key }

            var bestBook: TurathBookInfo? = null
            var bestRank = -1L

            for (cid in topCandidateIds) {
                val info = getBookInfo(cid) ?: continue
                if (info.totalPages <= 1 && info.tocTree.isEmpty()) continue
                val titleScore = computeTitleMatchScore(info.titleArabic, catalog)
                if (titleScore <= 0) continue
                // Strongly prefer highest title accuracy, then full multi-volume editions (more volumes & pages)
                val rank = (titleScore.toLong() * 1_000_000L) +
                    (info.volumes.size.toLong() * 10_000L) +
                    info.totalPages.toLong()
                if (rank > bestRank) {
                    bestRank = rank
                    bestBook = info
                }
            }

            bestBook
        }

    private fun fetchRemoteStudioCatalogOnce(): List<Pair<Int, String>> {
        remoteCatalogCache?.let { return it }
        val base = getBaseUrl()
        val catalogUrls = listOf(
            "$base/api/books",
            "$base/books/index.json",
            "$base/data/index.json",
            "$base/data/books.json"
        )
        val raw = executeJsonFromStudio(catalogUrls).getOrNull()
        if (raw.isNullOrBlank()) {
            remoteCatalogCache = emptyList()
            return emptyList()
        }
        val parsed = mutableListOf<Pair<Int, String>>()
        runCatching {
            val trimmed = raw.trimStart()
            val arr = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                root.optJSONArray("books")
                    ?: root.optJSONArray("book_structures")
                    ?: root.optJSONArray("data")
                    ?: root.optJSONArray("kitab")
                    ?: JSONArray()
            }
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val metaObj = optJsonObjectOrParsedString(obj, "meta")
                val id = extractPositiveInt(obj, "resolvedTurathBookId", "book_id", "bookId", "id")
                    .takeIf { it > 0 }
                    ?: metaObj?.let { extractPositiveInt(it, "id", "book_id") }
                    ?: 0
                val name = metaObj?.optString("name").orEmpty()
                    .ifBlank { obj.optString("titleArabic") }
                    .ifBlank { obj.optString("bookTitleArabic") }
                    .ifBlank { obj.optString("name") }
                    .ifBlank { obj.optString("title") }
                    .trim()
                if (id > 0 && name.isNotBlank()) {
                    parsed.add(id to name)
                }
            }
        }
        remoteCatalogCache = parsed
        return parsed
    }

    private fun doesTitleMatchCatalog(remoteTitleArabic: String, catalog: CatalogKitabItem): Boolean {
        return computeTitleMatchScore(remoteTitleArabic, catalog) > 0
    }

    private fun computeTitleMatchScore(remoteTitleArabic: String, catalog: CatalogKitabItem): Int {
        val remoteNorm = normalizeArabic(remoteTitleArabic)
        if (remoteNorm.isBlank()) return 0

        val primaryCatalog = normalizeArabic(
            catalog.titleArabic.substringBefore(" - ").substringBefore("(")
        )
        if (primaryCatalog.isNotBlank() && (remoteNorm.contains(primaryCatalog) || primaryCatalog.contains(remoteNorm))) {
            return 100
        }

        val catalogTokens = extractArabicTokens(catalog.titleArabic)
        val remoteTokens = extractArabicTokens(remoteTitleArabic)
        if (catalogTokens.isEmpty() || remoteTokens.isEmpty()) return 0

        val common = catalogTokens.intersect(remoteTokens)
        if (common.isEmpty()) return 0

        val distinctiveCatalog = catalogTokens.filterNot { it in ARABIC_TITLE_STOPWORDS }.toSet()
        val distinctiveCommon = common.filterNot { it in ARABIC_TITLE_STOPWORDS }

        return when {
            distinctiveCatalog.isNotEmpty() && distinctiveCommon.isNotEmpty() ->
                (distinctiveCommon.size * 25) + (common.size * 5)
            distinctiveCatalog.isEmpty() && common.size >= 2 ->
                common.size * 15
            else -> 0
        }
    }

    private fun normalizeArabic(input: String): String {
        if (input.isBlank()) return ""
        return input
            .replace(Regex("[\u064B-\u065F\u0670\u0640]"), "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ٱ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace(Regex("[^\\u0621-\\u064A\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractArabicTokens(input: String): Set<String> =
        normalizeArabic(input)
            .split(" ")
            .map { token ->
                if (token.startsWith("ال") && token.length > 4) token.removePrefix("ال") else token
            }
            .filter { it.length >= 2 }
            .toSet()

    private fun flattenTocTree(items: List<KitabTocItem>): List<KitabTocItem> {
        val out = mutableListOf<KitabTocItem>()
        fun walk(list: List<KitabTocItem>) {
            for (item in list) {
                out.add(item)
                if (item.children.isNotEmpty()) {
                    walk(item.children)
                }
            }
        }
        walk(items)
        return out
    }

    suspend fun getPage(bookId: Int, pageNumber: Int): Result<TurathPageContent> = withContext(Dispatchers.IO) {
        val effectiveBookId = resolvedIdMap[bookId] ?: bookId
        val safePage = pageNumber.coerceAtLeast(1)
        val cacheKey = "${effectiveBookId}_$safePage"
        pageCache[cacheKey]?.let { return@withContext Result.success(it) }

        try {
            val bookInfo = getBookInfo(effectiveBookId)
            val candidates = buildCandidateApiUrls("/page?book_id=$effectiveBookId&pg=$safePage&ver=3")
            val raw = executeJsonFromStudio(candidates).getOrElse { err ->
                return@withContext Result.failure(
                    IllegalStateException("Gagal memuat halaman kitab daripada tauthadis.ai.studio: ${err.message}", err)
                )
            }
            val json = JSONObject(raw)
            // TautHadis JSON format: "meta" may be returned as a serialized JSON string OR nested JSONObject
            val metaObj = optJsonObjectOrParsedString(json, "meta")
            val rawText = json.optString("text")
                .ifBlank { json.optString("arabicText") }
                .ifBlank { metaObj?.optString("text").orEmpty() }
            val cleanText = stripHtml(rawText)
            if (cleanText.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Teks halaman $safePage kosong daripada tauthadis.ai.studio.")
                )
            }

            val volFromMeta = metaObj?.optString("vol")
                ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                ?: json.optString("vol")
                    .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                ?: json.optString("volume")
                    .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                ?: bookInfo?.volumes?.firstOrNull { safePage in it.startPage..it.endPage }?.volumeNumber?.toString()
                ?: "1"

            val heading = extractHeading(metaObj).ifBlank { stripHtml(json.optString("heading")) }
            val title = bookInfo?.titleArabic?.ifBlank { metaObj?.optString("book_name").orEmpty() }
                ?.ifBlank { "Kitab #$effectiveBookId" } ?: "Kitab #$effectiveBookId"
            val author = bookInfo?.authorArabic.orEmpty()
            val base = getBaseUrl()

            val pageContent = TurathPageContent(
                bookId = effectiveBookId,
                bookTitle = title,
                authorName = author,
                pageNumber = safePage,
                volume = volFromMeta,
                heading = heading,
                text = cleanText,
                turathUrl = "${if (isTurathApiHost(base)) WEB_APP_BASE_URL else base}/book/$effectiveBookId/$safePage"
            )
            pageCache[cacheKey] = pageContent
            Result.success(pageContent)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching page bookId=$effectiveBookId pg=$safePage from tauthadis.ai.studio", e)
            Result.failure(e)
        }
    }

    private fun parseTocTree(headingsArray: JSONArray?): List<KitabTocItem> {
        if (headingsArray == null || headingsArray.length() == 0) return emptyList()

        data class MutableNode(
            val id: String,
            val title: String,
            val pageNumber: Int,
            val level: Int,
            val children: MutableList<MutableNode> = mutableListOf()
        ) {
            fun toImmutable(): KitabTocItem = KitabTocItem(
                id = id,
                title = title,
                pageNumber = pageNumber,
                level = level,
                children = children.map { it.toImmutable() }
            )
        }

        val roots = mutableListOf<MutableNode>()
        val stack = ArrayDeque<MutableNode>()

        for (i in 0 until headingsArray.length()) {
            val obj = headingsArray.optJSONObject(i) ?: continue
            val rawTitle = obj.optString("title")
                .ifBlank { obj.optString("name") }
                .ifBlank { obj.optString("text") }
            val title = stripHtml(rawTitle)
            if (title.isBlank()) continue

            val page = extractPositiveInt(obj, "page", "pageNumber", "pg", "page_id").coerceAtLeast(1)
            val rawLevel = obj.optInt("level", obj.optInt("lvl", 1))
            val level = (if (rawLevel <= 0) 1 else rawLevel).coerceIn(1, 6)
            val node = MutableNode(
                id = "toc_${i}_$page",
                title = title,
                pageNumber = page,
                level = level
            )

            while (stack.isNotEmpty() && stack.last().level >= level) {
                stack.removeLast()
            }
            if (stack.isEmpty()) {
                roots.add(node)
            } else {
                stack.last().children.add(node)
            }
            stack.addLast(node)
        }

        return roots.map { it.toImmutable() }
    }

    private fun parseVolumes(
        rawBounds: Any?,
        volumeNames: JSONArray?,
        pageMap: JSONArray?,
        totalPages: Int
    ): List<KitabVolumeInfo> {
        data class RawVolumeSpan(
            val key: String,
            val volumeNumber: Int,
            val startPage: Int,
            val endPage: Int
        )

        val rawSpans = mutableListOf<RawVolumeSpan>()

        when (rawBounds) {
            is JSONObject -> {
                val orderedKeys = linkedSetOf<String>()
                if (volumeNames != null) {
                    for (i in 0 until volumeNames.length()) {
                        val name = volumeNames.optString(i).trim()
                        if (name.isNotBlank() && !name.equals("null", true)) {
                            orderedKeys.add(name)
                        }
                    }
                }
                val extraKeys = rawBounds.keys()
                while (extraKeys.hasNext()) {
                    orderedKeys.add(extraKeys.next())
                }

                var seqIdx = 0
                for (key in orderedKeys) {
                    val arr = rawBounds.optJSONArray(key) ?: continue
                    if (arr.length() >= 2) {
                        seqIdx++
                        val start = arr.optInt(0, 1)
                        val end = arr.optInt(1, start)
                        val volNum = key.trim().toIntOrNull()?.takeIf { it > 0 } ?: seqIdx
                        rawSpans.add(RawVolumeSpan(key.trim(), volNum, start, end))
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until rawBounds.length()) {
                    val item = rawBounds.opt(i)
                    if (item is JSONArray && item.length() >= 2) {
                        val start = item.optInt(0, 1)
                        val end = item.optInt(1, start)
                        val name = volumeNames?.optString(i)?.takeIf { it.isNotBlank() } ?: "${i + 1}"
                        rawSpans.add(RawVolumeSpan(name, i + 1, start, end))
                    } else if (item is JSONObject) {
                        val start = item.optInt("startPage", item.optInt("start_page", item.optInt("start", 1)))
                        val end = item.optInt("endPage", item.optInt("end_page", item.optInt("end", start)))
                        val volNum = item.optInt("volumeNumber", item.optInt("vol", item.optInt("volume", i + 1)))
                        rawSpans.add(RawVolumeSpan(volNum.toString(), volNum, start, end))
                    }
                }
            }
        }

        // Normalize 0-based volume_bounds if the API returned startPage == 0
        val shift = if (rawSpans.any { it.startPage == 0 }) 1 else 0
        val parsedFromBounds = rawSpans
            .mapIndexed { idx, span ->
                val start = (span.startPage + shift).coerceAtLeast(1)
                val end = (span.endPage + shift).coerceAtLeast(start)
                val isNumericKey = span.key.toIntOrNull() != null
                val label = if (isNumericKey) {
                    "Jilid ${span.key}"
                } else {
                    "Jilid ${idx + 1} (${span.key})"
                }
                KitabVolumeInfo(
                    volumeNumber = idx + 1,
                    label = label,
                    startPage = start,
                    endPage = end
                )
            }
            .sortedBy { it.startPage }
            .mapIndexed { idx, v ->
                if (v.label.startsWith("Jilid ") && v.label.substringAfter("Jilid ").toIntOrNull() != null) {
                    v.copy(volumeNumber = v.label.substringAfter("Jilid ").toIntOrNull() ?: (idx + 1))
                } else {
                    v.copy(volumeNumber = idx + 1)
                }
            }

        if (parsedFromBounds.size > 1) {
            return parsedFromBounds
        }

        // Derive exact multi-volume bounds directly from TautHadis JSON indexes.page_map ("vol,printPage")
        val derivedFromPageMap = parseVolumesFromPageMap(pageMap)
        if (derivedFromPageMap.size > parsedFromBounds.size) {
            return derivedFromPageMap
        }

        if (parsedFromBounds.isNotEmpty()) {
            return parsedFromBounds
        }

        return listOf(
            KitabVolumeInfo(
                volumeNumber = 1,
                label = "Jilid 1",
                startPage = 1,
                endPage = totalPages.coerceAtLeast(1)
            )
        )
    }

    private fun parseVolumesFromPageMap(pageMap: JSONArray?): List<KitabVolumeInfo> {
        if (pageMap == null || pageMap.length() == 0) return emptyList()
        val spans = linkedMapOf<String, IntArray>() // volKey -> [startPg, endPg]
        for (i in 0 until pageMap.length()) {
            val raw = pageMap.optString(i).trim()
            if (raw.isBlank() || raw.equals("null", true)) continue
            val volKey = raw.substringBefore(',').trim().ifBlank { "1" }
            val pg = i + 1
            val existing = spans[volKey]
            if (existing == null) {
                spans[volKey] = intArrayOf(pg, pg)
            } else {
                if (pg < existing[0]) existing[0] = pg
                if (pg > existing[1]) existing[1] = pg
            }
        }
        if (spans.isEmpty()) return emptyList()

        return spans.entries.mapIndexed { idx, (volKey, bounds) ->
            val numericVol = volKey.toIntOrNull()?.takeIf { it > 0 }
            val label = if (numericVol != null) {
                "Jilid $numericVol"
            } else {
                "Jilid ${idx + 1} ($volKey)"
            }
            KitabVolumeInfo(
                volumeNumber = numericVol ?: (idx + 1),
                label = label,
                startPage = bounds[0],
                endPage = bounds[1]
            )
        }
    }

    private fun findMaxTocPage(items: List<KitabTocItem>): Int {
        var max = 0
        for (item in items) {
            if (item.pageNumber > max) max = item.pageNumber
            val childMax = findMaxTocPage(item.children)
            if (childMax > max) max = childMax
        }
        return max
    }

    private fun buildFallbackTocTree(
        titleArabic: String,
        titleMalay: String,
        totalPages: Int
    ): List<KitabTocItem> {
        val safeTotal = totalPages.coerceAtLeast(1)
        return listOf(
            KitabTocItem(
                id = "fb_muqaddimah",
                title = "Pratonton Offline — $titleArabic ($titleMalay)",
                pageNumber = 1.coerceAtMost(safeTotal),
                level = 1
            )
        )
    }

    private fun parseSearchResponse(body: String, limit: Int): List<TurathCitation> {
        val root = JSONObject(body)
        val metaObj = optJsonObjectOrParsedString(root, "meta")
        val metaBooks = optJsonObjectOrParsedString(metaObj, "books")
            ?: optJsonObjectOrParsedString(root, "books")
        val metaAuthors = optJsonObjectOrParsedString(metaObj, "authors")
            ?: optJsonObjectOrParsedString(root, "authors")

        val dataArray: JSONArray = root.optJSONArray("data")
            ?: root.optJSONArray("results")
            ?: JSONArray()

        val base = getBaseUrl()
        val displayWebBase = if (isTurathApiHost(base)) WEB_APP_BASE_URL else base
        val citations = mutableListOf<TurathCitation>()
        for (i in 0 until minOf(dataArray.length(), limit)) {
            val item = dataArray.optJSONObject(i) ?: continue
            val itemMeta = optJsonObjectOrParsedString(item, "meta")
            val bookId = extractPositiveInt(item, "book_id", "bookId")
                .takeIf { it > 0 }
                ?: itemMeta?.let { extractPositiveInt(it, "book_id", "bookId") }
                ?: 0
            if (bookId <= 0) continue

            val pageNum = extractPositiveInt(item, "page", "pg", "page_id")
                .takeIf { it > 0 }
                ?: itemMeta?.let { extractPositiveInt(it, "page_id", "page", "pg") }
                ?: 1
            val bookMeta = metaBooks?.optJSONObject(bookId.toString())
            val bookTitle = item.optString("book_name")
                .ifBlank { item.optString("title") }
                .ifBlank { itemMeta?.optString("book_name").orEmpty() }
                .ifBlank { bookMeta?.optString("name").orEmpty() }
                .ifBlank { bookCache[bookId]?.titleArabic.orEmpty() }

            val authorId = item.optInt("author_id", bookMeta?.optInt("author_id", 0) ?: 0)
            val authorName = item.optString("author_name")
                .ifBlank { item.optString("author") }
                .ifBlank { itemMeta?.optString("author_name").orEmpty() }
                .ifBlank {
                    if (authorId > 0) metaAuthors?.optJSONObject(authorId.toString())?.optString("name").orEmpty()
                    else ""
                }
                .ifBlank { bookCache[bookId]?.authorArabic.orEmpty() }

            val rawExcerpt = item.optString("snip")
                .ifBlank { item.optString("text") }
                .ifBlank { item.optString("snippet") }
            val excerpt = stripHtml(rawExcerpt).take(550)
            val volume = item.optString("vol")
                .takeIf { it.isNotBlank() && !it.equals("null", true) }
                ?: itemMeta?.optString("vol")?.takeIf { it.isNotBlank() && !it.equals("null", true) }
                .orEmpty()

            if (bookTitle.isNotBlank()) {
                bookCache.putIfAbsent(
                    bookId,
                    TurathBookInfo(bookId = bookId, titleArabic = bookTitle, authorArabic = authorName)
                )
            }

            citations.add(
                TurathCitation(
                    bookId = bookId,
                    bookTitle = bookTitle,
                    authorName = authorName,
                    pageNumber = pageNum,
                    volume = volume,
                    arabicExcerpt = excerpt,
                    turathUrl = "$displayWebBase/book/$bookId/$pageNum"
                )
            )
        }
        return citations
    }

    /**
     * Fetches the full JSON book dump from files.turath.io/books-v3/{bookId}.json when file size
     * is within safe Android heap bounds (<= maxBytes), extracting structure + real pages.
     * Returns null if file is too large, unavailable, or invalid so caller can fall back to /page calls.
     */
    suspend fun fetchBookPagesFromCdnJson(
        bookId: Int,
        maxPagesToExtract: Int = 25,
        maxBytes: Long = 8L * 1024L * 1024L
    ): Pair<TurathBookInfo?, List<TurathPageContent>>? = withContext(Dispatchers.IO) {
        val effectiveBookId = resolvedIdMap[bookId] ?: bookId
        val cdnUrl = "$FILES_CDN_BASE_URL/books-v3/$effectiveBookId.json"
        runCatching {
            val req = buildStudioRequest(cdnUrl)
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val contentLength = resp.body?.contentLength() ?: -1L
                if (contentLength > maxBytes) {
                    Log.i(TAG, "Skipping full CDN JSON for bookId=$effectiveBookId (size=$contentLength > $maxBytes); using /page API")
                    return@use null
                }
                val source = resp.body?.source() ?: return@use null
                // Safely guard against chunked responses exceeding maxBytes
                val raw = readBoundedUtf8(source, maxBytes) ?: return@use null
                if (!looksLikeJsonBody(raw)) return@use null

                val json = JSONObject(raw)
                val meta = optJsonObjectOrParsedString(json, "meta") ?: json
                val indexes = optJsonObjectOrParsedString(json, "indexes")
                val title = meta.optString("name")
                    .ifBlank { meta.optString("title") }
                    .ifBlank { json.optString("name") }
                    .trim()
                val info = stripHtml(meta.optString("info_long").ifBlank { meta.optString("info") })
                val author = meta.optString("author_name")
                    .ifBlank { extractAuthorName(meta) }
                    .ifBlank { extractAuthorFromInfoText(info) }
                    .trim()
                val cat = meta.optString("cat_name").ifBlank { meta.optString("category") }
                val headingsArray = optJsonArrayOrParsedString(indexes, "headings")
                    ?: optJsonArrayOrParsedString(meta, "headings")
                    ?: optJsonArrayOrParsedString(json, "toc")
                val tocTree = parseTocTree(headingsArray)
                val pageMap = optJsonArrayOrParsedString(indexes, "page_map")
                    ?: optJsonArrayOrParsedString(meta, "page_map")
                val pagesArr = json.optJSONArray("pages")
                val totalPages = maxOf(
                    1,
                    pagesArr?.length() ?: 0,
                    meta.optInt("pages_count", 0),
                    pageMap?.length() ?: 0,
                    findMaxTocPage(tocTree)
                )
                val volumeNames = optJsonArrayOrParsedString(indexes, "volumes")
                    ?: optJsonArrayOrParsedString(meta, "volumes")
                val rawBounds: Any? = optJsonObjectOrParsedString(indexes, "volume_bounds")
                    ?: optJsonArrayOrParsedString(indexes, "volume_bounds")
                    ?: optJsonObjectOrParsedString(meta, "volume_bounds")
                    ?: indexes?.opt("volume_bounds")
                val volumes = parseVolumes(rawBounds, volumeNames, pageMap, totalPages)
                val finalTotal = maxOf(totalPages, volumes.maxOfOrNull { it.endPage } ?: 1)

                val bookInfo = if (title.isNotBlank() || tocTree.isNotEmpty() || finalTotal > 1) {
                    TurathBookInfo(
                        bookId = effectiveBookId,
                        titleArabic = title,
                        authorArabic = author,
                        info = info,
                        categoryName = cat,
                        totalPages = finalTotal,
                        tocTree = tocTree,
                        volumes = volumes
                    ).also { bookCache[effectiveBookId] = it }
                } else null

                val extractedPages = mutableListOf<TurathPageContent>()
                if (pagesArr != null && pagesArr.length() > 0) {
                    val limit = minOf(pagesArr.length(), maxPagesToExtract)
                    for (i in 0 until limit) {
                        val pObj = pagesArr.optJSONObject(i) ?: continue
                        val pMeta = optJsonObjectOrParsedString(pObj, "meta")
                        val rawText = pObj.optString("text")
                            .ifBlank { pObj.optString("arabicText") }
                        val cleanText = stripHtml(rawText)
                        if (cleanText.isBlank()) continue
                        val pgNum = i + 1
                        val vol = pMeta?.optString("vol")
                            ?.takeIf { it.isNotBlank() && !it.equals("null", true) }
                            ?: volumes.firstOrNull { pgNum in it.startPage..it.endPage }?.volumeNumber?.toString()
                            ?: "1"
                        val heading = extractHeading(pMeta)
                        val pageContent = TurathPageContent(
                            bookId = effectiveBookId,
                            bookTitle = title.ifBlank { "Kitab #$effectiveBookId" },
                            authorName = author,
                            pageNumber = pgNum,
                            volume = vol,
                            heading = heading,
                            text = cleanText,
                            turathUrl = "$WEB_APP_BASE_URL/book/$effectiveBookId/$pgNum"
                        )
                        extractedPages.add(pageContent)
                        pageCache["${effectiveBookId}_$pgNum"] = pageContent
                    }
                }
                if (bookInfo == null && extractedPages.isEmpty()) null else (bookInfo to extractedPages)
            }
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(TAG, "CDN JSON fetch skipped/failed for $cdnUrl: ${it.message}")
        }.getOrNull()
    }

    private fun readBoundedUtf8(source: okio.BufferedSource, maxBytes: Long): String? {
        val buffer = okio.Buffer()
        var total = 0L
        while (true) {
            val read = source.read(buffer, 8192L)
            if (read == -1L) break
            total += read
            if (total > maxBytes) {
                return null
            }
        }
        return buffer.readUtf8().trim()
    }

    private fun optJsonObjectOrParsedString(parent: JSONObject?, key: String): JSONObject? {
        if (parent == null || !parent.has(key) || parent.isNull(key)) return null
        parent.optJSONObject(key)?.let { return it }
        val rawStr = parent.optString(key).trim()
        if (rawStr.startsWith("{")) {
            return runCatching { JSONObject(rawStr) }.getOrNull()
        }
        return null
    }

    private fun optJsonArrayOrParsedString(parent: JSONObject?, key: String): JSONArray? {
        if (parent == null || !parent.has(key) || parent.isNull(key)) return null
        parent.optJSONArray(key)?.let { return it }
        val rawStr = parent.optString(key).trim()
        if (rawStr.startsWith("[")) {
            return runCatching { JSONArray(rawStr) }.getOrNull()
        }
        return null
    }

    private fun extractPositiveInt(obj: JSONObject, vararg keys: String): Int {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val intVal = obj.optInt(k, -1)
            if (intVal > 0) return intVal
            val strVal = obj.optString(k).trim().toIntOrNull()
            if (strVal != null && strVal > 0) return strVal
        }
        return 0
    }

    private fun extractAuthorName(meta: JSONObject): String {
        val authorObj = optJsonObjectOrParsedString(meta, "author")
        if (authorObj != null) {
            return authorObj.optString("name")
        }
        return meta.optString("author").takeIf { !it.startsWith("{") && !it.equals("null", true) }.orEmpty()
    }

    private fun extractAuthorFromInfoText(info: String): String {
        if (info.isBlank()) return ""
        val match = Regex("المؤلف\\s*:\\s*([^\\n]+)").find(info)
        return match?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun extractHeading(metaObj: JSONObject?): String {
        if (metaObj == null) return ""
        val headings = optJsonArrayOrParsedString(metaObj, "headings")
        if (headings != null && headings.length() > 0) {
            val parts = mutableListOf<String>()
            for (i in 0 until headings.length()) {
                val item = headings.opt(i)
                val h = when (item) {
                    is String -> item
                    is JSONObject -> item.optString("title").ifBlank { item.optString("name") }
                    else -> ""
                }
                val clean = stripHtml(h)
                if (clean.isNotBlank()) parts.add(clean)
            }
            if (parts.isNotEmpty()) return parts.joinToString(" › ")
        }
        return stripHtml(metaObj.optString("heading"))
    }

    private fun stripHtml(input: String): String {
        if (input.isBlank()) return ""
        return input
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p\\s*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    companion object {
        private const val TAG = "TurathRepository"
        const val DEFAULT_API_BASE_URL = "https://api.turath.io"
        const val FILES_CDN_BASE_URL = "https://files.turath.io"
        const val WEB_APP_BASE_URL = "https://app.turath.io"
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        private val ARABIC_TITLE_STOPWORDS = setOf(
            "كتاب", "في", "من", "الي", "عن", "علي", "مع", "بن", "ابن", "ابي", "ابو",
            "امام", "شرح", "تفسير", "سنن", "صحيح", "مسند", "جامع", "مختصر", "تحفه",
            "رساله", "الاسلام", "المسلمين", "العظيم", "الكبير", "الصغير", "الشريف", "الكريم"
        )
    }
}
