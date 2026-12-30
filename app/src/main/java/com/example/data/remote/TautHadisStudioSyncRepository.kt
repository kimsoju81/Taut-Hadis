package com.example.data.remote

import android.util.Log
import com.example.data.local.CachedBookStructureEntity
import com.example.data.local.CachedKitabEntryEntity
import com.example.data.local.CachedPageTranslationEntity
import com.example.data.local.KitabCatalogData
import com.example.ui.model.CatalogKitabItem
import com.example.ui.model.KitabModuleCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Real HTTP + IndexedDB JSON connector for https://tauthadis.ai.studio
 *
 * Strictly honest behavior:
 * - Discovers and validates real JSON / IndexedDB export endpoints on tauthadis.ai.studio.
 * - Never fabricates missing JSON records or translations.
 * - Parses IndexedDB dumps (Dexie / objectStores / multi-table JSON), kitab manifests,
 *   and individual full-edition kitab JSON files (volumes, chapters/TOC, pages, translations).
 */
class TautHadisStudioSyncRepository(
    private val client: OkHttpClient = NetworkClient.okHttpClient
) {
    data class DiscoveredJsonLink(
        val url: String,
        val fileName: String,
        val sourceType: String
    )

    data class DiscoveryReport(
        val normalizedBaseUrl: String,
        val baseReachable: Boolean,
        val discoveredLinks: List<DiscoveredJsonLink>,
        val diagnosticMessage: String
    )

    data class ParsedJsonBundle(
        val sourceUrl: String,
        val entries: List<CachedKitabEntryEntity>,
        val structures: List<CachedBookStructureEntity>,
        val translations: List<CachedPageTranslationEntity>,
        val childJsonUrls: List<String>
    ) {
        val totalRecords: Int
            get() = entries.size + structures.size + translations.size
    }

    fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().ifBlank { DEFAULT_STUDIO_BASE_URL }
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return withScheme.trimEnd('/')
    }

    fun isValidHttpUrl(raw: String): Boolean {
        val httpUrl = raw.trim().toHttpUrlOrNull() ?: return false
        return httpUrl.scheme == "https" || httpUrl.scheme == "http"
    }

    /**
     * Scans the configured tauthadis.ai.studio base URL for linked JSON manifests,
     * IndexedDB JSON dumps, and kitab JSON endpoints.
     */
    suspend fun discoverLinkedSources(baseUrlInput: String = DEFAULT_STUDIO_BASE_URL): DiscoveryReport =
        withContext(Dispatchers.IO) {
            val baseUrl = normalizeBaseUrl(baseUrlInput)
            val parsedBase = baseUrl.toHttpUrlOrNull()
                ?: return@withContext DiscoveryReport(
                    normalizedBaseUrl = baseUrl,
                    baseReachable = false,
                    discoveredLinks = emptyList(),
                    diagnosticMessage = "Format pautan tidak sah: $baseUrl"
                )

            // If user directly entered a .json endpoint, validate it immediately
            if (baseUrl.lowercase().endsWith(".json")) {
                val probe = probeJsonEndpoint(baseUrl)
                return@withContext if (probe != null) {
                    DiscoveryReport(
                        normalizedBaseUrl = baseUrl,
                        baseReachable = true,
                        discoveredLinks = listOf(probe),
                        diagnosticMessage = "Pautan JSON sah ditemui di $baseUrl"
                    )
                } else {
                    DiscoveryReport(
                        normalizedBaseUrl = baseUrl,
                        baseReachable = false,
                        discoveredLinks = emptyList(),
                        diagnosticMessage = "Pautan $baseUrl tidak memulangkan fail JSON sah (mungkin memerlukan log masuk atau tidak wujud)."
                    )
                }
            }

            // 1. Fetch base homepage to inspect reachability and extract any linked *.json paths
            var baseReachable = false
            var baseHttpCode = 0
            val candidateUrls = linkedSetOf<String>()

            runCatching {
                val req = Request.Builder()
                    .url(baseUrl)
                    .header("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
                    .header("Origin", baseUrl)
                    .header("Referer", "$baseUrl/")
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .build()
                client.newCall(req).execute().use { resp ->
                    baseHttpCode = resp.code
                    baseReachable = resp.isSuccessful
                    val body = resp.body?.string().orEmpty()
                    val contentType = resp.header("Content-Type").orEmpty().lowercase()
                    if (resp.isSuccessful && looksLikeJson(body, contentType)) {
                        candidateUrls.add(baseUrl)
                    } else if (body.isNotBlank()) {
                        extractJsonLinksFromDocument(body, baseUrl).forEach { candidateUrls.add(it) }
                    } else {
                        Unit
                    }
                }
            }.onFailure {
                if (it is CancellationException) throw it
                Log.w(TAG, "Base probe failed for $baseUrl: ${it.message}")
            }

            // 2. Add standard IndexedDB / JSON data paths on tauthadis.ai.studio
            STANDARD_JSON_PATHS.forEach { relPath ->
                val resolved = parsedBase.resolve(relPath)?.toString()
                if (resolved != null) candidateUrls.add(resolved)
            }

            // 3. Probe all unique candidates concurrently and keep only genuine JSON endpoints
            val verified = coroutineScope {
                candidateUrls.take(24).map { url ->
                    async(Dispatchers.IO) { probeJsonEndpoint(url) }
                }.awaitAll().filterNotNull()
            }.distinctBy { it.url }

            val message = when {
                verified.isNotEmpty() ->
                    "Ditemui ${verified.size} pautan data JSON/IndexedDB sah daripada $baseUrl."
                baseHttpCode in 401..403 ->
                    "$baseUrl memerlukan pengesahan pelayar (HTTP $baseHttpCode). Sila eksport fail IndexedDB (.json) daripada tauthadis.ai.studio di pelayar dan import di bawah."
                baseReachable ->
                    "$baseUrl berjaya dicapai, tetapi tiada fail JSON awam terbuka ditemui (data IndexedDB pelayar disimpan setempat di pelayar). Anda boleh masukkan URL fail .json khusus atau import fail eksport IndexedDB (.json) di bawah."
                else ->
                    "Tidak dapat mencapai $baseUrl secara terus (HTTP $baseHttpCode / rangkaian terhad). Anda masih boleh masukkan URL fail .json langsung atau import fail eksport IndexedDB (.json) daripada peranti."
            }

            DiscoveryReport(
                normalizedBaseUrl = baseUrl,
                baseReachable = baseReachable,
                discoveredLinks = verified,
                diagnosticMessage = message
            )
        }

    /**
     * Downloads a single JSON or IndexedDB export URL and parses all kitab entries,
     * volume/chapter structures, authentic Malay translations, and nested JSON links.
     */
    suspend fun downloadAndParseJsonUrl(url: String): Result<ParsedJsonBundle> =
        withContext(Dispatchers.IO) {
            if (!isValidHttpUrl(url)) {
                return@withContext Result.failure(IllegalArgumentException("URL tidak sah: $url"))
            }
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json, text/plain;q=0.9")
                    .header("Origin", DEFAULT_STUDIO_BASE_URL)
                    .header("Referer", "$DEFAULT_STUDIO_BASE_URL/")
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("HTTP ${response.code} semasa memuat turun $url")
                        )
                    }
                    val contentType = response.header("Content-Type").orEmpty().lowercase()
                    val body = response.body?.string().orEmpty().trim()
                    if (!looksLikeJson(body, contentType)) {
                        return@withContext Result.failure(
                            IllegalStateException("Respons daripada $url bukan fail JSON sah (mungkin halaman HTML log masuk).")
                        )
                    }
                    Result.success(parseJsonPayload(rawJson = body, sourceUrl = url))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Parses any IndexedDB dump (Dexie, generic objectStores, multi-table backup),
     * kitab manifest, or full single-book JSON payload into Room entities.
     * NEVER alters Arabic text and NEVER fabricates Malay translations.
     */
    fun parseJsonPayload(rawJson: String, sourceUrl: String): ParsedJsonBundle {
        val entries = mutableListOf<CachedKitabEntryEntity>()
        val structures = mutableListOf<CachedBookStructureEntity>()
        val translations = mutableListOf<CachedPageTranslationEntity>()
        val childUrls = linkedSetOf<String>()

        val parsedRoot = JSONTokener(rawJson.trim()).nextValue()
        when (parsedRoot) {
            is JSONObject -> {
                parseJsonObjectRoot(
                    root = parsedRoot,
                    sourceUrl = sourceUrl,
                    entriesOut = entries,
                    structuresOut = structures,
                    translationsOut = translations,
                    childUrlsOut = childUrls
                )
            }
            is JSONArray -> {
                parseJsonArrayRecords(
                    arr = parsedRoot,
                    sourceUrl = sourceUrl,
                    entriesOut = entries,
                    structuresOut = structures,
                    translationsOut = translations,
                    childUrlsOut = childUrls
                )
            }
            else -> throw IllegalArgumentException("Format JSON tidak dikenali.")
        }

        return ParsedJsonBundle(
            sourceUrl = sourceUrl,
            entries = entries.distinctBy { "${it.bookId}_${it.pageNumber}" },
            structures = structures.distinctBy { it.bookId },
            translations = translations.distinctBy { "${it.bookId}_${it.pageNumber}" },
            childJsonUrls = childUrls.toList()
        )
    }

    private fun parseJsonObjectRoot(
        root: JSONObject,
        sourceUrl: String,
        entriesOut: MutableList<CachedKitabEntryEntity>,
        structuresOut: MutableList<CachedBookStructureEntity>,
        translationsOut: MutableList<CachedPageTranslationEntity>,
        childUrlsOut: MutableSet<String>
    ) {
        // 1. Dexie.js IndexedDB Export format: { formatName: "dexie", data: { data: [ { tableName, rows } ] } }
        val dexieData = root.optJSONObject("data")
        val dexieTables = dexieData?.optJSONArray("data")
        if (dexieTables != null) {
            for (i in 0 until dexieTables.length()) {
                val tbl = dexieTables.optJSONObject(i) ?: continue
                val rows = tbl.optJSONArray("rows") ?: continue
                parseJsonArrayRecords(rows, sourceUrl, entriesOut, structuresOut, translationsOut, childUrlsOut)
            }
        }

        // 2. Generic IndexedDB objectStores / stores wrapper: { stores: { books: [...], pages: [...] } }
        listOf("stores", "objectStores", "tables", "indexeddb", "database").forEach { key ->
            val container = root.optJSONObject(key)
            if (container != null) {
                val names = container.keys()
                while (names.hasNext()) {
                    val storeName = names.next()
                    val arr = container.optJSONArray(storeName)
                    if (arr != null) {
                        parseJsonArrayRecords(arr, sourceUrl, entriesOut, structuresOut, translationsOut, childUrlsOut)
                    }
                }
            }
        }

        // 3. Manifest child JSON file arrays
        listOf("files", "jsonFiles", "json_files", "urls", "datasets", "chunks", "shards").forEach { key ->
            val arr = root.optJSONArray(key) ?: return@forEach
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                when (item) {
                    is String -> resolveChildJsonUrl(item, sourceUrl)?.let { childUrlsOut.add(it) }
                    is JSONObject -> {
                        val link = item.optString("url")
                            .ifBlank { item.optString("jsonUrl") }
                            .ifBlank { item.optString("file") }
                            .ifBlank { item.optString("path") }
                        resolveChildJsonUrl(link, sourceUrl)?.let { childUrlsOut.add(it) }
                    }
                }
            }
        }

        // 4. Direct top-level collections (book_structures, cached_kitab_entries, books, kitab, pages, translations, items, data)
        val collectionKeys = listOf(
            "book_structures", "structures", "books", "kitab", "kitabs",
            "cached_kitab_entries", "entries", "pages", "hadiths", "records", "items",
            "cached_page_translations", "translations", "data"
        )
        var foundKnownCollection = false
        collectionKeys.forEach { key ->
            val arr = root.optJSONArray(key) ?: return@forEach
            foundKnownCollection = true
            parseJsonArrayRecords(arr, sourceUrl, entriesOut, structuresOut, translationsOut, childUrlsOut)
        }

        // 5. Single-kitab JSON object (supports TautHadis JSON format: { meta, indexes: { volumes, volume_bounds, page_map, headings }, pages })
        val rootMeta = optJsonObjectOrParsedString(root, "meta")
        val rootIndexes = optJsonObjectOrParsedString(root, "indexes")
        val directBookId = extractBookId(root).takeIf { it > 0 }
            ?: rootMeta?.let { extractBookId(it) }
            ?: -1
        val hasSingleBookMeta = directBookId > 0 ||
            rootMeta != null ||
            rootIndexes != null ||
            root.has("arabicText") ||
            root.has("arabicExcerpt") ||
            root.has("text") ||
            root.has("volumes") ||
            root.has("volume_bounds") ||
            root.has("page_map") ||
            root.has("toc") ||
            root.has("headings")

        if (hasSingleBookMeta && (!foundKnownCollection || rootIndexes != null || root.has("volumes") || root.has("volume_bounds") || root.has("page_map") || root.has("toc") || root.has("headings") || root.has("pages"))) {
            parseSingleRecordObject(
                obj = root,
                sourceUrl = sourceUrl,
                entriesOut = entriesOut,
                structuresOut = structuresOut,
                translationsOut = translationsOut,
                childUrlsOut = childUrlsOut
            )
        }
    }

    private fun parseJsonArrayRecords(
        arr: JSONArray,
        sourceUrl: String,
        entriesOut: MutableList<CachedKitabEntryEntity>,
        structuresOut: MutableList<CachedBookStructureEntity>,
        translationsOut: MutableList<CachedPageTranslationEntity>,
        childUrlsOut: MutableSet<String>
    ) {
        for (i in 0 until arr.length()) {
            val item = arr.opt(i)
            when (item) {
                is String -> resolveChildJsonUrl(item, sourceUrl)?.let { childUrlsOut.add(it) }
                is JSONObject -> parseSingleRecordObject(
                    obj = item,
                    sourceUrl = sourceUrl,
                    entriesOut = entriesOut,
                    structuresOut = structuresOut,
                    translationsOut = translationsOut,
                    childUrlsOut = childUrlsOut
                )
            }
        }
    }

    private fun parseSingleRecordObject(
        obj: JSONObject,
        sourceUrl: String,
        entriesOut: MutableList<CachedKitabEntryEntity>,
        structuresOut: MutableList<CachedBookStructureEntity>,
        translationsOut: MutableList<CachedPageTranslationEntity>,
        childUrlsOut: MutableSet<String>
    ) {
        // Check if this object points to a separate downloadable JSON file
        val nestedUrl = obj.optString("jsonUrl")
            .ifBlank { obj.optString("json_url") }
            .ifBlank { obj.optString("dataUrl") }
            .ifBlank { obj.optString("file") }
            .ifBlank {
                val u = obj.optString("url")
                if (u.lowercase().endsWith(".json")) u else ""
            }
        resolveChildJsonUrl(nestedUrl, sourceUrl)?.let { childUrlsOut.add(it) }

        // Support TautHadis JSON format where "meta" and "indexes" may be serialized JSON Strings or JSONObjects
        val metaObj = optJsonObjectOrParsedString(obj, "meta")
        val indexesObj = optJsonObjectOrParsedString(obj, "indexes")

        val titleMalay = obj.optString("bookTitle")
            .ifBlank { obj.optString("titleMalay") }
            .ifBlank { obj.optString("title") }
            .ifBlank { metaObj?.optString("titleMalay").orEmpty() }
            .trim()
        val titleArabic = obj.optString("bookTitleArabic")
            .ifBlank { obj.optString("titleArabic") }
            .ifBlank { obj.optString("arabicTitle") }
            .ifBlank { obj.optString("arabic_name") }
            .ifBlank { metaObj?.optString("name").orEmpty() }
            .ifBlank { metaObj?.optString("title").orEmpty() }
            .ifBlank { obj.optString("name") }
            .trim()

        val rawRemoteBookId = extractBookId(obj).takeIf { it > 0 }
            ?: metaObj?.let { extractBookId(it) }?.takeIf { it > 0 }
            ?: -1

        val matchedCatalog = matchCatalogItem(rawRemoteBookId, titleMalay, titleArabic)
        val catalogBookId = matchedCatalog?.turathBookIdHint
            ?: rawRemoteBookId.takeIf { it > 0 }
            ?: return
        val resolvedStudioBookId = obj.optInt("resolvedTurathBookId", 0).takeIf { it > 0 }
            ?: rawRemoteBookId.takeIf { it > 0 }
            ?: catalogBookId

        val resolvedMalayTitle = titleMalay.ifBlank { matchedCatalog?.titleMalay ?: titleArabic.ifBlank { "Kitab #$catalogBookId" } }
        val resolvedArabicTitle = titleArabic.ifBlank { matchedCatalog?.titleArabic ?: resolvedMalayTitle }
        val author = obj.optString("authorName")
            .ifBlank { obj.optString("author_name") }
            .ifBlank { metaObj?.optString("author_name").orEmpty() }
            .ifBlank { obj.optString("author").takeIf { !it.startsWith("{") }.orEmpty() }
            .ifBlank { matchedCatalog?.author ?: "Ulama Muktabar" }
            .trim()
        val moduleId = obj.optString("moduleId")
            .ifBlank { obj.optString("module") }
            .ifBlank { matchedCatalog?.module?.id ?: KitabModuleCategory.KITAB_HADIS.id }

        // A. Parse Structure (TautHadis JSON indexes.volumes + indexes.volume_bounds + indexes.page_map + indexes.headings/toc)
        val volumeNames = optJsonArrayOrParsedString(indexesObj, "volumes")
            ?: optJsonArrayOrParsedString(metaObj, "volumes")
            ?: optJsonArrayOrParsedString(obj, "volumes")
        val rawVolumeBounds: Any? = optJsonObjectOrParsedString(indexesObj, "volume_bounds")
            ?: optJsonArrayOrParsedString(indexesObj, "volume_bounds")
            ?: optJsonObjectOrParsedString(metaObj, "volume_bounds")
            ?: optJsonArrayOrParsedString(metaObj, "volume_bounds")
            ?: optJsonObjectOrParsedString(obj, "volume_bounds")
            ?: optJsonArrayOrParsedString(obj, "volume_bounds")
            ?: obj.optJSONArray("volumes")
            ?: indexesObj?.opt("volume_bounds")
        val pageMap = optJsonArrayOrParsedString(indexesObj, "page_map")
            ?: optJsonArrayOrParsedString(metaObj, "page_map")
            ?: optJsonArrayOrParsedString(obj, "page_map")
        val rawToc = optJsonArrayOrParsedString(indexesObj, "headings")
            ?: optJsonArrayOrParsedString(metaObj, "headings")
            ?: optJsonArrayOrParsedString(obj, "toc")
            ?: optJsonArrayOrParsedString(obj, "headings")
            ?: optJsonArrayOrParsedString(obj, "chapters")
        val pageHeadingsObj = optJsonObjectOrParsedString(indexesObj, "page_headings")
            ?: optJsonObjectOrParsedString(obj, "page_headings")
        val maxPageHeadingsKey = pageHeadingsObj?.let { ph ->
            var maxK = 0
            val iter = ph.keys()
            while (iter.hasNext()) {
                val k = iter.next().toIntOrNull() ?: 0
                if (k > maxK) maxK = k
            }
            maxK
        } ?: 0
        val pagesArr = obj.optJSONArray("pages")

        val hasStructureData = rawVolumeBounds != null ||
            volumeNames != null ||
            pageMap != null ||
            rawToc != null ||
            obj.optInt("totalPages", 0) > 1 ||
            (metaObj?.optInt("pages_count", 0) ?: 0) > 1

        if (hasStructureData) {
            val baseTotalPages = maxOf(
                obj.optInt("totalPages", obj.optInt("pages_count", obj.optInt("pagesCount", 0))),
                metaObj?.optInt("pages_count", metaObj.optInt("pages", 0)) ?: 0,
                pageMap?.length() ?: 0,
                maxPageHeadingsKey,
                pagesArr?.length() ?: 0,
                1
            )
            val normalizedVolumes = normalizeVolumesToJsonArray(
                rawVolumes = rawVolumeBounds,
                volumeNames = volumeNames,
                pageMap = pageMap,
                totalPages = baseTotalPages
            )
            var maxVolEnd = baseTotalPages
            for (vIdx in 0 until normalizedVolumes.length()) {
                val endPg = normalizedVolumes.optJSONObject(vIdx)?.optInt("endPage", 0) ?: 0
                if (endPg > maxVolEnd) maxVolEnd = endPg
            }
            val normalizedToc = normalizeTocToJsonArray(rawToc)
            val hasRealStructure = normalizedToc.length() > 0 || normalizedVolumes.length() > 1 || maxVolEnd > 1
            structuresOut.add(
                CachedBookStructureEntity(
                    bookId = catalogBookId,
                    resolvedTurathBookId = resolvedStudioBookId,
                    titleMalay = resolvedMalayTitle,
                    titleArabic = resolvedArabicTitle,
                    authorName = author,
                    totalPages = maxVolEnd,
                    volumesJson = normalizedVolumes.toString(),
                    tocJson = normalizedToc.toString(),
                    isRemoteVerified = obj.optBoolean("isRemoteVerified", hasRealStructure),
                    sourceUrl = sourceUrl,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

        // B. Parse embedded pages array inside a single book object (supporting stringified page.meta!)
        if (pagesArr != null && pagesArr.length() > 0) {
            for (pIdx in 0 until pagesArr.length()) {
                val pObj = pagesArr.optJSONObject(pIdx) ?: continue
                val pMeta = optJsonObjectOrParsedString(pObj, "meta")
                val pageNum = pObj.optInt("pageNumber", pObj.optInt("pg", pIdx + 1)).coerceAtLeast(1)
                val vol = pMeta?.optString("vol")?.takeIf { it.isNotBlank() && !it.equals("null", true) }
                    ?: pObj.optString("volume").ifBlank { pObj.optString("vol") }.ifBlank { "1" }
                val heading = extractHeadingFromMeta(pMeta)
                    .ifBlank { pObj.optString("heading") }
                    .ifBlank { pObj.optString("chapter") }
                    .ifBlank { pObj.optString("bab") }
                val arabicText = pObj.optString("arabicText")
                    .ifBlank { pObj.optString("arabicExcerpt") }
                    .ifBlank { pObj.optString("text") }
                    .ifBlank { pObj.optString("content") }
                val malayTrans = pObj.optString("malayTranslation")
                    .ifBlank { pObj.optString("translation") }
                    .ifBlank { pObj.optString("malay") }
                    .ifBlank { pObj.optString("terjemahan") }
                val transSource = pObj.optString("translationSource")
                    .ifBlank { pObj.optString("sourceLabel") }
                    .ifBlank { if (malayTrans.isNotBlank()) "tauthadis.ai.studio (JSON)" else "" }

                if (arabicText.isNotBlank()) {
                    entriesOut.add(
                        CachedKitabEntryEntity(
                            bookId = catalogBookId,
                            moduleId = moduleId,
                            bookTitle = resolvedMalayTitle,
                            bookTitleArabic = resolvedArabicTitle,
                            authorName = author,
                            pageNumber = pageNum,
                            volume = vol,
                            heading = heading,
                            arabicExcerpt = arabicText,
                            malaySummary = pObj.optString("malaySummary").ifBlank { matchedCatalog?.starterMalaySummary.orEmpty() },
                            malayTranslation = malayTrans,
                            translationSource = transSource,
                            keywords = pObj.optString("keywords").ifBlank { matchedCatalog?.keywords.orEmpty() },
                            sourceUrl = sourceUrl
                        )
                    )
                }
                if (malayTrans.isNotBlank()) {
                    translationsOut.add(
                        CachedPageTranslationEntity(
                            bookId = catalogBookId,
                            pageNumber = pageNum,
                            malayTranslation = malayTrans,
                            sourceLabel = transSource
                        )
                    )
                }
            }
            return
        }

        // C. Parse flat page / entry / translation record (supporting TautHadis JSON stringified "meta")
        val pageNum = obj.optInt("pageNumber", obj.optInt("pg", obj.optInt("page", 1))).coerceAtLeast(1)
        val vol = metaObj?.optString("vol")?.takeIf { it.isNotBlank() && !it.equals("null", true) }
            ?: obj.optString("volume").ifBlank { obj.optString("vol") }.ifBlank { "1" }
        val heading = extractHeadingFromMeta(metaObj)
            .ifBlank { obj.optString("heading") }
            .ifBlank { obj.optString("chapter") }
            .ifBlank { obj.optString("bab") }
        val arabicText = obj.optString("arabicText")
            .ifBlank { obj.optString("arabicExcerpt") }
            .ifBlank { obj.optString("arabic") }
            .ifBlank { obj.optString("text") }
            .ifBlank { obj.optString("matan") }
        val malayTrans = obj.optString("malayTranslation")
            .ifBlank { obj.optString("translation") }
            .ifBlank { obj.optString("terjemahan") }
            .ifBlank { obj.optString("malay") }
        val transSource = obj.optString("translationSource")
            .ifBlank { obj.optString("sourceLabel") }
            .ifBlank { if (malayTrans.isNotBlank()) "tauthadis.ai.studio (JSON)" else "" }

        if (arabicText.isNotBlank()) {
            entriesOut.add(
                CachedKitabEntryEntity(
                    bookId = catalogBookId,
                    moduleId = moduleId,
                    bookTitle = resolvedMalayTitle,
                    bookTitleArabic = resolvedArabicTitle,
                    authorName = author,
                    pageNumber = pageNum,
                    volume = vol,
                    heading = heading,
                    arabicExcerpt = arabicText,
                    malaySummary = obj.optString("malaySummary").ifBlank { matchedCatalog?.starterMalaySummary.orEmpty() },
                    malayTranslation = malayTrans,
                    translationSource = transSource,
                    keywords = obj.optString("keywords").ifBlank { matchedCatalog?.keywords.orEmpty() },
                    sourceUrl = sourceUrl
                )
            )
        }

        if (malayTrans.isNotBlank()) {
            translationsOut.add(
                CachedPageTranslationEntity(
                    bookId = catalogBookId,
                    pageNumber = pageNum,
                    malayTranslation = malayTrans,
                    sourceLabel = transSource
                )
            )
        }
    }

    private fun extractBookId(obj: JSONObject): Int {
        val candidates = listOf("bookId", "book_id", "turathBookId", "turath_id", "turathBookIdHint", "id")
        for (key in candidates) {
            if (!obj.has(key)) continue
            val intVal = obj.optInt(key, -1)
            if (intVal > 0) return intVal
            val strVal = obj.optString(key).trim().toIntOrNull()
            if (strVal != null && strVal > 0) return strVal
        }
        return -1
    }

    private fun matchCatalogItem(bookId: Int, titleMalay: String, titleArabic: String): CatalogKitabItem? {
        if (bookId > 0) {
            KitabCatalogData.all110Kitab.firstOrNull {
                it.turathBookIdHint == bookId || it.localId == bookId
            }?.let { return it }
        }
        val cleanMalay = titleMalay.lowercase().trim()
        val normArabic = normalizeArabic(titleArabic)
        if (cleanMalay.isNotBlank() || normArabic.isNotBlank()) {
            return KitabCatalogData.all110Kitab.firstOrNull { item ->
                val itemArabicNorm = normalizeArabic(item.titleArabic.substringBefore(" - ").substringBefore("("))
                (cleanMalay.isNotBlank() && item.titleMalay.lowercase().contains(cleanMalay)) ||
                    (normArabic.isNotBlank() && itemArabicNorm.isNotBlank() &&
                        (itemArabicNorm.contains(normArabic) || normArabic.contains(itemArabicNorm)))
            }
        }
        return null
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

    private fun optJsonObjectOrParsedString(parent: JSONObject?, key: String): JSONObject? {
        if (parent == null || !parent.has(key) || parent.isNull(key)) return null
        parent.optJSONObject(key)?.let { return it }
        val raw = parent.optString(key).trim()
        if (raw.startsWith("{")) {
            return runCatching { JSONObject(raw) }.getOrNull()
        }
        return null
    }

    private fun optJsonArrayOrParsedString(parent: JSONObject?, key: String): JSONArray? {
        if (parent == null || !parent.has(key) || parent.isNull(key)) return null
        parent.optJSONArray(key)?.let { return it }
        val raw = parent.optString(key).trim()
        if (raw.startsWith("[")) {
            return runCatching { JSONArray(raw) }.getOrNull()
        }
        return null
    }

    private fun extractHeadingFromMeta(metaObj: JSONObject?): String {
        if (metaObj == null) return ""
        val arr = optJsonArrayOrParsedString(metaObj, "headings")
        if (arr != null && arr.length() > 0) {
            val parts = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                val s = when (item) {
                    is String -> item.trim()
                    is JSONObject -> item.optString("title").ifBlank { item.optString("name") }.trim()
                    else -> ""
                }
                if (s.isNotBlank()) parts.add(s)
            }
            if (parts.isNotEmpty()) return parts.joinToString(" › ")
        }
        return metaObj.optString("heading").trim()
    }

    private fun normalizeVolumesToJsonArray(
        rawVolumes: Any?,
        volumeNames: JSONArray?,
        pageMap: JSONArray?,
        totalPages: Int
    ): JSONArray {
        val parsed = mutableListOf<JSONObject>()
        when (rawVolumes) {
            is JSONObject -> {
                val orderedKeys = linkedSetOf<String>()
                if (volumeNames != null) {
                    for (i in 0 until volumeNames.length()) {
                        val name = volumeNames.optString(i).trim()
                        if (name.isNotBlank() && !name.equals("null", true)) orderedKeys.add(name)
                    }
                }
                val extra = rawVolumes.keys()
                while (extra.hasNext()) orderedKeys.add(extra.next())

                val spans = mutableListOf<Triple<String, Int, Int>>()
                for (k in orderedKeys) {
                    val arr = rawVolumes.optJSONArray(k) ?: continue
                    if (arr.length() >= 2) {
                        spans.add(Triple(k, arr.optInt(0, 1), arr.optInt(1, 1)))
                    }
                }
                val shift = if (spans.any { it.second == 0 }) 1 else 0
                spans.forEachIndexed { idx, (k, s, e) ->
                    val start = (s + shift).coerceAtLeast(1)
                    val end = (e + shift).coerceAtLeast(start)
                    val numeric = k.toIntOrNull()?.takeIf { it > 0 }
                    val label = if (numeric != null) "Jilid $numeric" else "Jilid ${idx + 1} ($k)"
                    parsed.add(
                        JSONObject().apply {
                            put("volumeNumber", numeric ?: (idx + 1))
                            put("label", label)
                            put("startPage", start)
                            put("endPage", end)
                        }
                    )
                }
            }
            is JSONArray -> {
                for (i in 0 until rawVolumes.length()) {
                    val item = rawVolumes.opt(i)
                    when (item) {
                        is JSONObject -> {
                            val volNum = item.optInt("volumeNumber", item.optInt("vol", item.optInt("volume", i + 1)))
                            val start = item.optInt("startPage", item.optInt("start_page", item.optInt("start", 1))).coerceAtLeast(1)
                            val end = item.optInt("endPage", item.optInt("end_page", item.optInt("end", start))).coerceAtLeast(start)
                            parsed.add(
                                JSONObject().apply {
                                    put("volumeNumber", volNum)
                                    put("label", item.optString("label").ifBlank { "Jilid $volNum" })
                                    put("startPage", start)
                                    put("endPage", end)
                                }
                            )
                        }
                        is JSONArray -> if (item.length() >= 2) {
                            val start = item.optInt(0, 1).coerceAtLeast(1)
                            val end = item.optInt(1, start).coerceAtLeast(start)
                            parsed.add(
                                JSONObject().apply {
                                    put("volumeNumber", i + 1)
                                    put("label", "Jilid ${i + 1}")
                                    put("startPage", start)
                                    put("endPage", end)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Derive multi-volume ranges directly from TautHadis JSON page_map ("vol,printPage") if bounds lacked volumes
        if (parsed.size <= 1 && pageMap != null && pageMap.length() > 0) {
            val mapSpans = linkedMapOf<String, IntArray>()
            for (i in 0 until pageMap.length()) {
                val entry = pageMap.optString(i).trim()
                if (entry.isBlank() || entry.equals("null", true)) continue
                val volKey = entry.substringBefore(',').trim().ifBlank { "1" }
                val pg = i + 1
                val cur = mapSpans[volKey]
                if (cur == null) {
                    mapSpans[volKey] = intArrayOf(pg, pg)
                } else {
                    if (pg < cur[0]) cur[0] = pg
                    if (pg > cur[1]) cur[1] = pg
                }
            }
            if (mapSpans.size > parsed.size) {
                parsed.clear()
                mapSpans.entries.forEachIndexed { idx, (volKey, bounds) ->
                    val numeric = volKey.toIntOrNull()?.takeIf { it > 0 }
                    val label = if (numeric != null) "Jilid $numeric" else "Jilid ${idx + 1} ($volKey)"
                    parsed.add(
                        JSONObject().apply {
                            put("volumeNumber", numeric ?: (idx + 1))
                            put("label", label)
                            put("startPage", bounds[0])
                            put("endPage", bounds[1])
                        }
                    )
                }
            }
        }

        val out = JSONArray()
        parsed.sortedBy { it.optInt("startPage", 1) }.forEach { out.put(it) }
        if (out.length() == 0) {
            out.put(
                JSONObject().apply {
                    put("volumeNumber", 1)
                    put("label", "Jilid 1")
                    put("startPage", 1)
                    put("endPage", totalPages.coerceAtLeast(1))
                }
            )
        }
        return out
    }

    private fun normalizeTocToJsonArray(rawToc: JSONArray?): JSONArray {
        val out = JSONArray()
        if (rawToc == null) return out
        for (i in 0 until rawToc.length()) {
            val obj = rawToc.optJSONObject(i) ?: continue
            val title = obj.optString("title")
                .ifBlank { obj.optString("name") }
                .ifBlank { obj.optString("text") }
                .trim()
            if (title.isBlank()) continue
            val page = obj.optInt("pageNumber", obj.optInt("page", obj.optInt("pg", 1))).coerceAtLeast(1)
            val level = obj.optInt("level", obj.optInt("lvl", 1)).coerceIn(1, 6)
            out.put(
                JSONObject().apply {
                    put("id", obj.optString("id").ifBlank { "toc_${i}_$page" })
                    put("title", title)
                    put("pageNumber", page)
                    put("level", level)
                    put("children", normalizeTocToJsonArray(obj.optJSONArray("children")))
                }
            )
        }
        return out
    }

    private fun probeJsonEndpoint(url: String): DiscoveredJsonLink? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("Origin", DEFAULT_STUDIO_BASE_URL)
            .header("Referer", "$DEFAULT_STUDIO_BASE_URL/")
            .header("User-Agent", BROWSER_USER_AGENT)
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val preview = resp.peekBody(4096).string().trim()
                if (!looksLikeJson(preview, contentType)) return@use null

                val fileName = url.substringAfterLast('/').substringBefore('?').ifBlank { "data.json" }
                val sourceType = when {
                    fileName.contains("indexeddb", true) || fileName.contains("db", true) -> "INDEXEDDB_DUMP"
                    fileName.contains("manifest", true) || fileName.contains("index", true) -> "MANIFEST_JSON"
                    else -> "KITAB_JSON"
                }
                DiscoveredJsonLink(
                    url = url,
                    fileName = fileName,
                    sourceType = sourceType
                )
            }
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()
    }

    private fun extractJsonLinksFromDocument(htmlOrJs: String, baseUrl: String): List<String> {
        val parsedBase = baseUrl.toHttpUrlOrNull() ?: return emptyList()
        val regex = Regex("""["']((?:https?://[^"'\s]+|/?[a-zA-Z0-9_\-./]+)\.json(?:\?[^"'\s]+)?)["']""")
        val out = linkedSetOf<String>()
        regex.findAll(htmlOrJs).forEach { match ->
            val rawRef = match.groupValues[1]
            if (rawRef.contains("package.json", true) || rawRef.contains("tsconfig.json", true)) return@forEach
            val resolved = parsedBase.resolve(rawRef)?.toString()
            if (resolved != null && (resolved.startsWith("https://") || resolved.startsWith("http://"))) {
                out.add(resolved)
            }
        }
        return out.toList()
    }

    private fun resolveChildJsonUrl(rawLink: String, parentUrl: String): String? {
        val trimmed = rawLink.trim()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            return trimmed
        }
        val parent = parentUrl.toHttpUrlOrNull() ?: return null
        return parent.resolve(trimmed)?.toString()
    }

    private fun looksLikeJson(body: String, contentType: String): Boolean {
        val trimmed = body.trimStart()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("<!DOCTYPE", true) || trimmed.startsWith("<html", true)) return false
        return trimmed.startsWith("{") || trimmed.startsWith("[") ||
            (contentType.contains("application/json") && trimmed.isNotEmpty())
    }

    companion object {
        private const val TAG = "TautHadisStudioSync"
        const val DEFAULT_STUDIO_BASE_URL = "https://tauthadis.ai.studio"
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val STANDARD_JSON_PATHS = listOf(
            "/manifest.json",
            "/data/manifest.json",
            "/data/index.json",
            "/indexeddb.json",
            "/data/indexeddb.json",
            "/export/indexeddb.json",
            "/db.json",
            "/kitab.json",
            "/data/kitab.json",
            "/books/index.json",
            "/api/indexeddb",
            "/api/books",
            "/assets/data/index.json"
        )
    }
}
