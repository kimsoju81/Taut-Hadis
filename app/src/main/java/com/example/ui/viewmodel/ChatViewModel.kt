package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ChatRepository
import com.example.data.local.KitabCatalogData
import com.example.data.local.OfflineKnowledgeEngine
import com.example.data.remote.GroqStreamingClient
import com.example.data.remote.MissingGroqApiKeyException
import com.example.data.remote.TurathRepository
import com.example.ui.model.AiMode
import com.example.ui.model.ChatMessageUi
import com.example.ui.model.ChatSessionUi
import com.example.ui.model.InferenceStage
import com.example.ui.model.KitabModuleCategory
import com.example.ui.model.MessageRole
import com.example.ui.model.TopicMode
import com.example.ui.model.TurathCitation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChatScreenUiState(
    val activeSessionId: Long? = null,
    val aiMode: AiMode = AiMode.LAJU,
    val topicMode: TopicMode = TopicMode.UMUM,
    val activeSessions: List<ChatSessionUi> = emptyList(),
    val trashedSessions: List<ChatSessionUi> = emptyList(),
    val messages: List<ChatMessageUi> = emptyList(),
    val streamingContent: String = "",
    val streamingCitations: List<TurathCitation> = emptyList(),
    val streamingQueries: List<String> = emptyList(),
    val inferenceStage: InferenceStage = InferenceStage.IDLE,
    val bookmarkedKeys: Set<String> = emptySet(),
    val hasGroqApiKey: Boolean = false,
    val cachedKitabCount: Int = 0,
    val editingMessageId: Long? = null
) {
    val isGenerating: Boolean get() = inferenceStage != InferenceStage.IDLE
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val chatRepository: ChatRepository,
    private val turathRepository: TurathRepository,
    private val groqClient: GroqStreamingClient
) : ViewModel() {

    private val _activeSessionId = MutableStateFlow<Long?>(null)
    private val _aiMode = MutableStateFlow(AiMode.LAJU)
    private val _topicMode = MutableStateFlow(TopicMode.UMUM)
    private val _streamingContent = MutableStateFlow("")
    private val _streamingCitations = MutableStateFlow<List<TurathCitation>>(emptyList())
    private val _streamingQueries = MutableStateFlow<List<String>>(emptyList())
    private val _inferenceStage = MutableStateFlow(InferenceStage.IDLE)
    private val _editingMessageId = MutableStateFlow<Long?>(null)

    private var activeGenerationJob: Job? = null

    init {
        viewModelScope.launch {
            runCatching {
                chatRepository.enforceRetentionPolicies()
                // Seed starter kitab catalog into Room if completely empty so Offline mode works out of the box
                if (chatRepository.getCachedBookCountOnce() == 0) {
                    chatRepository.insertCachedEntries(KitabCatalogData.getStarterEntriesForDatabase().take(24))
                }
            }
        }
    }

    private val activeSessionsFlow = chatRepository.observeActiveSessions()
    private val trashedSessionsFlow = chatRepository.observeTrashedSessions()
    private val messagesFlow = _activeSessionId.flatMapLatest { sessionId ->
        if (sessionId == null) flowOf(emptyList())
        else chatRepository.observeMessages(sessionId)
    }
    private val bookmarkedKeysFlow = chatRepository.observeBookmarks()
        .map { list -> list.map { "${it.bookId}_${it.pageNumber}" }.toSet() }
    private val cachedCountFlow = chatRepository.observeCachedBookCount()

    val uiState: StateFlow<ChatScreenUiState> = combine(
        _activeSessionId,
        _aiMode,
        _topicMode,
        activeSessionsFlow,
        trashedSessionsFlow,
        messagesFlow,
        _streamingContent,
        _streamingCitations,
        _streamingQueries,
        _inferenceStage,
        bookmarkedKeysFlow,
        cachedCountFlow,
        _editingMessageId
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        ChatScreenUiState(
            activeSessionId = values[0] as Long?,
            aiMode = values[1] as AiMode,
            topicMode = values[2] as TopicMode,
            activeSessions = values[3] as List<ChatSessionUi>,
            trashedSessions = values[4] as List<ChatSessionUi>,
            messages = values[5] as List<ChatMessageUi>,
            streamingContent = values[6] as String,
            streamingCitations = values[7] as List<TurathCitation>,
            streamingQueries = values[8] as List<String>,
            inferenceStage = values[9] as InferenceStage,
            bookmarkedKeys = values[10] as Set<String>,
            hasGroqApiKey = groqClient.hasConfiguredApiKey(),
            cachedKitabCount = values[11] as Int,
            editingMessageId = values[12] as Long?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ChatScreenUiState(hasGroqApiKey = groqClient.hasConfiguredApiKey())
    )

    fun setAiMode(mode: AiMode) {
        if (mode == AiMode.CARI_SEMUA) return // Handled by navigation action to Cari Semua
        _aiMode.value = mode
        val sid = _activeSessionId.value
        if (sid != null) {
            viewModelScope.launch { chatRepository.updateSessionAiMode(sid, mode) }
        }
    }

    fun setTopicMode(mode: TopicMode) {
        _topicMode.value = mode
    }

    fun setEditingMessage(messageId: Long?) {
        _editingMessageId.value = messageId
    }

    fun startNewChat() {
        activeGenerationJob?.cancel()
        _inferenceStage.value = InferenceStage.IDLE
        _streamingContent.value = ""
        _streamingCitations.value = emptyList()
        _streamingQueries.value = emptyList()
        _editingMessageId.value = null
        _activeSessionId.value = null
    }

    fun selectSession(session: ChatSessionUi) {
        activeGenerationJob?.cancel()
        _inferenceStage.value = InferenceStage.IDLE
        _streamingContent.value = ""
        _streamingCitations.value = emptyList()
        _streamingQueries.value = emptyList()
        _editingMessageId.value = null
        _activeSessionId.value = session.id
        _topicMode.value = session.topicMode
        if (session.aiMode != AiMode.CARI_SEMUA) {
            _aiMode.value = session.aiMode
        }
    }

    fun renameSession(sessionId: Long, newTitle: String) {
        viewModelScope.launch {
            chatRepository.renameSession(sessionId, newTitle)
        }
    }

    fun softDeleteSessions(sessionIds: List<Long>) {
        if (sessionIds.isEmpty()) return
        viewModelScope.launch {
            if (_activeSessionId.value in sessionIds) {
                startNewChat()
            }
            chatRepository.softDeleteSessions(sessionIds)
        }
    }

    fun restoreSessions(sessionIds: List<Long>) {
        if (sessionIds.isEmpty()) return
        viewModelScope.launch {
            chatRepository.restoreSessions(sessionIds)
        }
    }

    fun stopGeneration() {
        val partial = _streamingContent.value
        val sessionId = _activeSessionId.value
        val queries = _streamingQueries.value
        val citations = _streamingCitations.value
        val mode = _aiMode.value
        activeGenerationJob?.cancel()
        _inferenceStage.value = InferenceStage.IDLE
        _streamingContent.value = ""
        _streamingCitations.value = emptyList()
        _streamingQueries.value = emptyList()

        if (sessionId != null && partial.isNotBlank()) {
            viewModelScope.launch {
                chatRepository.saveMessage(
                    sessionId = sessionId,
                    role = MessageRole.ASSISTANT,
                    content = "$partial\n\n_(Penjanaan dihentikan oleh pengguna)_",
                    arabicQueries = queries,
                    citations = citations,
                    aiMode = mode
                )
            }
        }
    }

    fun toggleBookmark(citation: TurathCitation) {
        val key = "${citation.bookId}_${citation.pageNumber}"
        val isBookmarked = key in uiState.value.bookmarkedKeys
        viewModelScope.launch {
            chatRepository.toggleBookmark(citation, isBookmarked)
        }
    }

    fun sendMessage(rawQuestion: String) {
        val question = rawQuestion.trim()
        if (question.isBlank() || _inferenceStage.value != InferenceStage.IDLE) return

        val editingId = _editingMessageId.value
        _editingMessageId.value = null

        activeGenerationJob = viewModelScope.launch {
            var targetSessionId: Long? = null
            var priorHistory: List<ChatMessageUi> = emptyList()
            val selectedAiMode = _aiMode.value
            val selectedTopicMode = _topicMode.value

            try {
                val currentSessionId = _activeSessionId.value
                val sessionId = if (currentSessionId == null) {
                    val title = question.lines().firstOrNull()?.take(54) ?: "Sesi TautHadisAi"
                    val newId = chatRepository.createSession(
                        title = title,
                        topicMode = selectedTopicMode,
                        aiMode = selectedAiMode
                    )
                    _activeSessionId.value = newId
                    newId
                } else {
                    currentSessionId
                }
                targetSessionId = sessionId

                if (editingId != null && currentSessionId != null) {
                    chatRepository.updateEditedUserMessageAndTrimFollowing(
                        sessionId = sessionId,
                        messageId = editingId,
                        newContent = question
                    )
                    priorHistory = chatRepository.getMessagesOnce(sessionId).dropLast(1)
                } else {
                    priorHistory = chatRepository.getMessagesOnce(sessionId)
                    chatRepository.saveMessage(
                        sessionId = sessionId,
                        role = MessageRole.USER,
                        content = question,
                        aiMode = selectedAiMode
                    )
                }

                _streamingContent.value = ""
                _streamingCitations.value = emptyList()
                _streamingQueries.value = emptyList()

                val priorText = priorHistory.takeLast(4).joinToString(" ") { it.content }

                // Mod 4: OFFLINE direct mode
                if (selectedAiMode == AiMode.OFFLINE) {
                    executeOfflineFallback(
                        sessionId = sessionId,
                        question = question,
                        priorText = priorText,
                        reasonNote = "Mod Offline dipilih oleh pengguna."
                    )
                    return@launch
                }

                // If Universal AI API key missing -> automatic Offline engine fallback
                if (!groqClient.hasConfiguredApiKey()) {
                    executeOfflineFallback(
                        sessionId = sessionId,
                        question = question,
                        priorText = priorText,
                        reasonNote = "Kunci API AI belum ditetapkan — dialihkan ke enjin luar talian."
                    )
                    return@launch
                }

                val collectedCitations = mutableListOf<TurathCitation>()
                var arabicQueries: List<String> = emptyList()

                if (selectedAiMode == AiMode.KAMI_JAWAB) {
                    // Mod Kami Jawab: Hantar soalan ke JSON IndexedDB / Room Database (keutamaan Mazhab Syafi'i) -> Universal AI Chat API
                    _inferenceStage.value = InferenceStage.SEARCHING_LOCAL_CACHE
                    val cachedRows = chatRepository.getAllCachedEntriesOnce()
                    val localHits = OfflineKnowledgeEngine.searchLocalEntries(
                        rawQuery = question,
                        cachedEntries = cachedRows,
                        limit = 8,
                        priorHistoryText = priorText,
                        preferSyafii = true
                    )
                    localHits.forEach { entry ->
                        collectedCitations.add(
                            TurathCitation(
                                bookId = entry.bookId,
                                bookTitle = entry.bookTitleArabic.ifBlank { entry.bookTitle },
                                authorName = entry.authorName,
                                pageNumber = entry.pageNumber,
                                volume = entry.volume,
                                arabicExcerpt = entry.arabicExcerpt,
                                turathUrl = "${turathRepository.getBaseUrl()}/book/${entry.bookId}/${entry.pageNumber}",
                                isFromLocalCache = true
                            )
                        )
                    }
                    _streamingCitations.value = collectedCitations.toList()
                } else {
                    // Mod Laju: Hantar soalan -> Carian langsung tauthadis.ai.studio -> Hantar terus ke Universal AI Chat API
                    _inferenceStage.value = InferenceStage.EXTRACTING_TERMS
                    arabicQueries = groqClient.extractArabicSearchQueries(question, selectedTopicMode)
                    _streamingQueries.value = arabicQueries

                    _inferenceStage.value = InferenceStage.SEARCHING_TURATH
                    val remoteHits = runCatching {
                        turathRepository.searchAcrossTurath(
                            queries = arabicQueries,
                            maxTotalResults = 5
                        )
                    }.onFailure {
                        if (it is CancellationException) throw it
                        Log.w(TAG, "tauthadis.ai.studio search encountered error in Laju mode", it)
                    }.getOrDefault(emptyList())

                    remoteHits.forEach { remote ->
                        collectedCitations.add(
                            remote.copy(
                                turathUrl = remote.turathUrl.ifBlank {
                                    "${TurathRepository.WEB_APP_BASE_URL}/book/${remote.bookId}/${remote.pageNumber}"
                                }
                            )
                        )
                    }
                    _streamingCitations.value = collectedCitations.toList()
                }

                // Stream answer via Universal AI Chat API
                _inferenceStage.value = InferenceStage.STREAMING_ANSWER
                val buffer = StringBuilder()
                groqClient.streamScholarlyAnswer(
                    userQuestion = question,
                    topicMode = selectedTopicMode,
                    aiMode = selectedAiMode,
                    history = priorHistory,
                    citations = collectedCitations
                ).collect { delta ->
                    buffer.append(delta)
                    _streamingContent.value = buffer.toString()
                }

                val finalAnswer = buffer.toString().trim()
                if (finalAnswer.isBlank()) {
                    throw IllegalStateException("Model mengembalikan jawapan kosong.")
                }

                chatRepository.saveMessage(
                    sessionId = sessionId,
                    role = MessageRole.ASSISTANT,
                    content = finalAnswer,
                    arabicQueries = arabicQueries,
                    citations = collectedCitations,
                    aiMode = selectedAiMode,
                    isOfflineFallback = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Online AI failed, falling back to OfflineKnowledgeEngine", e)
                val sid = targetSessionId ?: _activeSessionId.value
                if (sid != null) {
                    val priorText = priorHistory.takeLast(4).joinToString(" ") { it.content }
                    val reason = when (e) {
                        is MissingGroqApiKeyException -> "Kunci API AI belum dikonfigurasi."
                        else -> e.localizedMessage ?: "Sambungan rangkaian atau API gagal."
                    }
                    executeOfflineFallback(
                        sessionId = sid,
                        question = question,
                        priorText = priorText,
                        reasonNote = reason
                    )
                }
            } finally {
                _inferenceStage.value = InferenceStage.IDLE
                _streamingContent.value = ""
                _streamingCitations.value = emptyList()
                _streamingQueries.value = emptyList()
            }
        }
    }

    private suspend fun executeOfflineFallback(
        sessionId: Long,
        question: String,
        priorText: String,
        reasonNote: String?
    ) {
        _inferenceStage.value = InferenceStage.GENERATING_OFFLINE
        val cachedEntries = chatRepository.getAllCachedEntriesOnce()
        val offlineResult = OfflineKnowledgeEngine.generateOfflineAnswer(
            question = question,
            cachedEntries = cachedEntries,
            priorHistoryText = priorText,
            reasonNote = reasonNote
        )
        _streamingQueries.value = offlineResult.extractedArabicTerms
        _streamingCitations.value = offlineResult.citations

        chatRepository.saveMessage(
            sessionId = sessionId,
            role = MessageRole.ASSISTANT,
            content = offlineResult.markdownResponse,
            arabicQueries = offlineResult.extractedArabicTerms,
            citations = offlineResult.citations,
            aiMode = AiMode.OFFLINE,
            isOfflineFallback = true,
            isError = false
        )
    }

    private companion object {
        const val TAG = "ChatViewModel"
    }
}
