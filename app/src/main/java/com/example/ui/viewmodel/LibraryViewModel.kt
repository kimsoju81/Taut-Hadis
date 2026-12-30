package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ChatRepository
import com.example.data.local.KitabCatalogData
import com.example.data.local.OfflineKnowledgeEngine
import com.example.data.remote.TurathRepository
import com.example.ui.model.CatalogKitabItem
import com.example.ui.model.KitabModuleCategory
import com.example.ui.model.TurathCitation
import com.example.ui.model.TurathPageContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LibrarySearchState {
    data object Idle : LibrarySearchState
    data object Loading : LibrarySearchState
    data class Results(
        val query: String,
        val hits: List<TurathCitation>,
        val offlineNote: String? = null
    ) : LibrarySearchState
    data class Error(val message: String) : LibrarySearchState
}

sealed interface ReaderUiState {
    data object Loading : ReaderUiState
    data class Success(val page: TurathPageContent) : ReaderUiState
    data class Error(val message: String) : ReaderUiState
}

data class LibraryUiState(
    val searchQuery: String = "",
    val selectedModule: KitabModuleCategory? = null,
    val catalogKitab: List<CatalogKitabItem> = KitabCatalogData.all110Kitab,
    val searchState: LibrarySearchState = LibrarySearchState.Idle,
    val bookmarkedKeys: Set<String> = emptySet(),
    val cachedKitabCount: Int = 0,
    val cachedEntryCount: Int = 0
)

