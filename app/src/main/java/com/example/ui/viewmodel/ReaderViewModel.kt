package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CachedKitabEntryEntity
import com.example.data.local.ChatRepository
import com.example.data.local.KitabCatalogData
import com.example.data.remote.GroqStreamingClient
import com.example.data.remote.MalayTranslationRepository
import com.example.data.remote.TurathRepository
import com.example.ui.model.CatalogKitabItem
import com.example.ui.model.KitabBookStructure
import com.example.ui.model.KitabTocItem
import com.example.ui.model.ReaderLanguageMode
import com.example.ui.model.TurathCitation
import com.example.ui.model.TurathPageContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReaderSessionUiState(
    val bookId: Int = 0,
    val bookStructure: KitabBookStructure? = null,
    val isLoadingStructure: Boolean = true,
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val loadedPages: Map<Int, TurathPageContent> = emptyMap(),
    val loadingPages: Set<Int> = emptySet(),
    val translationsByPage: Map<Int, String> = emptyMap(),
    val translationSourcesByPage: Map<Int, String> = emptyMap(),
    val translatingPages: Set<Int> = emptySet(),
    val translationFeedback: String? = null,
    val languageMode: ReaderLanguageMode = ReaderLanguageMode.BILINGUAL,
    val inBookSearchQuery: String = "",
    val inBookSearchResults: List<TurathCitation> = emptyList(),
    val isSearchingInBook: Boolean = false,
    val bookmarkedPages: Set<Int> = emptySet(),
    val jumpTargetPage: Int = 1,
    val jumpRequestId: Int = 0
) {
    fun resolveCurrentVolumeNumber(page: Int = currentPage): Int {
        val vols = bookStructure?.volumes.orEmpty()
        val match = vols.firstOrNull { page in it.startPage..it.endPage }
        return match?.volumeNumber ?: 1
    }

    fun resolveActiveChapterTitle(page: Int = currentPage): String {
        val pageHeading = loadedPages[page]?.heading.orEmpty()
        if (pageHeading.isNotBlank()) return pageHeading
        val flat = bookStructure?.flatToc?.takeIf { it.isNotEmpty() } ?: flattenToc(bookStructure?.tocTree.orEmpty())
        val match = flat.lastOrNull { it.pageNumber <= page }
        return match?.title ?: bookStructure?.titleArabic ?: "Kitab #$bookId"
    }

    fun resolveActiveTocId(page: Int = currentPage): String? {
        val flat = bookStructure?.flatToc?.takeIf { it.isNotEmpty() } ?: flattenToc(bookStructure?.tocTree.orEmpty())
        return flat.lastOrNull { it.pageNumber <= page }?.id
    }

    private fun flattenToc(items: List<KitabTocItem>): List<KitabTocItem> {
        val out = mutableListOf<KitabTocItem>()
        fun walk(list: List<KitabTocItem>) {
            for (item in list) {
                out.add(item)
                if (item.children.isNotEmpty()) walk(item.children)
            }
        }
        walk(items)
        return out
    }
}

