package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.TocSidebarDrawer
import com.example.ui.model.ReaderLanguageMode
import com.example.ui.model.TurathPageContent
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.PastelEmeraldPrimary
import com.example.ui.theme.PastelGreenContainer
import com.example.ui.theme.PastelGreenIconCircle
import com.example.ui.theme.PastelGreenModeSelected
import com.example.ui.theme.PastelGreenOutlineVariant
import com.example.ui.theme.PastelGreenSurface
import com.example.ui.theme.PastelMintWhite
import com.example.ui.viewmodel.ReaderSessionUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun KitabReaderScreen(
    uiState: ReaderSessionUiState,
    onBack: () -> Unit,
    onEnsurePageLoaded: (Int) -> Unit,
    onVisiblePageChanged: (Int) -> Unit,
    onJumpToPage: (Int) -> Unit,
    onSelectLanguageMode: (ReaderLanguageMode) -> Unit,
    onTranslatePage: (Int) -> Unit,
    onClearTranslationFeedback: () -> Unit,
    onInBookSearchQueryChange: (String) -> Unit,
    onExecuteInBookSearch: () -> Unit,
    onToggleBookmark: (Int) -> Unit,
    onAskAiAboutPage: (TurathPageContent) -> Unit,
    onRetryLoadBook: () -> Unit = {}
) {
    val context = LocalContext.current
    var fontSizeSp by rememberSaveable { mutableFloatStateOf(21f) }
    var showTocSidebar by remember { mutableStateOf(false) }
    var showInBookSearch by remember { mutableStateOf(false) }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (uiState.currentPage - 1).coerceAtLeast(0)
    )

    // Jump LazyColumn when user taps slider, prev/next, TOC Bab, TOC Jilid, or search result
    LaunchedEffect(uiState.jumpRequestId) {
        if (uiState.jumpRequestId > 0) {
            val targetIdx = (uiState.jumpTargetPage - 1).coerceIn(0, (uiState.totalPages - 1).coerceAtLeast(0))
            listState.scrollToItem(targetIdx)
        }
    }

    // Track continuous scrolling to sync currentPage & active chapter
    LaunchedEffect(listState, uiState.totalPages) {
        snapshotFlow { listState.firstVisibleItemIndex + 1 }
            .distinctUntilChanged()
            .collect { visiblePage ->
                if (visiblePage in 1..uiState.totalPages) {
                    onVisiblePageChanged(visiblePage)
                }
            }
    }

    // Auto-clear subtle translation toast banner after 3.5s
    LaunchedEffect(uiState.translationFeedback) {
        if (uiState.translationFeedback != null) {
            delay(3500L)
            onClearTranslationFeedback()
        }
    }

    BackHandler(enabled = showTocSidebar || showInBookSearch) {
        when {
            showTocSidebar -> showTocSidebar = false
            showInBookSearch -> showInBookSearch = false
        }
    }

    val currentVolume = uiState.resolveCurrentVolumeNumber(uiState.currentPage)
    val totalVolumes = uiState.bookStructure?.volumes?.size?.coerceAtLeast(1) ?: 1
    val activeChapterTitle = uiState.resolveActiveChapterTitle(uiState.currentPage)
    val activeTocId = uiState.resolveActiveTocId(uiState.currentPage)
    val bookTitleDisplay = uiState.bookStructure?.titleArabic
        ?.ifBlank { uiState.bookStructure.titleMalay }
        ?: "Kitab #${uiState.bookId}"

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PastelMintWhite)
    ) {
        val isExpandedScreen = maxWidth >= 840.dp
        val drawerWidth = if (isExpandedScreen) 310.dp else (maxWidth * 0.84f).coerceAtMost(330.dp)

        Row(modifier = Modifier.fillMaxSize()) {
            // Docked side panel on Expanded screens
            if (isExpandedScreen && showTocSidebar) {
                TocSidebarDrawer(
                    tocTree = uiState.bookStructure?.tocTree.orEmpty(),
                    volumes = uiState.bookStructure?.volumes.orEmpty(),
                    currentPage = uiState.currentPage,
                    activeTocId = activeTocId,
                    onSelectPage = { page -> onJumpToPage(page) },
                    onClose = { showTocSidebar = false },
                    modifier = Modifier.width(drawerWidth)
                )
            }

            // Main Reader Column (Top Bar + Active Chapter Strip + Continuous Canvas + Bottom Dock)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                // 1. Minimal Pastel Green Top Bar matching screenshot
                Surface(
                    color = PastelGreenSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Back rounded button [←]
                            Surface(
                                onClick = onBack,
                                shape = RoundedCornerShape(12.dp),
                                color = PastelGreenIconCircle,
                                border = BorderStroke(0.8.dp, PastelGreenOutlineVariant),
                                modifier = Modifier
                                    .size(42.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("reader_back_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Kembali",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(22.dp)
                                    .background(PastelGreenOutlineVariant)
                            )

                            // Book Arabic Title
                            Text(
                                text = bookTitleDisplay,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            // Top Search Button [🔍]
                            Surface(
                                onClick = { showInBookSearch = !showInBookSearch },
                                shape = RoundedCornerShape(12.dp),
                                color = if (showInBookSearch) PastelGreenModeSelected else PastelGreenIconCircle,
                                border = BorderStroke(0.8.dp, PastelGreenOutlineVariant),
                                modifier = Modifier
                                    .size(42.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("reader_top_search_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = "Cari dalam kitab",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            // Top Daftar Isi Pill Button [≡ Daftar Isi]
                            Surface(
                                onClick = { showTocSidebar = !showTocSidebar },
                                shape = RoundedCornerShape(12.dp),
                                color = if (showTocSidebar) PastelGreenModeSelected else PastelGreenIconCircle,
                                border = BorderStroke(0.8.dp, PastelGreenOutlineVariant),
                                modifier = Modifier
                                    .height(42.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("reader_top_daftar_isi_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.toc_title),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                }
                            }
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = PastelGreenOutlineVariant)

                        // 2. Active Chapter Strip: "Bab Semasa: <heading>"  |  "1/1"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(PastelGreenSurface.copy(alpha = 0.92f))
                                .clickable { showTocSidebar = true }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                                .testTag("reader_current_chapter_strip"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Bab Semasa: ",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = PastelEmeraldPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Text(
                                    text = activeChapterTitle,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = if (activeChapterTitle.any { it in '\u0600'..'\u06FF' }) {
                                            AmiriFontFamily
                                        } else {
                                            MaterialTheme.typography.bodySmall.fontFamily
                                        },
                                        fontSize = if (activeChapterTitle.any { it in '\u0600'..'\u06FF' }) 15.sp else 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = if (totalVolumes > 1) {
                                    "Jil. $currentVolume/$totalVolumes · Hal. ${uiState.currentPage}/${uiState.totalPages}"
                                } else {
                                    "Jil. $currentVolume · Hal. ${uiState.currentPage}/${uiState.totalPages}"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = PastelGreenOutlineVariant)

                        // Honest banner if currently showing offline preview (unverified structure) with one-tap retry
                        AnimatedVisibility(
                            visible = !uiState.isLoadingStructure && uiState.bookStructure?.isRemoteVerified == false
                        ) {
                            Surface(
                                color = PastelGreenContainer.copy(alpha = 0.72f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Pratonton offline — sambungkan internet untuk muat jilid & bab penuh daripada tauthadis.ai.studio.",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = onRetryLoadBook,
                                        modifier = Modifier.testTag("reader_retry_load_book_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = null,
                                            tint = PastelEmeraldPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Muat Semula",
                                            color = PastelEmeraldPrimary,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        // Collapsible In-Book Search Panel
                        AnimatedVisibility(
                            visible = showInBookSearch,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            InBookSearchPanel(
                                query = uiState.inBookSearchQuery,
                                isSearching = uiState.isSearchingInBook,
                                results = uiState.inBookSearchResults,
                                onQueryChange = onInBookSearchQueryChange,
                                onSearch = onExecuteInBookSearch,
                                onSelectResultPage = { pg ->
                                    onJumpToPage(pg)
                                    showInBookSearch = false
                                },
                                onClose = { showInBookSearch = false }
                            )
                        }
                    }
                }

                // Subtle feedback toast banner when translation finishes or loads from cache
                AnimatedVisibility(visible = uiState.translationFeedback != null) {
                    Surface(
                        color = PastelGreenModeSelected,
                        border = BorderStroke(0.6.dp, PastelGreenOutlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.translationFeedback.orEmpty(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = PastelEmeraldPrimary
                            ),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }

                // 3. Continuous-Scroll Reading Canvas (LazyColumn across all pages 1..totalPages)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    if (uiState.isLoadingStructure && uiState.loadedPages.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = PastelEmeraldPrimary)
                                Text(
                                    text = "Memuat struktur & halaman kitab…",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxSize()
                                .testTag("reader_continuous_canvas"),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            items(
                                count = uiState.totalPages.coerceAtLeast(1),
                                key = { index -> index + 1 }
                            ) { index ->
                                val pageNum = index + 1
                                val pageContent = uiState.loadedPages[pageNum]
                                val isLoadingPage = pageNum in uiState.loadingPages
                                val cachedTranslation = uiState.translationsByPage[pageNum]
                                val translationSource = uiState.translationSourcesByPage[pageNum]
                                val isTranslatingPage = pageNum in uiState.translatingPages
                                val isBookmarked = pageNum in uiState.bookmarkedPages
                                val volForPage = uiState.resolveCurrentVolumeNumber(pageNum)

                                LaunchedEffect(pageNum) {
                                    onEnsurePageLoaded(pageNum)
                                }

                                ReaderPageBlock(
                                    pageNumber = pageNum,
                                    volumeNumber = volForPage,
                                    pageContent = pageContent,
                                    isLoading = isLoadingPage && pageContent == null,
                                    languageMode = uiState.languageMode,
                                    malayTranslation = cachedTranslation,
                                    translationSource = translationSource,
                                    isTranslating = isTranslatingPage,
                                    isBookmarked = isBookmarked,
                                    fontSizeSp = fontSizeSp,
                                    onDecreaseFont = { fontSizeSp = (fontSizeSp - 2f).coerceAtLeast(15f) },
                                    onIncreaseFont = { fontSizeSp = (fontSizeSp + 2f).coerceAtMost(30f) },
                                    onTranslateThisPage = { onTranslatePage(pageNum) },
                                    onToggleBookmark = { onToggleBookmark(pageNum) },
                                    onAskAi = {
                                        if (pageContent != null) onAskAiAboutPage(pageContent)
                                    },
                                    onOpenTurathWeb = {
                                        val webBookId = uiState.bookStructure?.resolvedBookId ?: uiState.bookId
                                        val url = "https://tauthadis.ai.studio/book/$webBookId/$pageNum"
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                )
                            }
                        }
                    }
                }

                // 4. Bottom 3-Row Reader Dock matching screenshot
                ReaderBottomDock(
                    currentPage = uiState.currentPage,
                    totalPages = uiState.totalPages.coerceAtLeast(1),
                    currentVolume = currentVolume,
                    languageMode = uiState.languageMode,
                    isTranslatingCurrent = uiState.currentPage in uiState.translatingPages,
                    onJumpToPage = onJumpToPage,
                    onSelectLanguageMode = onSelectLanguageMode,
                    onTranslateCurrentPage = { onTranslatePage(uiState.currentPage) },
                    onToggleSearch = { showInBookSearch = !showInBookSearch },
                    onToggleDaftarIsi = { showTocSidebar = !showTocSidebar }
                )
            }
        }

        // Slide-in Overlay Collapsible TOC Sidebar on Compact & Medium screens
        if (!isExpandedScreen) {
            AnimatedVisibility(
                visible = showTocSidebar,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showTocSidebar = false }
                )
            }

            AnimatedVisibility(
                visible = showTocSidebar,
                enter = slideInHorizontally(initialOffsetX = { it }),
                exit = slideOutHorizontally(targetOffsetX = { it }),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(drawerWidth)
                    .fillMaxHeight()
            ) {
                TocSidebarDrawer(
                    tocTree = uiState.bookStructure?.tocTree.orEmpty(),
                    volumes = uiState.bookStructure?.volumes.orEmpty(),
                    currentPage = uiState.currentPage,
                    activeTocId = activeTocId,
                    onSelectPage = { page ->
                        onJumpToPage(page)
                        showTocSidebar = false
                    },
                    onClose = { showTocSidebar = false },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun ReaderPageBlock(
    pageNumber: Int,
    volumeNumber: Int,
    pageContent: TurathPageContent?,
    isLoading: Boolean,
    languageMode: ReaderLanguageMode,
    malayTranslation: String?,
    translationSource: String?,
    isTranslating: Boolean,
    isBookmarked: Boolean,
    fontSizeSp: Float,
    onDecreaseFont: () -> Unit,
    onIncreaseFont: () -> Unit,
    onTranslateThisPage: () -> Unit,
    onToggleBookmark: () -> Unit,
    onAskAi: () -> Unit,
    onOpenTurathWeb: () -> Unit
) {
    var overflowExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reader_page_block_$pageNumber"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Page Header Divider matching screenshot: ──── 1/1 · Terjemahan ────  •••
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                thickness = 0.8.dp,
                color = PastelGreenOutlineVariant
            )
            Text(
                text = "$volumeNumber/$pageNumber",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = "·",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
            Text(
                text = if (!malayTranslation.isNullOrBlank()) "Terjemahan ✓" else "Terjemahan",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = PastelEmeraldPrimary,
                    fontWeight = FontWeight.Medium
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onTranslateThisPage)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                thickness = 0.8.dp,
                color = PastelGreenOutlineVariant
            )

            Box {
                IconButton(
                    onClick = { overflowExpanded = true },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("page_overflow_$pageNumber")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreHoriz,
                        contentDescription = "Pilihan halaman $pageNumber",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                DropdownMenu(
                    expanded = overflowExpanded,
                    onDismissRequest = { overflowExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Besarkan Huruf (A+)") },
                        leadingIcon = { Icon(Icons.Filled.TextIncrease, contentDescription = null) },
                        onClick = {
                            overflowExpanded = false
                            onIncreaseFont()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Kecilkan Huruf (A-)") },
                        leadingIcon = { Icon(Icons.Filled.TextDecrease, contentDescription = null) },
                        onClick = {
                            overflowExpanded = false
                            onDecreaseFont()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isBookmarked) "Padam Penanda" else "Simpan Penanda") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = null
                            )
                        },
                        onClick = {
                            overflowExpanded = false
                            onToggleBookmark()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Tanya TautHadisAi") },
                        leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                        onClick = {
                            overflowExpanded = false
                            onAskAi()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Buka di tauthadis.ai.studio") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null) },
                        onClick = {
                            overflowExpanded = false
                            onOpenTurathWeb()
                        }
                    )
                }
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = PastelEmeraldPrimary,
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp
                )
            }
        } else {
            val arabicBody = pageContent?.text.orEmpty()

            // Arabic Section (shown in ARAB_ONLY and BILINGUAL)
            if (languageMode == ReaderLanguageMode.ARAB_ONLY || languageMode == ReaderLanguageMode.BILINGUAL) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = arabicBody,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = AmiriFontFamily,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.85f).sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        textAlign = TextAlign.Right,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                    )
                }
            }

            // Malay Translation Section (shown in MALAY_ONLY, or in BILINGUAL strictly when verified translation exists or is actively fetching)
            if (languageMode == ReaderLanguageMode.MALAY_ONLY ||
                (languageMode == ReaderLanguageMode.BILINGUAL && (isTranslating || !malayTranslation.isNullOrBlank()))
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PastelGreenSurface,
                    border = BorderStroke(0.8.dp, PastelGreenOutlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Terjemahan Bahasa Melayu",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = PastelEmeraldPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                if (!translationSource.isNullOrBlank() && !malayTranslation.isNullOrBlank()) {
                                    Text(
                                        text = translationSource,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (isTranslating) {
                                CircularProgressIndicator(
                                    color = PastelEmeraldPrimary,
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }

                        when {
                            isTranslating -> {
                                Text(
                                    text = "Menyemak terjemahan Bahasa Melayu rasmi bagi halaman $pageNumber…",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                            !malayTranslation.isNullOrBlank() -> {
                                SmartMalayTranslationBody(
                                    text = malayTranslation,
                                    bodyFontSizeSp = (fontSizeSp - 5f).coerceIn(13f, 20f)
                                )
                            }
                            else -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Tiada terjemahan Bahasa Melayu rasmi bagi halaman $pageNumber (diabaikan tanpa rekaan).",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = onTranslateThisPage) {
                                        Text("Semak Terjemahan")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartMalayTranslationBody(
    text: String,
    bodyFontSizeSp: Float
) {
    val lines = remember(text) { text.lines() }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        lines.forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) {
                Spacer(modifier = Modifier.height(3.dp))
            } else {
                val isSectionHeader = line.startsWith("Bab:") ||
                    line.startsWith("Surah ") ||
                    line.startsWith("Hadis #") ||
                    (line.startsWith("Hadis ") && line.length < 48)
                val isMetaLine = line.startsWith("Darjat:") || line.startsWith("Rujukan:")

                when {
                    isSectionHeader -> {
                        Text(
                            text = line,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = (bodyFontSizeSp + 0.5f).sp,
                                lineHeight = (bodyFontSizeSp * 1.45f).sp,
                                color = PastelEmeraldPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    isMetaLine -> {
                        Text(
                            text = line,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = (bodyFontSizeSp - 1.5f).coerceAtLeast(11.5f).sp,
                                lineHeight = (bodyFontSizeSp * 1.35f).sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                    else -> {
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = bodyFontSizeSp.sp,
                                lineHeight = (bodyFontSizeSp * 1.6f).sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderBottomDock(
    currentPage: Int,
    totalPages: Int,
    currentVolume: Int,
    languageMode: ReaderLanguageMode,
    isTranslatingCurrent: Boolean,
    onJumpToPage: (Int) -> Unit,
    onSelectLanguageMode: (ReaderLanguageMode) -> Unit,
    onTranslateCurrentPage: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleDaftarIsi: () -> Unit
) {
    var sliderDraft by remember(currentPage) { mutableFloatStateOf(currentPage.toFloat()) }
    val safeMax = totalPages.coerceAtLeast(1)

    Surface(
        color = PastelGreenSurface,
        border = BorderStroke(0.8.dp, PastelGreenOutlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Row 1: <  [====●========]  >   1/1 (1/72)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = { onJumpToPage((currentPage - 1).coerceAtLeast(1)) },
                    enabled = currentPage > 1,
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("reader_prev_page")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.NavigateBefore,
                        contentDescription = "Halaman sebelumnya",
                        tint = if (currentPage > 1) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }

                Slider(
                    value = sliderDraft.coerceIn(1f, safeMax.toFloat()),
                    onValueChange = { sliderDraft = it },
                    onValueChangeFinished = {
                        onJumpToPage(sliderDraft.toInt().coerceIn(1, safeMax))
                    },
                    valueRange = 1f..safeMax.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = PastelEmeraldPrimary,
                        activeTrackColor = PastelEmeraldPrimary,
                        inactiveTrackColor = PastelGreenContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reader_page_slider")
                )

                IconButton(
                    onClick = { onJumpToPage((currentPage + 1).coerceAtMost(safeMax)) },
                    enabled = currentPage < safeMax,
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("reader_next_page")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                        contentDescription = "Halaman seterusnya",
                        tint = if (currentPage < safeMax) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }

                Text(
                    text = "$currentVolume/$currentPage ($currentPage/$safeMax)",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }

            // Row 2: 3-Segment Language Mode Switcher (Arab Sahaja | Melayu Sahaja | Dwi-bahasa)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PastelGreenIconCircle,
                border = BorderStroke(0.8.dp, PastelGreenOutlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ReaderLanguageMode.entries.forEach { mode ->
                        val selected = languageMode == mode
                        Surface(
                            onClick = { onSelectLanguageMode(mode) },
                            shape = RoundedCornerShape(11.dp),
                            color = if (selected) PastelEmeraldPrimary else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .testTag("reader_lang_${mode.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Row 3: [↻ Terjemah Halaman Semasa]  [🔍]  [≡]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onTranslateCurrentPage,
                    enabled = !isTranslatingCurrent,
                    shape = RoundedCornerShape(14.dp),
                    color = PastelEmeraldPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reader_translate_current_page_button")
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isTranslatingCurrent) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isTranslatingCurrent) {
                                "Menterjemah Halaman…"
                            } else {
                                stringResource(R.string.translate_current_page)
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = onToggleSearch,
                    shape = RoundedCornerShape(14.dp),
                    color = PastelGreenIconCircle,
                    border = BorderStroke(0.8.dp, PastelGreenOutlineVariant),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("reader_bottom_search_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Cari dalam kitab",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Surface(
                    onClick = onToggleDaftarIsi,
                    shape = RoundedCornerShape(14.dp),
                    color = PastelGreenIconCircle,
                    border = BorderStroke(0.8.dp, PastelGreenOutlineVariant),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("reader_bottom_daftar_isi_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                            contentDescription = "Buka Daftar Isi",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InBookSearchPanel(
    query: String,
    isSearching: Boolean,
    results: List<com.example.ui.model.TurathCitation>,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelectResultPage: (Int) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PastelMintWhite)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text("Cari teks dalam kitab ini…") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Kosongkan")
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = PastelGreenSurface,
                    unfocusedContainerColor = PastelGreenSurface,
                    focusedBorderColor = PastelEmeraldPrimary,
                    unfocusedBorderColor = PastelGreenOutlineVariant
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("in_book_search_input")
            )
            Surface(
                onClick = onSearch,
                shape = RoundedCornerShape(12.dp),
                color = PastelEmeraldPrimary,
                modifier = Modifier
                    .height(50.dp)
                    .testTag("in_book_search_submit")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 14.dp)
                ) {
                    Text(
                        text = "Cari",
                        style = MaterialTheme.typography.labelLarge.copy(color = Color.White)
                    )
                }
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Tutup carian kitab")
            }
        }

        if (isSearching) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                CircularProgressIndicator(
                    color = PastelEmeraldPrimary,
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    text = "Mencari dalam kitab…",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        } else if (results.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                results.take(5).forEach { hit ->
                    Surface(
                        onClick = { onSelectResultPage(hit.pageNumber) },
                        shape = RoundedCornerShape(10.dp),
                        color = PastelGreenSurface,
                        border = BorderStroke(0.6.dp, PastelGreenOutlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = hit.arabicExcerpt.take(90),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 14.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Text(
                                text = "Hal. ${hit.pageNumber}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = PastelEmeraldPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(thickness = 0.8.dp, color = PastelGreenOutlineVariant)
    }
}