class LibraryViewModel(
    private val turathRepository: TurathRepository,
    private val chatRepository: ChatRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedModule = MutableStateFlow<KitabModuleCategory?>(null)
    private val _searchState = MutableStateFlow<LibrarySearchState>(LibrarySearchState.Idle)

    private val _readerState = MutableStateFlow<ReaderUiState>(ReaderUiState.Loading)
    val readerState: StateFlow<ReaderUiState> = _readerState

    val uiState: StateFlow<LibraryUiState> = combine(
        _searchQuery,
        _selectedModule,
        _searchState,
        chatRepository.observeBookmarks().map { list ->
            list.map { "${it.bookId}_${it.pageNumber}" }.toSet()
        },
        chatRepository.observeDownloadedBookCount(),
        chatRepository.observeDownloadedPageCount()
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val query = values[0] as String
        val module = values[1] as KitabModuleCategory?
        val searchState = values[2] as LibrarySearchState
        val bookmarkedKeys = values[3] as Set<String>
        val cachedBookCount = values[4] as Int
        val cachedEntryCount = values[5] as Int

        val filteredCatalog = if (module == null) {
            KitabCatalogData.all110Kitab
        } else {
            KitabCatalogData.all110Kitab.filter { it.module == module }
        }

        LibraryUiState(
            searchQuery = query,
            selectedModule = module,
            catalogKitab = filteredCatalog,
            searchState = searchState,
            bookmarkedKeys = bookmarkedKeys,
            cachedKitabCount = cachedBookCount,
            cachedEntryCount = cachedEntryCount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LibraryUiState()
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        if (query.isBlank()) {
            _searchState.value = LibrarySearchState.Idle
        }
    }

    fun selectModule(module: KitabModuleCategory?) {
        _selectedModule.value = module
    }

    fun searchAll(queryOverride: String? = null) {
        val targetQuery = (queryOverride ?: _searchQuery.value).trim()
        if (targetQuery.isBlank()) {
            _searchState.value = LibrarySearchState.Idle
            return
        }
        _searchQuery.value = targetQuery
        viewModelScope.launch {
            _searchState.value = LibrarySearchState.Loading

            // 1. Local Room offline search across 10 modules (always available)
            val cachedRows = chatRepository.getAllCachedEntriesOnce()
            val localHits = OfflineKnowledgeEngine.searchLocalEntries(
                rawQuery = targetQuery,
                cachedEntries = cachedRows,
                limit = 10
            ).map { entry ->
                TurathCitation(
                    bookId = entry.bookId,
                    bookTitle = entry.bookTitleArabic.ifBlank { entry.bookTitle },
                    authorName = entry.authorName,
                    pageNumber = entry.pageNumber,
                    volume = entry.volume,
                    arabicExcerpt = "${entry.arabicExcerpt}\n\n[Ringkasan: ${entry.malaySummary}]",
                    isFromLocalCache = true
                )
            }

            // 2. Attempt live Turath.io API search (expanding Malay queries to Arabic equivalents) and merge
            try {
                val arabicExpansions = OfflineKnowledgeEngine.extractArabicQueriesForRemoteSearch(targetQuery)
                val remoteQueries = (arabicExpansions + listOf(targetQuery)).distinct().take(3)
                val remoteHits = turathRepository.searchAcrossTurath(
                    queries = remoteQueries,
                    maxTotalResults = 15
                )
                val merged = (remoteHits + localHits)
                    .distinctBy { "${it.bookId}_${it.pageNumber}" }
                val note = if (remoteHits.isEmpty() && localHits.isNotEmpty()) {
                    "Memaparkan hasil daripada simpanan luar talian (Room). Pastikan sambungan internet aktif untuk carian penuh Turath.io."
                } else {
                    null
                }
                _searchState.value = LibrarySearchState.Results(
                    query = targetQuery,
                    hits = merged,
                    offlineNote = note
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Remote Turath.io search unavailable; serving local Room hits", e)
                if (localHits.isNotEmpty()) {
                    _searchState.value = LibrarySearchState.Results(
                        query = targetQuery,
                        hits = localHits,
                        offlineNote = "Memaparkan hasil daripada Simpanan Luar Talian (Room) kerana sambungan Turath.io terhad."
                    )
                } else {
                    _searchState.value = LibrarySearchState.Error(
                        e.localizedMessage ?: "Tiada padanan setempat dan sambungan Turath.io gagal."
                    )
                }
            }
        }
    }

    fun loadPage(bookId: Int, pageNumber: Int) {
        viewModelScope.launch {
            _readerState.value = ReaderUiState.Loading
            val remoteResult = turathRepository.getPage(bookId, pageNumber)
            if (remoteResult.isSuccess) {
                _readerState.value = ReaderUiState.Success(remoteResult.getOrThrow())
                return@launch
            }

            // Offline-first fallback to Room cached entry or starter catalog
            val cachedEntry = chatRepository.getAllCachedEntriesOnce()
                .firstOrNull { it.bookId == bookId }
            val catalogItem = KitabCatalogData.all110Kitab
                .firstOrNull { it.turathBookIdHint == bookId }

            if (cachedEntry != null) {
                _readerState.value = ReaderUiState.Success(
                    TurathPageContent(
                        bookId = bookId,
                        bookTitle = cachedEntry.bookTitleArabic.ifBlank { cachedEntry.bookTitle },
                        authorName = cachedEntry.authorName,
                        pageNumber = pageNumber,
                        volume = cachedEntry.volume.ifBlank { "1" },
                        heading = "${cachedEntry.bookTitle} (Simpanan Luar Talian)",
                        text = "${cachedEntry.arabicExcerpt}\n\n[Huraian Ringkas]: ${cachedEntry.malaySummary}"
                    )
                )
            } else if (catalogItem != null) {
                _readerState.value = ReaderUiState.Success(
                    TurathPageContent(
                        bookId = bookId,
                        bookTitle = catalogItem.titleArabic,
                        authorName = catalogItem.author,
                        pageNumber = pageNumber,
                        volume = "1",
                        heading = "${catalogItem.titleMalay} (Mod Luar Talian)",
                        text = "${catalogItem.starterArabicExcerpt}\n\n[Huraian Ringkas]: ${catalogItem.starterMalaySummary}"
                    )
                )
            } else {
                val msg = remoteResult.exceptionOrNull()?.localizedMessage
                    ?: "Gagal memuatkan halaman kitab."
                _readerState.value = ReaderUiState.Error(msg)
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

    private companion object {
        const val TAG = "LibraryViewModel"
    }
}