class ReaderViewModel(
    private val turathRepository: TurathRepository,
    private val chatRepository: ChatRepository,
    private val groqClient: GroqStreamingClient,
    private val malayTranslationRepository: MalayTranslationRepository = MalayTranslationRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReaderSessionUiState())
    val uiState: StateFlow<ReaderSessionUiState> = _uiState.asStateFlow()

    private var translationsJob: Job? = null
    private var bookmarksJob: Job? = null
    private var searchJob: Job? = null
    private var activeBookId: Int = -1
    private var bookCachedEntries: List<CachedKitabEntryEntity> = emptyList()
    private val autoCheckedTranslationKeys = mutableSetOf<String>()

    fun openBook(bookId: Int, initialPage: Int, forceRefresh: Boolean = false) {
        val safeInitial = initialPage.coerceAtLeast(1)
        if (!forceRefresh && activeBookId == bookId && _uiState.value.bookStructure?.isRemoteVerified == true) {
            jumpToPage(safeInitial)
            return
        }

        activeBookId = bookId
        val catalogItem = findCatalogItem(bookId)

        _uiState.value = ReaderSessionUiState(
            bookId = bookId,
            isLoadingStructure = true,
            currentPage = safeInitial,
            totalPages = safeInitial,
            jumpTargetPage = safeInitial,
            jumpRequestId = 1
        )

        observeBookTranslations(bookId)
        observeBookBookmarks(bookId)

        viewModelScope.launch {
            bookCachedEntries = chatRepository.getCachedEntriesForBook(bookId)
            val cachedStructure = if (forceRefresh) null else chatRepository.getBookStructure(bookId)
            val hasVerifiedCached = cachedStructure != null &&
                cachedStructure.isRemoteVerified &&
                cachedStructure.volumes.isNotEmpty() &&
                cachedStructure.tocTree.none { it.id.startsWith("fb_") } &&
                (cachedStructure.totalPages > 1 || cachedStructure.tocTree.isNotEmpty())

            val structure = if (hasVerifiedCached && cachedStructure != null) {
                turathRepository.registerResolvedBookId(bookId, cachedStructure.resolvedBookId)
                cachedStructure
            } else {
                val remoteStructure = turathRepository.getBookStructure(bookId, catalogItem)
                if (remoteStructure.isRemoteVerified) {
                    runCatching {
                        chatRepository.saveBookStructure(
                            structure = remoteStructure,
                            sourceUrl = "${turathRepository.getBaseUrl()}/book/${remoteStructure.resolvedBookId}"
                        )
                    }
                }
                remoteStructure
            }

            val safeTotal = maxOf(
                structure.totalPages,
                bookCachedEntries.maxOfOrNull { it.pageNumber } ?: 1,
                safeInitial
            )
            val normalizedStructure = structure.copy(totalPages = safeTotal)

            _uiState.update { state ->
                if (state.bookId != bookId) state
                else state.copy(
                    bookStructure = normalizedStructure,
                    isLoadingStructure = false,
                    totalPages = safeTotal,
                    currentPage = safeInitial.coerceIn(1, safeTotal),
                    jumpTargetPage = safeInitial.coerceIn(1, safeTotal),
                    jumpRequestId = state.jumpRequestId + 1
                )
            }

            ensurePageLoaded(safeInitial)
            if (safeInitial + 1 <= safeTotal) {
                ensurePageLoaded(safeInitial + 1)
            }
        }
    }

    fun retryLoadBook() {
        val state = _uiState.value
        if (state.bookId <= 0) return
        openBook(bookId = state.bookId, initialPage = state.currentPage, forceRefresh = true)
    }

    private fun observeBookTranslations(bookId: Int) {
        translationsJob?.cancel()
        translationsJob = viewModelScope.launch {
            combine(
                chatRepository.observePageTranslationsForBook(bookId),
                chatRepository.observePageTranslationSourcesForBook(bookId)
            ) { translations, sources ->
                translations to sources
            }.collect { (translations, sources) ->
                _uiState.update { state ->
                    if (state.bookId != bookId) state
                    else state.copy(
                        translationsByPage = translations,
                        translationSourcesByPage = sources
                    )
                }
            }
        }
    }

    private fun observeBookBookmarks(bookId: Int) {
        bookmarksJob?.cancel()
        bookmarksJob = viewModelScope.launch {
            chatRepository.observeBookmarks().collect { list ->
                val pages = list.filter { it.bookId == bookId }.map { it.pageNumber }.toSet()
                _uiState.update { state ->
                    if (state.bookId != bookId) state
                    else state.copy(bookmarkedPages = pages)
                }
            }
        }
    }

    fun onVisiblePageChanged(page: Int) {
        val state = _uiState.value
        val clamped = page.coerceIn(1, state.totalPages.coerceAtLeast(1))
        if (clamped != state.currentPage) {
            _uiState.update { it.copy(currentPage = clamped) }
        }
        ensurePageLoaded(clamped)
        if (clamped + 1 <= state.totalPages) {
            ensurePageLoaded(clamped + 1)
        }
    }

    fun jumpToPage(page: Int) {
        val state = _uiState.value
        val clamped = page.coerceIn(1, state.totalPages.coerceAtLeast(1))
        _uiState.update {
            it.copy(
                currentPage = clamped,
                jumpTargetPage = clamped,
                jumpRequestId = it.jumpRequestId + 1
            )
        }
        ensurePageLoaded(clamped)
        if (clamped + 1 <= state.totalPages) {
            ensurePageLoaded(clamped + 1)
        }
    }

    fun setLanguageMode(mode: ReaderLanguageMode) {
        _uiState.update { it.copy(languageMode = mode) }
    }

    fun clearTranslationFeedback() {
        _uiState.update { it.copy(translationFeedback = null) }
    }

    fun ensurePageLoaded(pageNumber: Int) {
        val state = _uiState.value
        val bookId = state.bookId
        if (bookId <= 0 || pageNumber < 1) return
        if (state.loadedPages.containsKey(pageNumber) || state.loadingPages.contains(pageNumber)) return

        _uiState.update { it.copy(loadingPages = it.loadingPages + pageNumber) }

        viewModelScope.launch {
            val catalogItem = findCatalogItem(bookId)
            val effectiveBookId = _uiState.value.bookStructure?.resolvedBookId ?: bookId
            val cachedPage = chatRepository.getCachedEntryForBookPage(bookId, pageNumber)
            val isStarterStub = catalogItem != null && cachedPage != null &&
                cachedPage.arabicExcerpt.trim() == catalogItem.starterArabicExcerpt.trim()
            val isBrokenErrorCache = cachedPage != null && (
                cachedPage.arabicExcerpt.startsWith("Teks halaman tidak tersedia") ||
                    cachedPage.arabicExcerpt.startsWith("تعذر تحميل نص الصفحة")
                )
            val hasFullOfflinePage = cachedPage != null &&
                cachedPage.arabicExcerpt.isNotBlank() &&
                !isStarterStub &&
                !isBrokenErrorCache &&
                (cachedPage.sourceUrl.isNotBlank() || cachedPage.arabicExcerpt.length > 260)

            val resolvedPage = if (hasFullOfflinePage && cachedPage != null) {
                TurathPageContent(
                    bookId = effectiveBookId,
                    bookTitle = cachedPage.bookTitleArabic.ifBlank { cachedPage.bookTitle },
                    authorName = cachedPage.authorName,
                    pageNumber = pageNumber,
                    volume = cachedPage.volume.ifBlank { _uiState.value.resolveCurrentVolumeNumber(pageNumber).toString() },
                    heading = cachedPage.heading.ifBlank { _uiState.value.resolveActiveChapterTitle(pageNumber) },
                    text = cachedPage.arabicExcerpt,
                    malayTranslation = cachedPage.malayTranslation.takeIf { it.isNotBlank() },
                    turathUrl = cachedPage.sourceUrl.ifBlank { "${turathRepository.getBaseUrl()}/book/$effectiveBookId/$pageNumber" }
                )
            } else {
                val remoteResult = turathRepository.getPage(effectiveBookId, pageNumber)
                remoteResult.onSuccess { fetched ->
                    runCatching {
                        chatRepository.insertCachedEntries(
                            listOf(
                                CachedKitabEntryEntity(
                                    bookId = bookId,
                                    moduleId = catalogItem?.module?.id ?: "kitab_hadis",
                                    bookTitle = catalogItem?.titleMalay ?: fetched.bookTitle,
                                    bookTitleArabic = fetched.bookTitle,
                                    authorName = fetched.authorName.ifBlank { catalogItem?.author.orEmpty() },
                                    pageNumber = pageNumber,
                                    volume = fetched.volume.ifBlank { _uiState.value.resolveCurrentVolumeNumber(pageNumber).toString() },
                                    heading = fetched.heading,
                                    arabicExcerpt = fetched.text,
                                    malaySummary = catalogItem?.starterMalaySummary.orEmpty(),
                                    malayTranslation = cachedPage?.malayTranslation.orEmpty(),
                                    translationSource = cachedPage?.translationSource.orEmpty(),
                                    keywords = catalogItem?.keywords.orEmpty(),
                                    sourceUrl = fetched.turathUrl
                                )
                            )
                        )
                    }
                }.getOrElse {
                    buildOfflineFallbackPage(bookId, pageNumber)
                }
            }

            _uiState.update { current ->
                if (current.bookId != bookId) current
                else {
                    val newTotal = maxOf(current.totalPages, resolvedPage.pageNumber)
                    current.copy(
                        totalPages = newTotal,
                        loadedPages = current.loadedPages + (pageNumber to resolvedPage),
                        loadingPages = current.loadingPages - pageNumber
                    )
                }
            }

            // Silently check for verified authentic Malay translation if not yet persisted offline.
            // Never alters Arabic text and strictly ignores pages/books with no genuine translation.
            autoLoadVerifiedTranslationIfAvailable(bookId, pageNumber, resolvedPage.text)
        }
    }

    private fun autoLoadVerifiedTranslationIfAvailable(
        bookId: Int,
        pageNumber: Int,
        arabicTextUntouched: String
    ) {
        val checkKey = "${bookId}_$pageNumber"
        if (!autoCheckedTranslationKeys.add(checkKey)) return
        if (_uiState.value.translationsByPage.containsKey(pageNumber)) return

        viewModelScope.launch {
            val existingOffline = chatRepository.getPageTranslation(bookId, pageNumber)
            if (!existingOffline.isNullOrBlank()) return@launch

            // Check if page translation was stored inside cached_kitab_entries during offline download
            val cachedEntryMatch = bookCachedEntries.firstOrNull {
                it.pageNumber == pageNumber && it.malayTranslation.isNotBlank()
            }
            if (cachedEntryMatch != null) {
                chatRepository.savePageTranslation(
                    bookId = bookId,
                    pageNumber = pageNumber,
                    malayTranslation = cachedEntryMatch.malayTranslation,
                    sourceLabel = cachedEntryMatch.translationSource
                )
                return@launch
            }

            if (!malayTranslationRepository.hasVerifiedTranslationSource(bookId)) return@launch

            val verified = runCatching {
                malayTranslationRepository.fetchAuthenticPageTranslation(
                    bookId = bookId,
                    pageNumber = pageNumber,
                    arabicText = arabicTextUntouched,
                    catalogItem = findCatalogItem(bookId)
                )
            }.onFailure {
                if (it is CancellationException) throw it
            }.getOrNull()

            if (verified != null && verified.formattedMalayText.isNotBlank()) {
                chatRepository.savePageTranslation(
                    bookId = bookId,
                    pageNumber = pageNumber,
                    malayTranslation = verified.formattedMalayText,
                    sourceLabel = verified.sourceLabel
                )
            }
        }
    }

    fun translatePageOnDemand(pageNumber: Int = _uiState.value.currentPage) {
        val state = _uiState.value
        val bookId = state.bookId
        if (bookId <= 0 || pageNumber < 1) return
        if (state.translatingPages.contains(pageNumber)) return

        viewModelScope.launch {
            // 1. Check permanent Room offline cache first
            val cached = chatRepository.getPageTranslation(bookId, pageNumber)
            if (!cached.isNullOrBlank()) {
                _uiState.update { current ->
                    val nextMode = if (current.languageMode == ReaderLanguageMode.ARAB_ONLY) {
                        ReaderLanguageMode.BILINGUAL
                    } else {
                        current.languageMode
                    }
                    current.copy(
                        languageMode = nextMode,
                        translationFeedback = "Terjemahan halaman $pageNumber dimuat daripada data offline."
                    )
                }
                return@launch
            }

            // Ensure untouched Arabic page text exists
            var pageContent = _uiState.value.loadedPages[pageNumber]
            val effectiveBookId = _uiState.value.bookStructure?.resolvedBookId ?: bookId
            if (pageContent == null) {
                pageContent = turathRepository.getPage(effectiveBookId, pageNumber).getOrElse {
                    buildOfflineFallbackPage(bookId, pageNumber)
                }
                _uiState.update { current ->
                    current.copy(loadedPages = current.loadedPages + (pageNumber to pageContent))
                }
            }

            _uiState.update {
                it.copy(
                    translatingPages = it.translatingPages + pageNumber,
                    translationFeedback = null
                )
            }

            // 2. Prioritize authentic verified Malay scholarly translations
            val verifiedResult = runCatching {
                malayTranslationRepository.fetchAuthenticPageTranslation(
                    bookId = bookId,
                    pageNumber = pageNumber,
                    arabicText = pageContent.text,
                    catalogItem = findCatalogItem(bookId)
                )
            }.onFailure {
                if (it is CancellationException) throw it
            }.getOrNull()

            if (verifiedResult != null && verifiedResult.formattedMalayText.isNotBlank()) {
                chatRepository.savePageTranslation(
                    bookId = bookId,
                    pageNumber = pageNumber,
                    malayTranslation = verifiedResult.formattedMalayText,
                    sourceLabel = verifiedResult.sourceLabel
                )
                _uiState.update { current ->
                    val nextMode = if (current.languageMode == ReaderLanguageMode.ARAB_ONLY) {
                        ReaderLanguageMode.BILINGUAL
                    } else {
                        current.languageMode
                    }
                    current.copy(
                        translatingPages = current.translatingPages - pageNumber,
                        languageMode = nextMode,
                        translationFeedback = "Terjemahan rasmi halaman $pageNumber disimpan ke data offline."
                    )
                }
                return@launch
            }

            // 3. Otherwise, only translate on-demand if a live AI provider is configured
            if (groqClient.hasConfiguredApiKey()) {
                val aiTranslated = runCatching {
                    groqClient.translatePageToMalay(
                        bookTitle = pageContent.bookTitle,
                        arabicText = pageContent.text
                    )
                }.onFailure {
                    if (it is CancellationException) throw it
                }.getOrNull()

                if (!aiTranslated.isNullOrBlank()) {
                    chatRepository.savePageTranslation(
                        bookId = bookId,
                        pageNumber = pageNumber,
                        malayTranslation = aiTranslated,
                        sourceLabel = "Terjemahan AI · Disimpan Offline"
                    )
                    _uiState.update { current ->
                        val nextMode = if (current.languageMode == ReaderLanguageMode.ARAB_ONLY) {
                            ReaderLanguageMode.BILINGUAL
                        } else {
                            current.languageMode
                        }
                        current.copy(
                            translatingPages = current.translatingPages - pageNumber,
                            languageMode = nextMode,
                            translationFeedback = "Terjemahan halaman $pageNumber disimpan ke data offline."
                        )
                    }
                    return@launch
                }
            }

            // 4. Strictly NO fabrication: if no authentic translation exists, ignore without saving fake text
            _uiState.update { current ->
                current.copy(
                    translatingPages = current.translatingPages - pageNumber,
                    translationFeedback = "Tiada terjemahan Bahasa Melayu rasmi bagi halaman $pageNumber. Teks Arab asal dikekalkan tanpa rekaan."
                )
            }
        }
    }

    fun updateInBookSearchQuery(query: String) {
        _uiState.update { it.copy(inBookSearchQuery = query) }
        if (query.isBlank()) {
            _uiState.update { it.copy(inBookSearchResults = emptyList(), isSearchingInBook = false) }
        }
    }

    fun executeInBookSearch(queryOverride: String? = null) {
        val state = _uiState.value
        val query = (queryOverride ?: state.inBookSearchQuery).trim()
        if (query.isBlank()) return

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    inBookSearchQuery = query,
                    isSearchingInBook = true
                )
            }

            val effectiveBookId = state.bookStructure?.resolvedBookId ?: state.bookId
            val remoteHits = turathRepository.searchInBook(effectiveBookId, query)
            val localHits = if (remoteHits.isNotEmpty()) {
                remoteHits
            } else {
                val lower = query.lowercase()
                state.loadedPages.values.filter { p ->
                    p.text.lowercase().contains(lower) || p.heading.lowercase().contains(lower)
                }.map { p ->
                    TurathCitation(
                        bookId = p.bookId,
                        bookTitle = p.bookTitle,
                        authorName = p.authorName,
                        pageNumber = p.pageNumber,
                        volume = p.volume,
                        arabicExcerpt = p.text.take(260),
                        isFromLocalCache = true
                    )
                }
            }

            _uiState.update {
                it.copy(
                    isSearchingInBook = false,
                    inBookSearchResults = localHits
                )
            }
        }
    }

    fun toggleBookmarkForPage(pageNumber: Int = _uiState.value.currentPage) {
        val state = _uiState.value
        val bookId = state.bookId
        val page = state.loadedPages[pageNumber] ?: return
        val currentlyBookmarked = pageNumber in state.bookmarkedPages
        viewModelScope.launch {
            chatRepository.toggleBookmark(
                citation = TurathCitation(
                    bookId = bookId,
                    bookTitle = page.bookTitle,
                    authorName = page.authorName,
                    pageNumber = pageNumber,
                    volume = page.volume.ifBlank { state.resolveCurrentVolumeNumber(pageNumber).toString() },
                    arabicExcerpt = page.text.take(400),
                    turathUrl = page.turathUrl
                ),
                currentlyBookmarked = currentlyBookmarked
            )
        }
    }

    private suspend fun buildOfflineFallbackPage(bookId: Int, pageNumber: Int): TurathPageContent {
        val structure = _uiState.value.bookStructure
        val catalogItem = findCatalogItem(bookId)
        val cachedEntries = if (bookCachedEntries.isNotEmpty()) bookCachedEntries else chatRepository.getCachedEntriesForBook(bookId)
        val matchedEntry = cachedEntries.firstOrNull { it.pageNumber == pageNumber } ?: cachedEntries.firstOrNull()

        val titleArabic = structure?.titleArabic
            ?: catalogItem?.titleArabic
            ?: matchedEntry?.bookTitleArabic
            ?: "Kitab #$bookId"
        val author = structure?.author
            ?: catalogItem?.author
            ?: matchedEntry?.authorName
            ?: "Ulama Muktabar"
        val volNum = _uiState.value.resolveCurrentVolumeNumber(pageNumber).toString()
        val heading = _uiState.value.resolveActiveChapterTitle(pageNumber)

        val arabicText = when {
            pageNumber == 1 && catalogItem != null -> {
                """
                ${catalogItem.titleArabic}
                الكتاب: ${catalogItem.titleMalay}
                المؤلف: ${catalogItem.author}

                ${catalogItem.starterArabicExcerpt}
                """.trimIndent()
            }
            matchedEntry != null && matchedEntry.arabicExcerpt.isNotBlank() -> {
                """
                ${matchedEntry.bookTitleArabic} — صفحة $pageNumber

                ${matchedEntry.arabicExcerpt}
                """.trimIndent()
            }
            catalogItem != null -> {
                """
                ${catalogItem.titleArabic} — صفحة $pageNumber

                ${catalogItem.starterArabicExcerpt}
                """.trimIndent()
            }
            else -> {
                "تعذر تحميل نص الصفحة $pageNumber من tauthadis.ai.studio حالياً. تأكد من اتصال الإنترنت أو استخدم النسخة المخزنة محلياً."
            }
        }

        return TurathPageContent(
            bookId = bookId,
            bookTitle = titleArabic,
            authorName = author,
            pageNumber = pageNumber,
            volume = volNum,
            heading = heading,
            text = arabicText
        )
    }

    private fun findCatalogItem(bookId: Int): CatalogKitabItem? =
        KitabCatalogData.all110Kitab.firstOrNull {
            it.turathBookIdHint == bookId || it.localId == bookId
        }
}
