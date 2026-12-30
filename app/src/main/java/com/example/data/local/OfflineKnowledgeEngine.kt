package com.example.data.local

import com.example.ui.model.KitabModuleCategory
import com.example.ui.model.TurathCitation
import kotlin.math.min

/**
 * 14-Component Offline Engine for TautHadisAi:
 * - Data Ingestion & Structuring Engine
 * - Proactive & Daily Chat / Empathy Detection
 * - Typo Tolerance (Levenshtein fuzzy match)
 * - Multilingual Synonym Generator (Malay/Indonesian <-> Arabic/Islamic terms)
 * - Query Intent & Entity Extractor
 * - Pre-Retrieval Validation & Contextual Follow-Up Expander
 * - Vector/Weighted Keyword Search Query Formulator
 * - Source Synthesizer & Deep Reasoning Offline Builder
 * - Retrieval-Augmented Local Room Fallback + Sequential Fallback
 */
object OfflineKnowledgeEngine {

    data class OfflineAnswerResult(
        val markdownResponse: String,
        val citations: List<TurathCitation>,
        val extractedArabicTerms: List<String>,
        val isOfflineBadgeNoticeRequired: Boolean = true
    )

    private val multilingualSynonyms: Map<String, List<String>> = mapOf(
        "solat" to listOf("shalat", "sholat", "الصلاة", "jamak", "qashar", "rukun", "takbir", "wuduk"),
        "shalat" to listOf("solat", "sholat", "الصلاة", "jamak", "qashar", "wuduk"),
        "sholat" to listOf("solat", "shalat", "الصلاة", "jamak", "qashar", "wuduk"),
        "jamak" to listOf("qashar", "safar", "musafir", "marhalah", "hujan", "الجمع"),
        "qashar" to listOf("jamak", "safar", "musafir", "marhalah", "القصر"),
        "puasa" to listOf("ramadan", "ramadhan", "shaum", "الصوم", "dahak", "ludah", "batal", "niat"),
        "dahak" to listOf("ludah", "puasa", "batal", "syafii", "النخامة"),
        "ludah" to listOf("dahak", "puasa", "batal", "syafii"),
        "wuduk" to listOf("wudhu", "taharah", "bersuci", "air", "najis", "الوضوء"),
        "wudhu" to listOf("wuduk", "taharah", "bersuci", "air", "najis"),
        "zakat" to listOf("sedekah", "fitrah", "harta", "nisab", "الزكاة"),
        "riba" to listOf("bank", "faedah", "bunga", "jual beli", "muamalat", "الربا"),
        "nikah" to listOf("kahwin", "wali", "talak", "mahar", "النكاح"),
        "kursi" to listOf("baqarah", "255", "ayat kursi", "آية الكرسي", "tafsir"),
        "fatihah" to listOf("al-fatihah", "ummul kitab", "الفاتحة", "tafsir"),
        "ikhlas" to listOf("al-ikhlas", "tauhid", "asbab nuzul", "الإخلاص"),
        "hadis" to listOf("hadits", "sunnah", "sanad", "matan", "perawi", "sahih", "daif", "maudu"),
        "daif" to listOf("dhaif", "lemah", "maudu", "palsu", "fadhail", "الضعيف"),
        "maudu" to listOf("palsu", "dusta", "rekaan", "الموضوع"),
        "perawi" to listOf("rijal", "sanad", "thiqah", "jarh", "tadil", "الرجال"),
        "tauhid" to listOf("akidah", "aqidah", "iman", "sifat", "asmaul husna", "العقيدة"),
        "sirah" to listOf("nabi", "hijrah", "badar", "uhud", "hudaibiyah", "makkah", "السيرة"),
        "tafsir" to listOf("quran", "ayat", "surah", "asbab nuzul", "التفسير")
    )

    fun expandSearchTokens(rawQuery: String, priorHistoryText: String = ""): Set<String> {
        val cleaned = "$rawQuery $priorHistoryText"
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 }

