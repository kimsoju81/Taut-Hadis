package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BookmarkedCitationEntity
import com.example.data.local.ChatRepository
import com.example.data.local.KitabCatalogData
import com.example.ui.model.CatalogKitabItem
import com.example.ui.model.KitabModuleCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class BacaanSubTab(val label: String) {
    RAK_BUKU("Rak Buku"),
    PENANDA("Penanda Buku")
}

data class BookmarksUiState(
    val activeSubTab: BacaanSubTab = BacaanSubTab.RAK_BUKU,
    val shelfSearchQuery: String = "",
    val selectedModule: KitabModuleCategory? = null,
    val shelfKitab: List<CatalogKitabItem> = KitabCatalogData.all110Kitab,
    val totalKitabCount: Int = KitabCatalogData.all110Kitab.size,
    val bookmarks: List<BookmarkedCitationEntity> = emptyList(),
    val cachedKitabCount: Int = 0,
    val cachedEntryCount: Int = 0
)

class BookmarksViewModel(
    private val chatRepository: ChatRepository
) : ViewModel() {

    private val activeSubTab = MutableStateFlow(BacaanSubTab.RAK_BUKU)
    private val shelfSearchQuery = MutableStateFlow("")
    private val selectedModule = MutableStateFlow<KitabModuleCategory?>(null)
    val selectedModuleState: StateFlow<KitabModuleCategory?> = selectedModule

    private val filterFlow = combine(
        activeSubTab,
        shelfSearchQuery,
        selectedModule
    ) { subTab, query, module ->
        Triple(subTab, query, module)
    }

    val uiState: StateFlow<BookmarksUiState> = combine(
        filterFlow,
        chatRepository.observeBookmarks(),
        chatRepository.observeDownloadedBookCount(),
        chatRepository.observeDownloadedPageCount()
    ) { (subTab, query, module), bookmarks, cachedKitabCount, cachedEntryCount ->
        val trimmed = query.trim().lowercase()
        val filteredShelf = KitabCatalogData.all110Kitab.filter { kitab ->
            val moduleMatches = module == null || kitab.module == module
            val queryMatches = trimmed.isBlank() ||
                kitab.titleMalay.lowercase().contains(trimmed) ||
                kitab.titleArabic.lowercase().contains(trimmed) ||
                kitab.author.lowercase().contains(trimmed) ||
                kitab.module.title.lowercase().contains(trimmed) ||
                kitab.keywords.lowercase().contains(trimmed)
            moduleMatches && queryMatches
        }

        BookmarksUiState(
            activeSubTab = subTab,
            shelfSearchQuery = query,
            selectedModule = module,
            shelfKitab = filteredShelf,
            totalKitabCount = KitabCatalogData.all110Kitab.size,
            bookmarks = bookmarks,
            cachedKitabCount = cachedKitabCount,
            cachedEntryCount = cachedEntryCount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BookmarksUiState()
    )

    fun selectSubTab(tab: BacaanSubTab) {
        activeSubTab.value = tab
    }

    fun updateShelfSearch(query: String) {
        shelfSearchQuery.value = query
    }

    fun selectModule(module: KitabModuleCategory?) {
        selectedModule.value = module
    }

    fun openCategoryShelf(module: KitabModuleCategory) {
        activeSubTab.value = BacaanSubTab.RAK_BUKU
        shelfSearchQuery.value = ""
        selectedModule.value = module
    }

    fun removeBookmark(id: Long) {
        viewModelScope.launch {
            chatRepository.removeBookmarkById(id)
        }
    }
}
