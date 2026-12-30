package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TurathDao {
    @Query("SELECT * FROM chat_sessions WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    fun observeActiveSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrashedSessions(): Flow<List<ChatSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSessionEntity): Long

    @Query("UPDATE chat_sessions SET title = :title, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun renameSession(sessionId: Long, title: String, updatedAt: Long)

    @Query("UPDATE chat_sessions SET aiModeCode = :aiModeCode, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun updateSessionAiMode(sessionId: Long, aiModeCode: String, updatedAt: Long)

    @Query("UPDATE chat_sessions SET updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun touchSession(sessionId: Long, updatedAt: Long)

    @Query("UPDATE chat_sessions SET deletedAt = :deletedAt WHERE id IN (:sessionIds)")
    suspend fun softDeleteSessions(sessionIds: List<Long>, deletedAt: Long)

    @Query("UPDATE chat_sessions SET deletedAt = NULL WHERE id IN (:sessionIds)")
    suspend fun restoreSessions(sessionIds: List<Long>)

    @Query("DELETE FROM chat_sessions WHERE deletedAt IS NULL AND updatedAt < :cutoffMillis")
    suspend fun purgeExpiredActiveSessions(cutoffMillis: Long)

    @Query("DELETE FROM chat_sessions WHERE deletedAt IS NOT NULL AND deletedAt < :cutoffMillis")
    suspend fun purgeExpiredTrashedSessions(cutoffMillis: Long)

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC, id ASC")
    fun observeMessagesForSession(sessionId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC, id ASC")
    suspend fun getMessagesOnce(sessionId: Long): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET content = :content WHERE id = :messageId")
    suspend fun updateMessageContent(messageId: Long, content: String)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId AND id > :afterMessageId")
    suspend fun deleteMessagesAfterId(sessionId: Long, afterMessageId: Long)

    @Query("SELECT * FROM bookmarked_citations ORDER BY createdAt DESC")
    fun observeBookmarks(): Flow<List<BookmarkedCitationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkedCitationEntity): Long

    @Query("DELETE FROM bookmarked_citations WHERE bookId = :bookId AND pageNumber = :pageNumber")
    suspend fun deleteBookmarkByKey(bookId: Int, pageNumber: Int)

    @Query("DELETE FROM bookmarked_citations WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)

    @Query("SELECT * FROM cached_kitab_entries ORDER BY moduleId ASC, bookId ASC, pageNumber ASC")
    fun observeCachedEntries(): Flow<List<CachedKitabEntryEntity>>

    @Query("SELECT * FROM cached_kitab_entries")
    suspend fun getAllCachedEntriesOnce(): List<CachedKitabEntryEntity>

    @Query("SELECT COUNT(DISTINCT bookId) FROM cached_kitab_entries")
    fun observeCachedBookCount(): Flow<Int>

    @Query("SELECT COUNT(DISTINCT bookId) FROM cached_kitab_entries")
    suspend fun getCachedBookCountOnce(): Int

    @Query("SELECT COUNT(*) FROM cached_kitab_entries")
    fun observeCachedEntryCount(): Flow<Int>

    @Query("SELECT COUNT(DISTINCT bookId) FROM cached_kitab_entries WHERE sourceUrl != ''")
    fun observeDownloadedBookCount(): Flow<Int>

    @Query("SELECT COUNT(DISTINCT bookId) FROM cached_kitab_entries WHERE sourceUrl != ''")
    suspend fun getDownloadedBookCountOnce(): Int

    @Query("SELECT COUNT(*) FROM cached_kitab_entries WHERE sourceUrl != ''")
    fun observeDownloadedPageCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCachedEntries(entries: List<CachedKitabEntryEntity>)

    @Query("SELECT * FROM cached_kitab_entries WHERE bookId = :bookId ORDER BY pageNumber ASC")
    suspend fun getCachedEntriesForBook(bookId: Int): List<CachedKitabEntryEntity>

    @Query("SELECT * FROM cached_kitab_entries WHERE bookId = :bookId AND pageNumber = :pageNumber LIMIT 1")
    suspend fun getCachedEntryForBookPage(bookId: Int, pageNumber: Int): CachedKitabEntryEntity?

    @Query("SELECT * FROM cached_page_translations WHERE bookId = :bookId")
    fun observePageTranslationsForBook(bookId: Int): Flow<List<CachedPageTranslationEntity>>

    @Query("SELECT * FROM cached_page_translations WHERE bookId = :bookId AND pageNumber = :pageNumber LIMIT 1")
    suspend fun getPageTranslation(bookId: Int, pageNumber: Int): CachedPageTranslationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPageTranslation(translation: CachedPageTranslationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPageTranslations(translations: List<CachedPageTranslationEntity>)

    @Query("SELECT COUNT(DISTINCT bookId) FROM cached_page_translations WHERE malayTranslation != ''")
    fun observeTranslatedBookCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM cached_page_translations WHERE malayTranslation != ''")
    fun observeTranslatedPageCount(): Flow<Int>

    @Query("SELECT COUNT(DISTINCT bookId) FROM cached_page_translations WHERE malayTranslation != ''")
    suspend fun getTranslatedBookCountOnce(): Int

    @Query("SELECT * FROM cached_book_structures WHERE bookId = :bookId LIMIT 1")
    suspend fun getBookStructure(bookId: Int): CachedBookStructureEntity?

    @Query("SELECT * FROM cached_book_structures")
    suspend fun getAllBookStructuresOnce(): List<CachedBookStructureEntity>

    @Query("SELECT COUNT(*) FROM cached_book_structures")
    fun observeStructuredBookCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM cached_book_structures WHERE isRemoteVerified = 1")
    fun observeVerifiedStructuredBookCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM cached_book_structures WHERE isRemoteVerified = 1")
    suspend fun getVerifiedStructuredBookCountOnce(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookStructure(structure: CachedBookStructureEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookStructures(structures: List<CachedBookStructureEntity>)

    @Query("SELECT * FROM synced_json_sources ORDER BY syncedAt DESC, id DESC")
    fun observeSyncedJsonSources(): Flow<List<SyncedJsonSourceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncedJsonSource(source: SyncedJsonSourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncedJsonSources(sources: List<SyncedJsonSourceEntity>)

    @Query("DELETE FROM synced_json_sources WHERE url = :url")
    suspend fun deleteSyncedJsonSourceByUrl(url: String)
}
