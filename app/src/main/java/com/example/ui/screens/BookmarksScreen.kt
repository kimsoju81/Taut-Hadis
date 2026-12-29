package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.LiveStatsBanner
import com.example.ui.model.CatalogKitabItem
import com.example.ui.model.KitabModuleCategory
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.ArabicCompactTextStyle
import com.example.ui.theme.PastelEmeraldPrimary
import com.example.ui.theme.PastelGreenContainer
import com.example.ui.theme.PastelGreenOutlineVariant
import com.example.ui.theme.PastelGreenSurface
import com.example.ui.theme.PastelMintWhite
import com.example.ui.viewmodel.BacaanSubTab
import com.example.ui.viewmodel.BookmarksUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(
    uiState: BookmarksUiState,
    onOpenMenuDrawer: () -> Unit,
    onSelectSubTab: (BacaanSubTab) -> Unit,
    onShelfSearchChange: (String) -> Unit,
    onSelectModule: (KitabModuleCategory?) -> Unit,
    onOpenReader: (Int, Int) -> Unit,
    onRemoveBookmark: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            ),
            navigationIcon = {
                IconButton(
                    onClick = onOpenMenuDrawer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("bacaan_menu_drawer_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = "Buka menu kategori kitab"
                    )
                }
            },
            title = {
                Column {
                    Text(
                        text = uiState.selectedModule?.title ?: stringResource(R.string.nav_bookmarks),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = if (uiState.selectedModule != null) {
                            "${uiState.shelfKitab.size} Kitab dalam kategori ini · Tekan untuk terus membaca"
                        } else {
                            "Rak ${uiState.totalKitabCount} Kitab Muktabar · Tekan untuk terus membaca"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        )

        // Sub-tab segmented switcher: Rak Buku vs Penanda Buku
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = PastelGreenContainer.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, PastelGreenOutlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BacaanSubTab.entries.forEach { tab ->
                    val selected = uiState.activeSubTab == tab
                    val countSuffix = when (tab) {
                        BacaanSubTab.RAK_BUKU -> " (${uiState.shelfKitab.size})"
                        BacaanSubTab.PENANDA -> " (${uiState.bookmarks.size})"
                    }
                    Surface(
                        onClick = { onSelectSubTab(tab) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) PastelEmeraldPrimary else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("bacaan_subtab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (tab == BacaanSubTab.RAK_BUKU) {
                                    Icons.Filled.AutoStories
                                } else {
                                    Icons.Filled.Bookmark
                                },
                                contentDescription = null,
                                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${tab.label}$countSuffix",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when (uiState.activeSubTab) {
            BacaanSubTab.RAK_BUKU -> {
                BookshelfContent(
                    uiState = uiState,
                    onShelfSearchChange = onShelfSearchChange,
                    onSelectModule = onSelectModule,
                    onOpenReader = onOpenReader,
                    modifier = Modifier.weight(1f)
                )
            }

            BacaanSubTab.PENANDA -> {
                SavedBookmarksContent(
                    uiState = uiState,
                    onOpenReader = onOpenReader,
                    onRemoveBookmark = onRemoveBookmark,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BookshelfContent(
    uiState: BookmarksUiState,
    onShelfSearchChange: (String) -> Unit,
    onSelectModule: (KitabModuleCategory?) -> Unit,
    onOpenReader: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isLandscape = maxWidth >= maxHeight
        val columns = if (isLandscape) 5 else 3
        val shelfRows = remember(uiState.shelfKitab, columns) {
            uiState.shelfKitab.chunked(columns)
        }

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 1200.dp)
                .fillMaxSize()
                .testTag("bacaan_bookshelf_list"),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "stats_banner") {
                LiveStatsBanner(
                    cachedKitabCount = uiState.cachedKitabCount,
                    cachedEntryCount = uiState.cachedEntryCount
                )
            }

            item(key = "shelf_search") {
                OutlinedTextField(
                    value = uiState.shelfSearchQuery,
                    onValueChange = onShelfSearchChange,
                    singleLine = true,
                    placeholder = { Text("Cari kitab di rak (tajuk, Arab, pengarang)…") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Cari kitab",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (uiState.shelfSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onShelfSearchChange("") },
                                modifier = Modifier.testTag("clear_shelf_search")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Kosongkan carian"
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = PastelMintWhite,
                        unfocusedContainerColor = PastelMintWhite,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = PastelGreenOutlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shelf_search_input")
                )
            }

            item(key = "module_filter_row") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item(key = "mod_all") {
                        FilterChip(
                            selected = uiState.selectedModule == null,
                            onClick = { onSelectModule(null) },
                            label = { Text("Semua (${uiState.totalKitabCount})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PastelEmeraldPrimary,
                                selectedLabelColor = Color.White,
                                containerColor = PastelMintWhite
                            ),
                            modifier = Modifier.testTag("shelf_filter_all")
                        )
                    }
                    items(KitabModuleCategory.entries, key = { it.id }) { mod ->
                        FilterChip(
                            selected = uiState.selectedModule == mod,
                            onClick = {
                                onSelectModule(if (uiState.selectedModule == mod) null else mod)
                            },
                            label = { Text("${mod.title} (${mod.declaredKitabCount})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PastelEmeraldPrimary,
                                selectedLabelColor = Color.White,
                                containerColor = PastelMintWhite
                            ),
                            modifier = Modifier.testTag("shelf_filter_${mod.id}")
                        )
                    }
                }
            }

            if (shelfRows.isEmpty()) {
                item(key = "shelf_empty") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = PastelMintWhite,
                        border = BorderStroke(1.dp, PastelGreenOutlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Tiada kitab sepadan ditemui di rak.",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Cuba kata kunci lain atau pilih kategori Semua Kitab.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = shelfRows,
                    key = { rowIdx, rowItems -> "shelf_row_${rowIdx}_${rowItems.first().localId}" }
                ) { rowIdx, rowItems ->
                    BookshelfRow(
                        rowIndex = rowIdx,
                        books = rowItems,
                        columns = columns,
                        onOpenBook = { kitab -> onOpenReader(kitab.turathBookIdHint, 1) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BookshelfRow(
    rowIndex: Int,
    books: List<CatalogKitabItem>,
    columns: Int,
    onOpenBook: (CatalogKitabItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(if (columns >= 5) 8.dp else 9.dp)
        ) {
            books.forEachIndexed { idx, kitab ->
                KitabShelfCoverCard(
                    kitab = kitab,
                    paletteIndex = (rowIndex * columns + idx),
                    isCompactGrid = columns >= 5,
                    onClick = { onOpenBook(kitab) },
                    modifier = Modifier.weight(1f)
                )
            }
            repeat(columns - books.size) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }

        // Tactile pastel-sage wooden shelf plank below each row
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFC3DCCA),
                            Color(0xFFA7C9B2)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                .background(Color(0xFF8FB89D).copy(alpha = 0.55f))
        )
    }
}

private data class BookCoverPalette(
    val coverTop: Color,
    val coverBottom: Color,
    val spineColor: Color,
    val accentGold: Color,
    val titleColor: Color,
    val subtitleColor: Color
)

private val CLASSICAL_COVER_PALETTES = listOf(
    BookCoverPalette(
        coverTop = Color(0xFF285941),
        coverBottom = Color(0xFF1D4331),
        spineColor = Color(0xFF153425),
        accentGold = Color(0xFFE7D39F),
        titleColor = Color(0xFFFAFDFA),
        subtitleColor = Color(0xFFD5E9DC)
    ),
    BookCoverPalette(
        coverTop = Color(0xFF346B52),
        coverBottom = Color(0xFF26523E),
        spineColor = Color(0xFF1C3F2F),
        accentGold = Color(0xFFEBD9AA),
        titleColor = Color(0xFFFAFDFA),
        subtitleColor = Color(0xFFD8ECDF)
    ),
    BookCoverPalette(
        coverTop = Color(0xFF3E6F5E),
        coverBottom = Color(0xFF2B5346),
        spineColor = Color(0xFF1F3E34),
        accentGold = Color(0xFFF0DFB4),
        titleColor = Color(0xFFFAFDFA),
        subtitleColor = Color(0xFFD8EFE8)
    ),
    BookCoverPalette(
        coverTop = Color(0xFF4A6E4E),
        coverBottom = Color(0xFF37553B),
        spineColor = Color(0xFF28402B),
        accentGold = Color(0xFFECDBAC),
        titleColor = Color(0xFFFAFDFA),
        subtitleColor = Color(0xFFDDEBD8)
    ),
    BookCoverPalette(
        coverTop = Color(0xFF24524A),
        coverBottom = Color(0xFF1A3D37),
        spineColor = Color(0xFF122C28),
        accentGold = Color(0xFFE9D49C),
        titleColor = Color(0xFFFAFDFA),
        subtitleColor = Color(0xFFD1EAE5)
    )
)

@Composable
private fun KitabShelfCoverCard(
    kitab: CatalogKitabItem,
    paletteIndex: Int,
    isCompactGrid: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = CLASSICAL_COVER_PALETTES[paletteIndex % CLASSICAL_COVER_PALETTES.size]
    val cardHeight = if (isCompactGrid) 152.dp else 160.dp
    val spineWidth = if (isCompactGrid) 7.dp else 8.dp
    val innerPadH = if (isCompactGrid) 6.dp else 7.dp
    val innerPadV = if (isCompactGrid) 7.dp else 8.dp

    Surface(
        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 10.dp, bottomStart = 3.dp, bottomEnd = 5.dp),
        shadowElevation = 2.dp,
        border = BorderStroke(0.8.dp, palette.accentGold.copy(alpha = 0.45f)),
        modifier = modifier
            .height(cardHeight)
            .clickable(onClick = onClick)
            .testTag("shelf_book_${kitab.localId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(palette.coverTop, palette.coverBottom)
                    )
                )
        ) {
            // Left classical book spine band
            Box(
                modifier = Modifier
                    .width(spineWidth)
                    .fillMaxHeight()
                    .background(palette.spineColor)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(palette.accentGold.copy(alpha = 0.45f))
                )
            }

            // Cover face
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = innerPadH, vertical = innerPadV),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top category pill & hairline ornamental frame
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = kitab.module.title,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = palette.accentGold,
                                fontSize = if (isCompactGrid) 8.5.sp else 9.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                        )
                    }
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = palette.accentGold.copy(alpha = 0.4f)
                    )
                }

                // Arabic Title (Amiri) + Malay Title
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = kitab.titleArabic,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = AmiriFontFamily,
                                color = palette.titleColor,
                                fontSize = if (isCompactGrid) 13.sp else 14.sp,
                                lineHeight = if (isCompactGrid) 17.sp else 18.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Right,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text(
                        text = kitab.titleMalay,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = palette.subtitleColor,
                            fontSize = if (isCompactGrid) 10.sp else 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 13.5.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Bottom author & golden hairline
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = palette.accentGold.copy(alpha = 0.35f)
                    )
                    Text(
                        text = kitab.author,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.accentGold.copy(alpha = 0.92f),
                            fontSize = 8.5.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedBookmarksContent(
    uiState: BookmarksUiState,
    onOpenReader: (Int, Int) -> Unit,
    onRemoveBookmark: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val bookmarks = uiState.bookmarks
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (bookmarks.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_kitab_empty),
                            contentDescription = "Belum ada penanda buku tersimpan",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(164.dp)
                                .clip(RoundedCornerShape(24.dp))
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Belum Ada Penanda Buku",
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Ketuk ikon simpan pada halaman kitab atau kad dalil untuk menyimpan petikan penting di sini.",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(bookmarks, key = { it.id }) { item ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = PastelGreenSurface,
                        border = BorderStroke(1.dp, PastelGreenOutlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bookmark_card_${item.id}")
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.bookTitle,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = AmiriFontFamily,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                    if (item.authorName.isNotBlank()) {
                                        Text(
                                            text = item.authorName,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    val vol = if (item.volume.isNotBlank()) "Juz ${item.volume} • " else ""
                                    Text(
                                        text = "${vol}Hal. ${item.pageNumber}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        ),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (item.arabicExcerpt.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = PastelMintWhite,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = item.arabicExcerpt,
                                            style = ArabicCompactTextStyle,
                                            textAlign = TextAlign.Right,
                                            maxLines = 5,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = { onOpenReader(item.bookId, item.pageNumber) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.read_kitab))
                                }

                                IconButton(
                                    onClick = { onRemoveBookmark(item.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("delete_bookmark_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Padam penanda",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
