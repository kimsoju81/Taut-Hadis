package com.example.ui.model

import java.util.UUID

enum class AiMode(val label: String, val code: String, val subtitle: String) {
    LAJU("Laju", "LAJU", "tauthadis.ai.studio -> Universal AI Chat API · Jawab pantas"),
    KAMI_JAWAB("Kami Jawab", "KAMI_JAWAB", "JSON IndexedDB -> Universal AI Chat API · Mazhab Syafi'i"),
    CARI_SEMUA("Cari Semua", "CARI_SEMUA", "Buka modul Carian Hadis & seluruh kitab"),
    OFFLINE("Offline", "OFFLINE", "JSON IndexedDB · Mod Offline");

    companion object {
        fun fromCode(code: String): AiMode =
            entries.firstOrNull { it.code == code } ?: LAJU
    }
}

enum class TopicMode(val label: String, val code: String, val hintArabicFocus: String) {
    UMUM("Umum", "UMUM", "Fikih, Tafsir & Hadis"),
    FIKIH("Fikih", "FIKIH", "Hukum Islam & Empat Mazhab"),
    TAFSIR("Tafsir", "TAFSIR", "Tafsir Al-Quran & Ulumul Quran");

    companion object {
        fun fromCode(code: String): TopicMode =
            entries.firstOrNull { it.code == code } ?: UMUM
    }
}

enum class ReaderLanguageMode(val label: String) {
    ARAB_ONLY("Arab Sahaja"),
    MALAY_ONLY("Melayu Sahaja"),
    BILINGUAL("Dwi-bahasa")
}

data class KitabTocItem(
    val id: String,
    val title: String,
    val pageNumber: Int,
    val level: Int = 1,
    val children: List<KitabTocItem> = emptyList()
)

data class KitabVolumeInfo(
    val volumeNumber: Int,
    val label: String,
    val startPage: Int,
    val endPage: Int
)

data class KitabBookStructure(
    val bookId: Int,
    val resolvedBookId: Int = bookId,
    val titleArabic: String,
    val titleMalay: String,
    val author: String,
    val totalPages: Int,
    val tocTree: List<KitabTocItem>,
    val volumes: List<KitabVolumeInfo>,
    val flatToc: List<KitabTocItem> = emptyList(),
    val isRemoteVerified: Boolean = false
)

enum class KitabModuleCategory(
    val id: String,
    val title: String,
    val declaredKitabCount: Int,
    val arabicTag: String
) {
    KITAB_HADIS("kitab_hadis", "Kitab Hadis", 19, "الحديث الشريف"),
    AL_QURAN("al_quran", "Al-Quran", 1, "القرآن الكريم"),
    PERAWI_RIJAL("perawi", "Perawi / Rijal", 9, "رجال الحديث"),
    TAFSIR_AL_QURAN("tafsir", "Tafsir Al-Quran", 5, "التفسير"),
    ASBAB_AL_NUZUL("asbab_nuzul", "Asbab Al-Nuzul", 7, "أسباب النزول"),
    TAUHID("tauhid", "Tauhid", 14, "العقيدة والتوحيد"),
    MAZHAB_FIQAH("mazhab_fiqah", "Mazhab Fiqah", 34, "الفقه والمذاهب"),
    DARJAT_HADIS("darjat_hadis", "Darjat Hadis", 9, "مصطلح الحديث"),
    SIRAH_NABAWIYYAH("sirah", "Sirah Nabawiyyah", 7, "السيرة النبوية"),
    HADIS_DAIF_MAUDU("hadis_daif", "Hadis Da'if & Maudu'", 5, "الضعيف والموضوع");

    companion object {
        val TOTAL_KITAB_COUNT: Int = entries.sumOf { it.declaredKitabCount } // 110

        fun fromId(id: String): KitabModuleCategory =
            entries.firstOrNull { it.id == id } ?: KITAB_HADIS
    }
}

data class CatalogKitabItem(
    val localId: Int,
    val turathBookIdHint: Int,
    val module: KitabModuleCategory,
    val titleMalay: String,
    val titleArabic: String,
    val author: String,
    val searchQueryArabic: String,
    val description: String,
    val starterArabicExcerpt: String,
    val starterMalaySummary: String,
    val keywords: String
)

data class TurathCitation(
    val bookId: Int,
    val bookTitle: String,
    val authorName: String,
    val pageNumber: Int,
    val volume: String = "",
    val arabicExcerpt: String,
    val turathUrl: String = "https://tauthadis.ai.studio/book/$bookId/$pageNumber",
    val isFromLocalCache: Boolean = false
)

data class TurathBookInfo(
    val bookId: Int,
    val titleArabic: String,
    val authorArabic: String,
    val info: String = "",
    val categoryName: String = "",
    val totalPages: Int = 1,
    val tocTree: List<KitabTocItem> = emptyList(),
    val volumes: List<KitabVolumeInfo> = emptyList()
)

data class TurathPageContent(
    val bookId: Int,
    val bookTitle: String,
    val authorName: String,
    val pageNumber: Int,
    val volume: String,
    val heading: String,
    val text: String,
    val malayTranslation: String? = null,
    val turathUrl: String = "https://tauthadis.ai.studio/book/$bookId/$pageNumber"
)

data class CuratedKitab(
    val titleIndonesian: String,
    val titleArabic: String,
    val authorIndonesian: String,
    val searchQueryArabic: String,
    val discipline: TopicMode,
    val description: String
)

enum class MessageRole {
    USER,
    ASSISTANT
}

data class ChatMessageUi(
    val id: Long,
    val sessionId: Long,
    val role: MessageRole,
    val content: String,
    val arabicQueries: List<String> = emptyList(),
    val citations: List<TurathCitation> = emptyList(),
    val aiMode: AiMode = AiMode.LAJU,
    val isOfflineFallback: Boolean = false,
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class ChatSessionUi(
    val id: Long,
    val sessionUuid: String = UUID.randomUUID().toString(),
    val title: String,
    val topicMode: TopicMode,
    val aiMode: AiMode = AiMode.LAJU,
    val deletedAt: Long? = null,
    val updatedAt: Long
)

data class OfflineDownloadProgress(
    val isDownloading: Boolean = false,
    val completedKitab: Int = 0,
    val totalKitab: Int = KitabModuleCategory.TOTAL_KITAB_COUNT,
    val translatedKitabFound: Int = 0,
    val currentTitle: String = "",
    val errorMessage: String? = null
)

enum class InferenceStage(val label: String) {
    IDLE(""),
    SEARCHING_LOCAL_CACHE("Merujuk simpanan tempatan (Room)…"),
    EXTRACTING_TERMS("Menganalisis istilah Arab & dalil…"),
    SEARCHING_TURATH("Menelusuri kitab muktabar di tauthadis.ai.studio…"),
    STREAMING_ANSWER("Menyusun jawapan ilmiah TautHadisAi…"),
    GENERATING_OFFLINE("Menjana jawapan luar talian (14 Komponen)…")
}
