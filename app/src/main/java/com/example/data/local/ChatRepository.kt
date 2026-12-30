package com.example.data.local

import com.example.ui.model.AiMode
import com.example.ui.model.ChatMessageUi
import com.example.ui.model.ChatSessionUi
import com.example.ui.model.MessageRole
import com.example.ui.model.TopicMode
import com.example.ui.model.TurathCitation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class ChatRepository(
    private val dao: TurathDao
) {
    fun observeActiveSessions(): Flow<List<ChatSessionUi>> =
        dao.observeActiveSessions().map { list -> list.map { it.toUi() } }

    fun observeTrashedSessions(): Flow<List<ChatSessionUi>> =
        dao.observeTrashedSessions().map { list -> list.map { it.toUi() } }

    fun observeMessages(sessionId: Long): Flow<List<ChatMessageUi>> =
        dao.observeMessagesForSession(sessionId).map { list ->
            list.map { it.toUi() }
        }

    suspend fun getMessagesOnce(sessionId: Long): List<ChatMessageUi> =
        dao.getMessagesOnce(sessionId).map { it.toUi() }

    suspend fun enforceRetentionPolicies() {
        val now = System.currentTimeMillis()
        val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
        val ninetyDaysMs = 90L * 24L * 60L * 60L * 1000L
        dao.purgeExpiredActiveSessions(now - thirtyDaysMs)
        dao.purgeExpiredTrashedSessions(now - ninetyDaysMs)
    }

    suspend fun createSession(title: String, topicMode: TopicMode, aiMode: AiMode): Long {
        val now = System.currentTimeMillis()
        return dao.insertSession(
            ChatSessionEntity(
                sessionUuid = UUID.randomUUID().toString(),
                title = title.take(80),
                topicModeCode = topicMode.code,
                aiModeCode = aiMode.code,
                deletedAt = null,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun renameSession(sessionId: Long, newTitle: String) {
        val clean = newTitle.trim().take(80)
        if (clean.isNotEmpty()) {
            dao.renameSession(sessionId, clean, System.currentTimeMillis())
        }
    }

    suspend fun updateSessionAiMode(sessionId: Long, aiMode: AiMode) {
        dao.updateSessionAiMode(sessionId, aiMode.code, System.currentTimeMillis())
    }

    suspend fun softDeleteSessions(sessionIds: List<Long>) {
        if (sessionIds.isEmpty()) return
        dao.softDeleteSessions(sessionIds, System.currentTimeMillis())
    }

    suspend fun restoreSessions(sessionIds: List<Long>) {
        if (sessionIds.isEmpty()) return
        dao.restoreSessions(sessionIds)
    }

    suspend fun saveMessage(
        sessionId: Long,
        role: MessageRole,
        content: String,
        arabicQueries: List<String> = emptyList(),
        citations: List<TurathCitation> = emptyList(),
        aiMode: AiMode = AiMode.LAJU,
        isOfflineFallback: Boolean = false,
        isError: Boolean = false
    ): Long {
        val now = System.currentTimeMillis()
        val id = dao.insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = role.name,
                content = content,
                arabicQueriesJson = encodeStringList(arabicQueries),
                citationsJson = encodeCitations(citations),
                aiModeCode = aiMode.code,
                isOfflineFallback = isOfflineFallback,
                isError = isError,
                createdAt = now
            )
        )
        dao.touchSession(sessionId, now)
        return id
    }

    suspend fun updateEditedUserMessageAndTrimFollowing(
        sessionId: Long,
        messageId: Long,
        newContent: String
    ) {
        dao.updateMessageContent(messageId, newContent)
        dao.deleteMessagesAfterId(sessionId, messageId)
        dao.touchSession(sessionId, System.currentTimeMillis())
    }

    fun observeBookmarks(): Flow<List<BookmarkedCitationEntity>> = dao.observeBookmarks()

    suspend fun toggleBookmark(citation: TurathCitation, currentlyBookmarked: Boolean) {
        if (currentlyBookmarked) {
            dao.deleteBookmarkByKey(citation.bookId, citation.pageNumber)
        } else {
            dao.insertBookmark(
                BookmarkedCitationEntity(
                    bookId = citation.bookId,
                    bookTitle = citation.bookTitle,
                    authorName = citation.authorName,
                    pageNumber = citation.pageNumber,
                    volume = citation.volume,
                    arabicExcerpt = citation.arabicExcerpt,
                    turathUrl = citation.turathUrl
                )
            )
        }
    }

    suspend fun removeBookmarkById(id: Long) {
        dao.deleteBookmarkById(id)
    }

    fun observeCachedBookCount(): Flow<Int> = dao.observeCachedBookCount()

    fun observeCachedEntryCount(): Flow<Int> = dao.observeCachedEntryCount()

    fun observeDownloadedBookCount(): Flow<Int> = dao.observeDownloadedBookCount()

    suspend fun getDownloadedBookCountOnce(): Int = dao.getDownloadedBookCountOnce()

    fun observeDownloadedPageCount(): Flow<Int> = dao.observeDownloadedPageCount()

    fun observeCachedEntries(): Flow<List<CachedKitabEntryEntity>> = dao.observeCachedEntries()

    suspend fun getCachedBookCountOnce(): Int = dao.getCachedBookCountOnce()

    suspend fun getAllCachedEntriesOnce(): List<CachedKitabEntryEntity> =
        dao.getAllCachedEntriesOnce()

    suspend fun insertCachedEntries(entries: List<CachedKitabEntryEntity>) {
        if (entries.isNotEmpty()) {
            dao.insertCachedEntries(entries)
        }
    }

    suspend fun getCachedEntriesForBook(bookId: Int): List<CachedKitabEntryEntity> =
        dao.getCachedEntriesForBook(bookId)

    suspend fun getCachedEntryForBookPage(bookId: Int, pageNumber: Int): CachedKitabEntryEntity? =
        dao.getCachedEntryForBookPage(bookId, pageNumber)

    fun observePageTranslationsForBook(bookId: Int): Flow<Map<Int, String>> =
        dao.observePageTranslationsForBook(bookId).map { list ->
            list.associate { it.pageNumber to it.malayTranslation }
        }

    fun observePageTranslationSourcesForBook(bookId: Int): Flow<Map<Int, String>> =
        dao.observePageTranslationsForBook(bookId).map { list ->
            list.associate { it.pageNumber to it.sourceLabel }
        }

    suspend fun getPageTranslation(bookId: Int, pageNumber: Int): String? =
        dao.getPageTranslation(bookId, pageNumber)?.malayTranslation

    suspend fun savePageTranslation(
        bookId: Int,
        pageNumber: Int,
        malayTranslation: String,
        sourceLabel: String = ""
    ) {
        if (malayTranslation.isBlank()) return
        dao.insertPageTranslation(
            CachedPageTranslationEntity(
                bookId = bookId,
                pageNumber = pageNumber,
                malayTranslation = malayTranslation.trim(),
                sourceLabel = sourceLabel.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun savePageTranslations(entries: List<CachedPageTranslationEntity>) {
        val valid = entries.filter { it.malayTranslation.isNotBlank() }
        if (valid.isNotEmpty()) {
            dao.insertPageTranslations(valid)
        }
    }

    fun observeTranslatedBookCount(): Flow<Int> = dao.observeTranslatedBookCount()

    fun observeTranslatedPageCount(): Flow<Int> = dao.observeTranslatedPageCount()

    suspend fun getTranslatedBookCountOnce(): Int = dao.getTranslatedBookCountOnce()

    fun observeStructuredBookCount(): Flow<Int> = dao.observeStructuredBookCount()

    fun observeVerifiedStructuredBookCount(): Flow<Int> = dao.observeVerifiedStructuredBookCount()

    suspend fun getVerifiedStructuredBookCountOnce(): Int = dao.getVerifiedStructuredBookCountOnce()

    suspend fun saveBookStructure(structure: com.example.ui.model.KitabBookStructure, sourceUrl: String = "") {
        dao.insertBookStructure(
            CachedBookStructureEntity(
                bookId = structure.bookId,
                resolvedTurathBookId = structure.resolvedBookId,
                titleMalay = structure.titleMalay,
                titleArabic = structure.titleArabic,
                authorName = structure.author,
                totalPages = structure.totalPages.coerceAtLeast(1),
                volumesJson = encodeVolumes(structure.volumes),
                tocJson = encodeTocTree(structure.tocTree),
                isRemoteVerified = structure.isRemoteVerified,
                sourceUrl = sourceUrl,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveBookStructures(structures: List<CachedBookStructureEntity>) {
        if (structures.isNotEmpty()) {
            dao.insertBookStructures(structures)
        }
    }

    suspend fun getBookStructure(bookId: Int): com.example.ui.model.KitabBookStructure? {
        val entity = dao.getBookStructure(bookId) ?: return null
        val volumes = decodeVolumes(entity.volumesJson)
        val tocTree = decodeTocTree(entity.tocJson)
        val flatToc = flattenTocTree(tocTree)
        val hasFallbackStub = tocTree.any { it.id.startsWith("fb_") }
        return com.example.ui.model.KitabBookStructure(
            bookId = entity.bookId,
            resolvedBookId = entity.resolvedTurathBookId.takeIf { it > 0 } ?: entity.bookId,
            titleArabic = entity.titleArabic,
            titleMalay = entity.titleMalay,
            author = entity.authorName,
            totalPages = entity.totalPages.coerceAtLeast(1),
            tocTree = tocTree,
            volumes = volumes,
            flatToc = flatToc,
            isRemoteVerified = entity.isRemoteVerified && !hasFallbackStub
        )
    }

    fun observeSyncedJsonSources(): Flow<List<SyncedJsonSourceEntity>> =
        dao.observeSyncedJsonSources()

    suspend fun upsertSyncedJsonSource(source: SyncedJsonSourceEntity) {
        dao.upsertSyncedJsonSource(source)
    }

    suspend fun upsertSyncedJsonSources(sources: List<SyncedJsonSourceEntity>) {
        if (sources.isNotEmpty()) {
            dao.upsertSyncedJsonSources(sources)
        }
    }

    suspend fun deleteSyncedJsonSourceByUrl(url: String) {
        dao.deleteSyncedJsonSourceByUrl(url)
    }

    /**
     * Exports the offline Room database into an IndexedDB-compatible JSON payload
     * so it can be shared/backed up or synced back with tauthadis.ai.studio.
     */
    suspend fun exportOfflineDatabaseAsJson(): String {
        val entries = dao.getAllCachedEntriesOnce()
        val structures = dao.getAllBookStructuresOnce()

        val root = JSONObject().apply {
            put("source", "tauthadis.ai.studio-compatible")
            put("exportedAt", System.currentTimeMillis())
            put("schemaVersion", 6)

            val booksArr = JSONArray()
            structures.forEach { st ->
                booksArr.put(
                    JSONObject().apply {
                        put("bookId", st.bookId)
                        put("resolvedTurathBookId", st.resolvedTurathBookId.takeIf { it > 0 } ?: st.bookId)
                        put("titleMalay", st.titleMalay)
                        put("titleArabic", st.titleArabic)
                        put("authorName", st.authorName)
                        put("totalPages", st.totalPages)
                        put("isRemoteVerified", st.isRemoteVerified)
                        put("volumes", runCatching { JSONArray(st.volumesJson) }.getOrDefault(JSONArray()))
                        put("toc", runCatching { JSONArray(st.tocJson) }.getOrDefault(JSONArray()))
                        put("sourceUrl", st.sourceUrl)
                    }
                )
            }
            put("book_structures", booksArr)

            val entriesArr = JSONArray()
            entries.forEach { e ->
                entriesArr.put(
                    JSONObject().apply {
                        put("bookId", e.bookId)
                        put("moduleId", e.moduleId)
                        put("bookTitle", e.bookTitle)
                        put("bookTitleArabic", e.bookTitleArabic)
                        put("authorName", e.authorName)
                        put("pageNumber", e.pageNumber)
                        put("volume", e.volume)
                        put("heading", e.heading)
                        put("arabicText", e.arabicExcerpt)
                        put("malaySummary", e.malaySummary)
                        put("malayTranslation", e.malayTranslation)
                        put("translationSource", e.translationSource)
                        put("keywords", e.keywords)
                        put("sourceUrl", e.sourceUrl)
                    }
                )
            }
            put("cached_kitab_entries", entriesArr)
        }
        return root.toString(2)
    }

    private fun encodeVolumes(volumes: List<com.example.ui.model.KitabVolumeInfo>): String {
        val arr = JSONArray()
        volumes.forEach { v ->
            arr.put(
                JSONObject().apply {
                    put("volumeNumber", v.volumeNumber)
                    put("label", v.label)
                    put("startPage", v.startPage)
                    put("endPage", v.endPage)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeVolumes(json: String): List<com.example.ui.model.KitabVolumeInfo> =
        runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val volNum = obj.optInt("volumeNumber", i + 1)
                val start = obj.optInt("startPage", 1).coerceAtLeast(1)
                val end = obj.optInt("endPage", start).coerceAtLeast(start)
                com.example.ui.model.KitabVolumeInfo(
                    volumeNumber = volNum,
                    label = obj.optString("label").ifBlank { "Jilid $volNum" },
                    startPage = start,
                    endPage = end
                )
            }
        }.getOrDefault(emptyList())

    private fun encodeTocTree(items: List<com.example.ui.model.KitabTocItem>): String {
        fun nodeToJson(item: com.example.ui.model.KitabTocItem): JSONObject =
            JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("pageNumber", item.pageNumber)
                put("level", item.level)
                val childrenArr = JSONArray()
                item.children.forEach { childrenArr.put(nodeToJson(it)) }
                put("children", childrenArr)
            }
        val arr = JSONArray()
        items.forEach { arr.put(nodeToJson(it)) }
        return arr.toString()
    }

    private fun decodeTocTree(json: String): List<com.example.ui.model.KitabTocItem> {
        fun parseArray(arr: JSONArray?): List<com.example.ui.model.KitabTocItem> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val title = obj.optString("title").trim()
                if (title.isBlank()) return@mapNotNull null
                val page = obj.optInt("pageNumber", obj.optInt("page", 1)).coerceAtLeast(1)
                val level = obj.optInt("level", 1).coerceIn(1, 6)
                val id = obj.optString("id").ifBlank { "toc_${i}_$page" }
                com.example.ui.model.KitabTocItem(
                    id = id,
                    title = title,
                    pageNumber = page,
                    level = level,
                    children = parseArray(obj.optJSONArray("children"))
                )
            }
        }
        return runCatching { parseArray(JSONArray(json)) }.getOrDefault(emptyList())
    }

    private fun flattenTocTree(items: List<com.example.ui.model.KitabTocItem>): List<com.example.ui.model.KitabTocItem> {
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

    private fun ChatSessionEntity.toUi(): ChatSessionUi =
        ChatSessionUi(
            id = id,
            sessionUuid = sessionUuid,
            title = title,
            topicMode = TopicMode.fromCode(topicModeCode),
            aiMode = AiMode.fromCode(aiModeCode),
            deletedAt = deletedAt,
            updatedAt = updatedAt
        )

    private fun ChatMessageEntity.toUi(): ChatMessageUi {
        val parsedRole = if (role == MessageRole.USER.name) MessageRole.USER else MessageRole.ASSISTANT
        return ChatMessageUi(
            id = id,
            sessionId = sessionId,
            role = parsedRole,
            content = content,
            arabicQueries = decodeStringList(arabicQueriesJson),
            citations = decodeCitations(citationsJson),
            aiMode = AiMode.fromCode(aiModeCode),
            isOfflineFallback = isOfflineFallback,
            isError = isError,
            createdAt = createdAt
        )
    }

    private fun encodeStringList(list: List<String>): String {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun decodeStringList(json: String): List<String> =
        runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        }.getOrDefault(emptyList())

    private fun encodeCitations(citations: List<TurathCitation>): String {
        val arr = JSONArray()
        citations.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("bookId", c.bookId)
                    put("bookTitle", c.bookTitle)
                    put("authorName", c.authorName)
                    put("pageNumber", c.pageNumber)
                    put("volume", c.volume)
                    put("arabicExcerpt", c.arabicExcerpt)
                    put("turathUrl", c.turathUrl)
                    put("isFromLocalCache", c.isFromLocalCache)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeCitations(json: String): List<TurathCitation> =
        runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                TurathCitation(
                    bookId = obj.optInt("bookId", 0),
                    bookTitle = obj.optString("bookTitle"),
                    authorName = obj.optString("authorName"),
                    pageNumber = obj.optInt("pageNumber", 1),
                    volume = obj.optString("volume"),
                    arabicExcerpt = obj.optString("arabicExcerpt"),
                    turathUrl = obj.optString("turathUrl"),
                    isFromLocalCache = obj.optBoolean("isFromLocalCache", false)
                )
            }
        }.getOrDefault(emptyList())
}
