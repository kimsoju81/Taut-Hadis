package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "chat_sessions",
    indices = [Index(value = ["sessionUuid"], unique = true), Index(value = ["deletedAt"])]
)
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionUuid: String = UUID.randomUUID().toString(),
    val title: String,
    val topicModeCode: String = "UMUM",
    val aiModeCode: String = "LAJU",
    val deletedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val role: String,
    val content: String,
    val arabicQueriesJson: String = "[]",
    val citationsJson: String = "[]",
    val aiModeCode: String = "LAJU",
    val isOfflineFallback: Boolean = false,
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "bookmarked_citations",
    indices = [Index(value = ["bookId", "pageNumber"], unique = true)]
)
data class BookmarkedCitationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val bookId: Int,
    val bookTitle: String,
    val authorName: String,
    val pageNumber: Int,
    val volume: String,
    val arabicExcerpt: String,
    val turathUrl: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cached_kitab_entries",
    indices = [
        Index(value = ["bookId", "pageNumber"], unique = true),
        Index(value = ["moduleId"])
    ]
)
data class CachedKitabEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val bookId: Int,
    val moduleId: String,
    val bookTitle: String,
    val bookTitleArabic: String,
    val authorName: String,
    val pageNumber: Int,
    val volume: String = "",
    val heading: String = "",
    val arabicExcerpt: String,
    val malaySummary: String,
    val malayTranslation: String = "",
    val translationSource: String = "",
    val keywords: String,
    val sourceUrl: String = "",
    val cachedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cached_page_translations",
    indices = [Index(value = ["bookId", "pageNumber"], unique = true)]
)
data class CachedPageTranslationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val bookId: Int,
    val pageNumber: Int,
    val malayTranslation: String,
    val sourceLabel: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cached_book_structures"
)
data class CachedBookStructureEntity(
    @PrimaryKey val bookId: Int,
    val resolvedTurathBookId: Int = 0,
    val titleMalay: String,
    val titleArabic: String,
    val authorName: String,
    val totalPages: Int,
    val volumesJson: String = "[]",
    val tocJson: String = "[]",
    val isRemoteVerified: Boolean = false,
    val sourceUrl: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "synced_json_sources",
    indices = [Index(value = ["url"], unique = true)]
)
data class SyncedJsonSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val url: String,
    val fileName: String,
    val sourceType: String,
    val status: String,
    val recordCount: Int = 0,
    val lastError: String = "",
    val syncedAt: Long = System.currentTimeMillis()
)

