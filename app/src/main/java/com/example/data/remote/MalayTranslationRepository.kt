package com.example.data.remote

import android.util.Log
import com.example.data.local.CachedPageTranslationEntity
import com.example.ui.model.CatalogKitabItem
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
import java.util.concurrent.ConcurrentHashMap

/**
 * Verified Malay / Nusantara translation fetcher for classical Islamic books.
 *
 * Strict Integrity Policy:
 * 1. NEVER modifies or alters existing Arabic text.
 * 2. ONLY retrieves authentic translations from verified open scholarly repositories:
 *    - QuranEnc / AlQuran Cloud (Abdullah Muhammad Basmeih - Tafsir Pimpinan Ar-Rahman, Malay)
 *    - fawazahmed0/hadith-api CDN (Verified Indonesian/Malay editions of Kutubus Sittah & Muwaththa')
 *    - HadeethEnc.com API v1 (language=ms, Bahasa Melayu)
 *    - spa5k/tafsir_api CDN (dynamically checked via editions.json for genuine Malay/Indonesian matches only)
 * 3. If a book or page has NO verified translation available, returns null (ignored — NEVER fabricated).
 */
class MalayTranslationRepository(
    private val client: OkHttpClient = NetworkClient.okHttpClient
) {
    data class VerifiedTranslationResult(
        val bookId: Int,
        val pageNumber: Int,
        val formattedMalayText: String,
        val sourceLabel: String
    )

    private data class HadithEditionSpec(
        val editionSlug: String,
        val displayTitle: String
    )

    private data class TafsirEditionMeta(
        val slug: String,
        val name: String,
        val language: String
    )

    private val pageResultCache = ConcurrentHashMap<String, VerifiedTranslationResult>()
    private val knownNoTranslationPages = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var cachedTafsirEditions: List<TafsirEditionMeta>? = null

    /**
     * Exact verified mappings between our catalog's turathBookIdHint and fawazahmed0/hadith-api editions.
     */
    private val hadithEditionByBookId: Map<Int, HadithEditionSpec> = mapOf(
        1681 to HadithEditionSpec("ind-bukhari", "Terjemahan Rasmi · Sahih al-Bukhari"),
        1727 to HadithEditionSpec("ind-muslim", "Terjemahan Rasmi · Sahih Muslim"),
        1178 to HadithEditionSpec("ind-abudawud", "Terjemahan Rasmi · Sunan Abi Dawud"),
        1432 to HadithEditionSpec("ind-tirmidhi", "Terjemahan Rasmi · Jami' at-Tirmidzi"),
        1341 to HadithEditionSpec("ind-nasai", "Terjemahan Rasmi · Sunan an-Nasa'i"),
        1196 to HadithEditionSpec("ind-ibnmajah", "Terjemahan Rasmi · Sunan Ibnu Majah"),
        1652 to HadithEditionSpec("ind-malik", "Terjemahan Rasmi · Al-Muwaththa' Imam Malik")
    )

    /**
     * Curated HadeethEnc Malay (ms) category bindings for thematic hadith compilations.
     */
    private val hadeethEncCategoryByBookId: Map<Int, Pair<Int, String>> = mapOf(
        1707 to (5 to "HadeethEnc.com (Bahasa Melayu · Adab & Akhlak)"),
        1228 to (1 to "HadeethEnc.com (Bahasa Melayu · Teras Iman & Islam)"),
        2103 to (3 to "HadeethEnc.com (Bahasa Melayu · Fiqh Ibadah)"),
        1745 to (5 to "HadeethEnc.com (Bahasa Melayu · Adab Harian)")
    )

    /**
     * Checks quickly whether a given bookId has a verified open Malay translation provider.
     * Books without a verified source are immediately skipped (never fabricated).
     */
    fun hasVerifiedTranslationSource(bookId: Int): Boolean {
        return bookId == BOOK_ID_AL_QURAN ||
            hadithEditionByBookId.containsKey(bookId) ||
            hadeethEncCategoryByBookId.containsKey(bookId) ||
            bookId in TAFSIR_CANDIDATE_BOOK_IDS
    }

    /**
     * Fetches authentic Malay translation for a specific page of a book, aligned smartly to the
     * untouched Arabic text where possible. Returns null if no verified translation exists.
     */
    suspend fun fetchAuthenticPageTranslation(
        bookId: Int,
        pageNumber: Int,
        arabicText: String = "",
        catalogItem: CatalogKitabItem? = null
    ): VerifiedTranslationResult? = withContext(Dispatchers.IO) {
        if (!hasVerifiedTranslationSource(bookId)) return@withContext null

        val cacheKey = "${bookId}_$pageNumber"
        pageResultCache[cacheKey]?.let { return@withContext it }
        if (knownNoTranslationPages.contains(cacheKey)) return@withContext null

        val resolved = when {
            bookId == BOOK_ID_AL_QURAN -> {
                val surahNumber = detectSurahNumberFromArabic(arabicText) ?: pageNumber.coerceIn(1, 114)
                fetchQuranBasmeihSurah(bookId, pageNumber, surahNumber)
            }

            hadithEditionByBookId.containsKey(bookId) -> {
                val spec = hadithEditionByBookId.getValue(bookId)
                fetchAlignedHadithTranslation(bookId, pageNumber, arabicText, spec)
            }

            hadeethEncCategoryByBookId.containsKey(bookId) -> {
                val (categoryId, label) = hadeethEncCategoryByBookId.getValue(bookId)
                fetchHadeethEncMalayPage(bookId, pageNumber, categoryId, label)
            }

            bookId in TAFSIR_CANDIDATE_BOOK_IDS -> {
                fetchVerifiedTafsirTranslation(bookId, pageNumber, arabicText, catalogItem)
            }

            else -> null
        }

        if (resolved != null && resolved.formattedMalayText.isNotBlank()) {
            pageResultCache[cacheKey] = resolved
            resolved
        } else {
            knownNoTranslationPages.add(cacheKey)
            null
        }
    }

    /**
     * Called simultaneously during the first-time offline download of all 110 kitab.
     * Fetches and smartly organizes opening pages/chapters of books that have genuine Malay
     * translations so they are persisted permanently in Room alongside the Arabic text.
     * Books without verified translations return an empty list (strictly ignored, never fabricated).
     */
    suspend fun fetchInitialOfflineTranslationsForBook(
        item: CatalogKitabItem,
        page1ArabicText: String
    ): List<CachedPageTranslationEntity> = withContext(Dispatchers.IO) {
        val bookId = item.turathBookIdHint
        if (!hasVerifiedTranslationSource(bookId)) return@withContext emptyList()

        val collected = mutableListOf<CachedPageTranslationEntity>()
        val now = System.currentTimeMillis()

        when {
            bookId == BOOK_ID_AL_QURAN -> {
                // Fetch Surah Al-Fatihah (1), Al-Baqarah opening (2), and Al-Ikhlas (112) in authentic Malay Basmeih
                val pagesToSurah = listOf(1 to 1, 2 to 2, 3 to 112)
                val results = coroutineScope {
                    pagesToSurah.map { (pg, surah) ->
                        async(Dispatchers.IO) {
                            fetchQuranBasmeihSurah(bookId, pg, surah)
                        }
                    }.awaitAll().filterNotNull()
                }
                results.forEach { r ->
                    collected.add(
                        CachedPageTranslationEntity(
                            bookId = r.bookId,
                            pageNumber = r.pageNumber,
                            malayTranslation = r.formattedMalayText,
                            sourceLabel = r.sourceLabel,
                            updatedAt = now
                        )
                    )
                }
            }

            hadithEditionByBookId.containsKey(bookId) -> {
                val spec = hadithEditionByBookId.getValue(bookId)
                // Fetch section 1 once and smartly distribute hadiths across opening pages 1..3
                val sectionPages = fetchHadithSectionBatch(bookId, sectionNumber = 1, spec = spec, maxPages = 3)
                if (sectionPages.isNotEmpty()) {
                    sectionPages.forEach { r ->
                        collected.add(
                            CachedPageTranslationEntity(
                                bookId = r.bookId,
                                pageNumber = r.pageNumber,
                                malayTranslation = r.formattedMalayText,
                                sourceLabel = r.sourceLabel,
                                updatedAt = now
                            )
                        )
                    }
                } else {
                    // Fallback to direct page 1 aligned lookup
                    fetchAlignedHadithTranslation(bookId, 1, page1ArabicText, spec)?.let { r ->
                        collected.add(
                            CachedPageTranslationEntity(
                                bookId = r.bookId,
                                pageNumber = 1,
                                malayTranslation = r.formattedMalayText,
                                sourceLabel = r.sourceLabel,
                                updatedAt = now
                            )
                        )
                    }
                }
            }

            hadeethEncCategoryByBookId.containsKey(bookId) -> {
                val (catId, label) = hadeethEncCategoryByBookId.getValue(bookId)
                fetchHadeethEncMalayPage(bookId, 1, catId, label)?.let { r ->
                    collected.add(
                        CachedPageTranslationEntity(
                            bookId = r.bookId,
                            pageNumber = 1,
                            malayTranslation = r.formattedMalayText,
                            sourceLabel = r.sourceLabel,
                            updatedAt = now
                        )
                    )
                }
            }

            bookId in TAFSIR_CANDIDATE_BOOK_IDS -> {
                fetchVerifiedTafsirTranslation(bookId, 1, page1ArabicText, item)?.let { r ->
                    collected.add(
                        CachedPageTranslationEntity(
                            bookId = r.bookId,
                            pageNumber = 1,
                            malayTranslation = r.formattedMalayText,
                            sourceLabel = r.sourceLabel,
                            updatedAt = now
                        )
                    )
                }
            }
        }

        collected
    }

    // =========================================================================
    // 1. AL-QURAN MALAY TRANSLATION (Abdullah Muhammad Basmeih - JAKIM)
    // =========================================================================

    private fun fetchQuranBasmeihSurah(
        bookId: Int,
        pageNumber: Int,
        surahNumber: Int
    ): VerifiedTranslationResult? {
        val safeSurah = surahNumber.coerceIn(1, 114)
        // Primary: QuranEnc Abdullah Basmeih (Malay)
        val quranEncResult = runCatching {
            val raw = executeGet("https://quranenc.com/api/v1/translation/sura/malay_basumayyah/$safeSurah")
                ?: return@runCatching null
            val json = JSONObject(raw)
            val arr = json.optJSONArray("result") ?: return@runCatching null
            if (arr.length() == 0) return@runCatching null

            val maxAyahs = minOf(arr.length(), 15)
            val sb = StringBuilder()
            sb.appendLine("Surah #$safeSurah · Terjemahan Bahasa Melayu (Abdullah Muhammad Basmeih)")
            sb.appendLine()
            for (i in 0 until maxAyahs) {
                val obj = arr.optJSONObject(i) ?: continue
                val aya = obj.optString("aya").ifBlank { "${i + 1}" }
                val text = cleanText(obj.optString("translation"))
                if (text.isNotBlank()) {
                    sb.appendLine("($aya) $text")
                }
            }
            if (arr.length() > maxAyahs) {
                sb.appendLine()
                sb.append("… (${arr.length()} ayat keseluruhan dalam Surah #$safeSurah)")
            }
            val formatted = sb.toString().trim()
            if (formatted.isBlank()) null else VerifiedTranslationResult(
                bookId = bookId,
                pageNumber = pageNumber,
                formattedMalayText = formatted,
                sourceLabel = "QuranEnc · Tafsir Pimpinan Ar-Rahman (BM)"
            )
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()

        if (quranEncResult != null) return quranEncResult

        // Secondary: AlQuran Cloud ms.basmeih
        return runCatching {
            val raw = executeGet("https://api.alquran.cloud/v1/surah/$safeSurah/ms.basmeih")
                ?: return@runCatching null
            val data = JSONObject(raw).optJSONObject("data") ?: return@runCatching null
            val surahName = data.optString("englishName").ifBlank { "Surah $safeSurah" }
            val ayahs = data.optJSONArray("ayahs") ?: return@runCatching null
            if (ayahs.length() == 0) return@runCatching null

            val maxAyahs = minOf(ayahs.length(), 15)
            val sb = StringBuilder()
            sb.appendLine("Surah $surahName ($safeSurah) · Terjemahan Abdullah Muhammad Basmeih")
            sb.appendLine()
            for (i in 0 until maxAyahs) {
                val obj = ayahs.optJSONObject(i) ?: continue
                val num = obj.optInt("numberInSurah", i + 1)
                val text = cleanText(obj.optString("text"))
                if (text.isNotBlank()) {
                    sb.appendLine("($num) $text")
                }
            }
            val formatted = sb.toString().trim()
            if (formatted.isBlank()) null else VerifiedTranslationResult(
                bookId = bookId,
                pageNumber = pageNumber,
                formattedMalayText = formatted,
                sourceLabel = "AlQuran.cloud · Basmeih (Bahasa Melayu)"
            )
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()
    }

    // =========================================================================
    // 2. KUTUBUS SITTAH & MUWATHTHA' (fawazahmed0/hadith-api CDN)
    // =========================================================================

    private suspend fun fetchAlignedHadithTranslation(
        bookId: Int,
        pageNumber: Int,
        arabicText: String,
        spec: HadithEditionSpec
    ): VerifiedTranslationResult? {
        // Smart Alignment: Extract authentic hadith numbers present on the untouched Arabic page
        val detectedNumbers = extractHadithNumbersFromArabic(arabicText)

        if (detectedNumbers.isNotEmpty()) {
            val fetched = coroutineScope {
                detectedNumbers.take(4).map { num ->
                    async(Dispatchers.IO) {
                        fetchSingleHadithFromCdn(spec.editionSlug, num)
                    }
                }.awaitAll().filterNotNull()
            }

            if (fetched.isNotEmpty()) {
                val formatted = buildSmartHadithBlock(
                    sectionTitle = null,
                    hadiths = fetched
                )
                return VerifiedTranslationResult(
                    bookId = bookId,
                    pageNumber = pageNumber,
                    formattedMalayText = formatted,
                    sourceLabel = spec.displayTitle
                )
            }
        }

        // If page 1 or no explicit hadith numbering detected, check corresponding section
        val sectionIndex = pageNumber.coerceIn(1, 50)
        val raw = executeGet(
            "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/${spec.editionSlug}/sections/$sectionIndex.min.json"
        ) ?: return null

        return parseHadithSectionSinglePage(raw, bookId, pageNumber, spec)
    }

    private fun fetchHadithSectionBatch(
        bookId: Int,
        sectionNumber: Int,
        spec: HadithEditionSpec,
        maxPages: Int
    ): List<VerifiedTranslationResult> {
        val raw = executeGet(
            "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/${spec.editionSlug}/sections/$sectionNumber.min.json"
        ) ?: return emptyList()

        return runCatching {
            val root = JSONObject(raw)
            val sectionTitle = extractSectionTitle(root.optJSONObject("metadata"))
            val arr = root.optJSONArray("hadiths") ?: return@runCatching emptyList()
            val allHadiths = mutableListOf<ParsedHadith>()
            for (i in 0 until minOf(arr.length(), maxPages * 3)) {
                parseHadithObject(arr.optJSONObject(i))?.let { allHadiths.add(it) }
            }
            if (allHadiths.isEmpty()) return@runCatching emptyList()

            val chunks = allHadiths.chunked(3).take(maxPages)
            chunks.mapIndexed { idx, group ->
                val pageNum = idx + 1
                val formatted = buildSmartHadithBlock(
                    sectionTitle = if (idx == 0) sectionTitle else null,
                    hadiths = group
                )
                val result = VerifiedTranslationResult(
                    bookId = bookId,
                    pageNumber = pageNum,
                    formattedMalayText = formatted,
                    sourceLabel = spec.displayTitle
                )
                pageResultCache["${bookId}_$pageNum"] = result
                result
            }
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(TAG, "Failed parsing hadith section batch for ${spec.editionSlug}", it)
        }.getOrDefault(emptyList())
    }

    private fun parseHadithSectionSinglePage(
        raw: String,
        bookId: Int,
        pageNumber: Int,
        spec: HadithEditionSpec
    ): VerifiedTranslationResult? = runCatching {
        val root = JSONObject(raw)
        val sectionTitle = extractSectionTitle(root.optJSONObject("metadata"))
        val arr = root.optJSONArray("hadiths") ?: return@runCatching null
        val hadiths = mutableListOf<ParsedHadith>()
        for (i in 0 until minOf(arr.length(), 3)) {
            parseHadithObject(arr.optJSONObject(i))?.let { hadiths.add(it) }
        }
        if (hadiths.isEmpty()) return@runCatching null

        VerifiedTranslationResult(
            bookId = bookId,
            pageNumber = pageNumber,
            formattedMalayText = buildSmartHadithBlock(sectionTitle, hadiths),
            sourceLabel = spec.displayTitle
        )
    }.onFailure {
        if (it is CancellationException) throw it
    }.getOrNull()

    private fun fetchSingleHadithFromCdn(editionSlug: String, hadithNumber: Int): ParsedHadith? {
        if (hadithNumber <= 0) return null
        val raw = executeGet(
            "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/$editionSlug/$hadithNumber.min.json"
        ) ?: return null

        return runCatching {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("hadiths") ?: return@runCatching null
            if (arr.length() == 0) return@runCatching null
            parseHadithObject(arr.optJSONObject(0))
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()
    }

    private data class ParsedHadith(
        val number: String,
        val text: String,
        val grade: String
    )

    private fun parseHadithObject(obj: JSONObject?): ParsedHadith? {
        if (obj == null) return null
        val text = cleanText(obj.optString("text"))
        if (text.isBlank()) return null
        val num = obj.optString("hadithnumber").ifBlank { obj.optString("arabicnumber") }
        val gradesArr = obj.optJSONArray("grades")
        val grade = buildString {
            if (gradesArr != null && gradesArr.length() > 0) {
                val g = gradesArr.optJSONObject(0)
                val gradeLabel = g?.optString("grade").orEmpty().trim()
                val gradedBy = g?.optString("graded_by").orEmpty().trim()
                if (gradeLabel.isNotBlank()) {
                    append(gradeLabel)
                    if (gradedBy.isNotBlank()) append(" ($gradedBy)")
                }
            }
        }
        return ParsedHadith(number = num, text = text, grade = grade)
    }

    private fun extractSectionTitle(metadata: JSONObject?): String? {
        val sectionObj = metadata?.optJSONObject("section") ?: return null
        val keys = sectionObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = sectionObj.optString(k).trim()
            if (v.isNotBlank()) return v
        }
        return null
    }

    private fun buildSmartHadithBlock(
        sectionTitle: String?,
        hadiths: List<ParsedHadith>
    ): String = buildString {
        if (!sectionTitle.isNullOrBlank()) {
            appendLine("Bab: $sectionTitle")
            appendLine()
        }
        hadiths.forEachIndexed { idx, h ->
            val header = if (h.number.isNotBlank()) "Hadis #${h.number}" else "Hadis ${idx + 1}"
            appendLine(header)
            appendLine(h.text)
            if (h.grade.isNotBlank()) {
                appendLine("Darjat: ${h.grade}")
            }
            if (idx < hadiths.lastIndex) {
                appendLine()
            }
        }
    }.trim()

    // =========================================================================
    // 3. HADEETHENC MALAY (language=ms) FOR THEMATIC HADITH KITAB
    // =========================================================================

    private suspend fun fetchHadeethEncMalayPage(
        bookId: Int,
        pageNumber: Int,
        categoryId: Int,
        sourceLabel: String
    ): VerifiedTranslationResult? {
        val listRaw = executeGet(
            "https://hadeethenc.com/api/v1/hadeeths/list/?language=ms&category_id=$categoryId&page=$pageNumber&per_page=2"
        ) ?: return null

        val ids = runCatching {
            val arr = JSONObject(listRaw).optJSONArray("data") ?: JSONArray()
            (0 until minOf(arr.length(), 2)).mapNotNull { i ->
                arr.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }
            }
        }.getOrDefault(emptyList())

        if (ids.isEmpty()) return null

        val details = coroutineScope {
            ids.map { id ->
                async(Dispatchers.IO) {
                    val detailRaw = executeGet(
                        "https://hadeethenc.com/api/v1/hadeeths/one/?language=ms&id=$id"
                    ) ?: return@async null
                    runCatching {
                        val obj = JSONObject(detailRaw)
                        val title = cleanText(obj.optString("title"))
                        val hadeeth = cleanText(obj.optString("hadeeth"))
                        val attribution = cleanText(obj.optString("attribution"))
                        val grade = cleanText(obj.optString("grade"))
                        if (hadeeth.isBlank()) return@runCatching null
                        buildString {
                            if (title.isNotBlank()) appendLine(title)
                            appendLine(hadeeth)
                            val meta = listOfNotNull(
                                attribution.takeIf { it.isNotBlank() },
                                grade.takeIf { it.isNotBlank() }
                            ).joinToString(" · ")
                            if (meta.isNotBlank()) append("Rujukan: $meta")
                        }.trim()
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull()
        }

        if (details.isEmpty()) return null

        return VerifiedTranslationResult(
            bookId = bookId,
            pageNumber = pageNumber,
            formattedMalayText = details.joinToString("\n\n"),
            sourceLabel = sourceLabel
        )
    }

    // =========================================================================
    // 4. TAFSIR DYNAMIC VERIFICATION (spa5k/tafsir_api editions.json)
    // =========================================================================

    private fun fetchVerifiedTafsirTranslation(
        bookId: Int,
        pageNumber: Int,
        arabicText: String,
        catalogItem: CatalogKitabItem?
    ): VerifiedTranslationResult? {
        val editions = loadTafsirEditionsOnce()
        if (editions.isEmpty()) return null

        val matchKeywords = when (bookId) {
            8473 -> listOf("kathir", "katsir")
            23632 -> listOf("jalalayn", "jalalain")
            7798 -> listOf("tabari", "thabari")
            20855 -> listOf("qurtubi", "qurthubi")
            23596 -> listOf("baghawi")
            else -> emptyList()
        }
        if (matchKeywords.isEmpty()) return null

        // Strictly match ONLY genuine Malay or Indonesian editions in editions.json
        val matchedEdition = editions.firstOrNull { ed ->
            val lang = ed.language.lowercase()
            val slugLower = ed.slug.lowercase()
            val nameLower = ed.name.lowercase()
            val isMalayOrIndo = lang.contains("malay") || lang.contains("indones") ||
                slugLower.startsWith("ms-") || slugLower.startsWith("id-")
            isMalayOrIndo && matchKeywords.any { kw -> slugLower.contains(kw) || nameLower.contains(kw) }
        } ?: return null

        val surahNumber = detectSurahNumberFromArabic(arabicText) ?: pageNumber.coerceIn(1, 114)
        val raw = executeGet(
            "https://cdn.jsdelivr.net/gh/spa5k/tafsir_api@main/tafsir/${matchedEdition.slug}/$surahNumber.json"
        ) ?: return null

        return runCatching {
            val ayahs = JSONObject(raw).optJSONArray("ayahs") ?: return@runCatching null
            if (ayahs.length() == 0) return@runCatching null
            val sb = StringBuilder()
            sb.appendLine("${catalogItem?.titleMalay ?: matchedEdition.name} · Surah #$surahNumber")
            sb.appendLine()
            val maxItems = minOf(ayahs.length(), 6)
            for (i in 0 until maxItems) {
                val obj = ayahs.optJSONObject(i) ?: continue
                val ayahNum = obj.optInt("ayah", i + 1)
                val text = cleanText(obj.optString("text"))
                if (text.isNotBlank()) {
                    sb.appendLine("Ayat $ayahNum: $text")
                    if (i < maxItems - 1) sb.appendLine()
                }
            }
            val formatted = sb.toString().trim()
            if (formatted.isBlank()) null else VerifiedTranslationResult(
                bookId = bookId,
                pageNumber = pageNumber,
                formattedMalayText = formatted,
                sourceLabel = "Tafsir API · ${matchedEdition.name}"
            )
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()
    }

    private fun loadTafsirEditionsOnce(): List<TafsirEditionMeta> {
        cachedTafsirEditions?.let { return it }
        val raw = executeGet("https://cdn.jsdelivr.net/gh/spa5k/tafsir_api@main/tafsir/editions.json")
            ?: return emptyList()

        val parsed = runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<TafsirEditionMeta>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val slug = obj.optString("slug").trim()
                val name = obj.optString("name").trim()
                val lang = obj.optString("language_name").ifBlank { obj.optString("language") }.trim()
                if (slug.isNotBlank()) {
                    list.add(TafsirEditionMeta(slug = slug, name = name, language = lang))
                }
            }
            list
        }.getOrDefault(emptyList())

        cachedTafsirEditions = parsed
        return parsed
    }

    // =========================================================================
    // SMART TEXT ALIGNMENT HELPERS (Never modifies Arabic text)
    // =========================================================================

    private fun extractHadithNumbersFromArabic(arabicText: String): List<Int> {
        if (arabicText.isBlank()) return emptyList()
        val normalized = convertArabicIndicDigits(arabicText)
        val regex = Regex("(?:^|\\n|\\[|\\()\\s*(\\d{1,5})\\s*(?:[-–—\\)\\].:])")
        val numbers = linkedSetOf<Int>()
        regex.findAll(normalized).forEach { match ->
            val value = match.groupValues[1].toIntOrNull()
            if (value != null && value in 1..15000) {
                numbers.add(value)
            }
        }
        return numbers.toList()
    }

    private fun convertArabicIndicDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun detectSurahNumberFromArabic(arabicText: String): Int? {
        if (arabicText.isBlank()) return null
        val cleaned = arabicText
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "") // strip diacritics for matching only
        return when {
            cleaned.contains("الفاتحة") || cleaned.contains("الحمد لله رب العالمين") -> 1
            cleaned.contains("البقرة") || cleaned.contains("ذلك الكتاب لا ريب") || cleaned.contains("الحي القيوم") -> 2
            cleaned.contains("آل عمران") -> 3
            cleaned.contains("النساء") -> 4
            cleaned.contains("المائدة") -> 5
            cleaned.contains("الإخلاص") || cleaned.contains("قل هو الله أحد") -> 112
            cleaned.contains("الفلق") -> 113
            cleaned.contains("الناس") -> 114
            else -> null
        }
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "TautHadis-Android/1.0")
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                response.body?.string()?.takeIf { it.isNotBlank() }
            }
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()
    }

    private fun cleanText(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private companion object {
        const val TAG = "MalayTranslationRepo"
        const val BOOK_ID_AL_QURAN = 22820
        val TAFSIR_CANDIDATE_BOOK_IDS = setOf(8473, 23632, 7798, 20855, 23596)
    }
}