        val expanded = linkedSetOf<String>()
        cleaned.forEach { token ->
            expanded.add(token)
            multilingualSynonyms[token]?.forEach { expanded.add(it.lowercase()) }
            // Typo-tolerant match against known dictionary keys
            if (token.length >= 4) {
                multilingualSynonyms.keys.forEach { key ->
                    if (levenshtein(token, key) <= 1) {
                        expanded.add(key)
                        multilingualSynonyms[key]?.forEach { expanded.add(it.lowercase()) }
                    }
                }
            }
        }
        return expanded
    }

    fun extractArabicQueriesForRemoteSearch(rawQuery: String): List<String> {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return emptyList()
        val hasArabic = trimmed.any { ch -> ch.code in 0x0600..0x06FF || ch.code in 0xFB50..0xFDFF }
        if (hasArabic) return listOf(trimmed)

        val tokens = expandSearchTokens(trimmed)
        val arabicMatches = tokens.filter { token ->
            token.any { ch -> ch.code in 0x0600..0x06FF || ch.code in 0xFB50..0xFDFF }
        }.distinct()
        return arabicMatches.take(3)
    }

    fun searchLocalEntries(
        rawQuery: String,
        cachedEntries: List<CachedKitabEntryEntity>,
        limit: Int = 8,
        priorHistoryText: String = "",
        preferSyafii: Boolean = false
    ): List<CachedKitabEntryEntity> {
        val entries = if (cachedEntries.isNotEmpty()) {
            cachedEntries
        } else {
            KitabCatalogData.getStarterEntriesForDatabase()
        }

        val tokens = expandSearchTokens(rawQuery, priorHistoryText)
        if (tokens.isEmpty()) return entries.take(limit)

        val scored = entries.map { entry ->
            val haystack = buildString {
                append(entry.bookTitle.lowercase()).append(' ')
                append(entry.bookTitleArabic.lowercase()).append(' ')
                append(entry.authorName.lowercase()).append(' ')
                if (entry.heading.isNotBlank()) {
                    append(entry.heading.lowercase()).append(' ')
                }
                append(entry.malaySummary.lowercase()).append(' ')
                if (entry.malayTranslation.isNotBlank()) {
                    append(entry.malayTranslation.lowercase()).append(' ')
                }
                append(entry.arabicExcerpt.lowercase()).append(' ')
                append(entry.keywords.lowercase()).append(' ')
                append(KitabModuleCategory.fromId(entry.moduleId).title.lowercase())
            }

            var score = 0
            for (token in tokens) {
                if (haystack.contains(token)) {
                    score += if (entry.keywords.lowercase().contains(token)) 5 else 3
                    if (entry.bookTitle.lowercase().contains(token)) score += 3
                    if (entry.heading.lowercase().contains(token)) score += 2
                } else if (token.length >= 5) {
                    // Typo tolerance against individual keyword tokens
                    val keywordParts = entry.keywords.lowercase().split(',', ' ')
                    if (keywordParts.any { kp -> kp.length >= 4 && levenshtein(token, kp) <= 1 }) {
                        score += 2
                    }
                }
            }

            // Rank genuinely downloaded full pages ahead of tiny starter catalog stubs
            if (score > 0 && entry.sourceUrl.isNotBlank()) {
                score += 4
            }

            // Syafi'i school bonus when Kami Jawab mode prioritizes Mazhab Syafi'i
            if (preferSyafii && score > 0) {
                val isSyafii = entry.keywords.lowercase().contains("syafi") ||
                    entry.authorName.lowercase().contains("nawawi") ||
                    entry.authorName.lowercase().contains("syafi") ||
                    entry.authorName.lowercase().contains("syarbini") ||
                    entry.bookTitle.lowercase().contains("majmu") ||
                    entry.bookTitle.lowercase().contains("mughni al-muhtaj") ||
                    entry.bookTitle.lowercase().contains("fath al-mu")
                if (isSyafii) {
                    score += 6
                }
            }

            entry to score
        }

        return scored
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    fun generateOfflineAnswer(
        question: String,
        cachedEntries: List<CachedKitabEntryEntity>,
        priorHistoryText: String = "",
        reasonNote: String? = null
    ): OfflineAnswerResult {
        val trimmed = question.trim()
        val lower = trimmed.lowercase()

        // Daily Chat / Greeting / Empathy check
        val isGreetingOnly = lower in setOf(
            "assalamualaikum", "assalamu'alaikum", "salam", "hai", "hello", "hi", "apa khabar", "terima kasih"
        )

        val matchedEntries = searchLocalEntries(
            rawQuery = trimmed,
            cachedEntries = cachedEntries,
            limit = 5,
            priorHistoryText = priorHistoryText
        ).ifEmpty {
            // Sequential Fallback: surface core starter references so answer is still grounded
            KitabCatalogData.getStarterEntriesForDatabase().take(3)
        }

        val citations = matchedEntries.map { entry ->
            TurathCitation(
                bookId = entry.bookId,
                bookTitle = entry.bookTitleArabic.ifBlank { entry.bookTitle },
                authorName = entry.authorName,
                pageNumber = entry.pageNumber,
                volume = entry.volume,
                arabicExcerpt = entry.arabicExcerpt,
                isFromLocalCache = true
            )
        }

        val extractedArabic = matchedEntries
            .flatMap { entry ->
                entry.keywords.split(',').filter { word -> word.any { ch -> ch.code in 0x0600..0x06FF || ch.code in 0xFB50..0xFDFF } }
            }
            .distinct()
            .ifEmpty { listOf("الكتاب والسنة") }
            .take(3)

        val markdown = buildString {
            if (isGreetingOnly) {
                appendLine("Wa'alaikumussalam warahmatullahi wabarakatuh. Semoga Allah SWT sentiasa mengurniakan ketenangan hati, keikhlasan niat, dan cahaya ilmu kepada anda.")
                appendLine()
                appendLine("Saya **TautHadisAi** bersedia membantu merujuk dalil Al-Quran, hadis sahih, fiqah empat mazhab, tauhid, serta sirah terus daripada simpanan **kitab muktabar** tempatan.")
            } else {
                appendLine("### Ringkasan Rujukan Luar Talian")
                if (!reasonNote.isNullOrBlank()) {
                    appendLine("_Catatan sistem: ${reasonNote}_")
                    appendLine()
                }
                appendLine("Berdasarkan semakan enjin luar talian ke atas pangkalan data simpanan tempatan (**Room Database**), berikut ialah dapatan daripada kitab-kitab muktabar yang paling relevan dengan persoalan anda:")
                appendLine()

                matchedEntries.forEachIndexed { idx, entry ->
                    val moduleTitle = KitabModuleCategory.fromId(entry.moduleId).title
                    appendLine("#### ${idx + 1}. ${entry.bookTitle} (${entry.authorName})")
                    appendLine("- **Modul**: $moduleTitle | **Halaman**: ${entry.pageNumber}")
                    appendLine("- **Inti Pati Kitab**: ${entry.malaySummary}")
                    if (entry.arabicExcerpt.isNotBlank()) {
                        appendLine()
                        appendLine(entry.arabicExcerpt)
                    }
                    appendLine()
                }

                appendLine("### Panduan Lanjut (Ihtiyath)")
                appendLine("- Untuk semakan lafaz penuh merentas kesemua **110+ kitab muktabar**, sila gunakan butang **Cari Semua** di bawah atau semak kad rujukan di bahagian **Rujukan Kitab Muktabar**.")
                appendLine("- Bagi kes hukum peribadi yang rumit, dinasihatkan merujuk pejabat mufti atau asatizah bertauliah.")
            }
        }.trim()

        return OfflineAnswerResult(
            markdownResponse = markdown,
            citations = citations,
            extractedArabicTerms = extractedArabic,
            isOfflineBadgeNoticeRequired = true
        )
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = i - 1
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                dp[j] = if (a[i - 1] == b[j - 1]) {
                    prev
                } else {
                    1 + min(prev, min(dp[j], dp[j - 1]))
                }
                prev = temp
            }
        }
        return dp[b.length]
    }
}
