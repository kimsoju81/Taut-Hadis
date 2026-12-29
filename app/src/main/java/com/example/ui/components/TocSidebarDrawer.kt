package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.model.KitabTocItem
import com.example.ui.model.KitabVolumeInfo
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.PastelEmeraldPrimary
import com.example.ui.theme.PastelGreenModeSelected
import com.example.ui.theme.PastelGreenOutlineVariant
import com.example.ui.theme.PastelGreenSurface
import com.example.ui.theme.PastelMintWhite

private enum class TocBottomTab {
    BAB,
    JILID
}

/**
 * Minimalist Collapsible TOC Sidebar Drawer ("Daftar Isi"):
 * 1. Top Search Header: compact search input ("Cari tajuk..."), clear (X) icon when typing, close sidebar button.
 *    ZERO share buttons and ZERO hyperlink buttons anywhere in this sidebar.
 * 2. Tab "Bab": hierarchical flat minimalist tree with chevron accordion, muted page numbers, active chapter highlight.
 * 3. Tab "Jilid": clean list of volumes with page ranges.
 * 4. Bottom Tab Bar: EXACTLY TWO (2) tab buttons ONLY — "Bab" and "Jilid".
 * 5. Consistent pastel green Material 3 design with hairline dividers.
 */
@Composable
fun TocSidebarDrawer(
    tocTree: List<KitabTocItem>,
    volumes: List<KitabVolumeInfo>,
    currentPage: Int,
    activeTocId: String?,
    onSelectPage: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf(TocBottomTab.BAB) }
    val expandedNodeIds = remember { mutableStateMapOf<String, Boolean>() }

    val filteredToc = remember(tocTree, searchQuery) {
        if (searchQuery.isBlank()) {
            tocTree
        } else {
            filterTocTree(tocTree, searchQuery.trim().lowercase())
        }
    }

    val filteredVolumes = remember(volumes, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) {
            volumes
        } else {
            volumes.filter {
                it.label.lowercase().contains(q) ||
                    "${it.startPage}".contains(q) ||
                    "${it.endPage}".contains(q)
            }
        }
    }

    Surface(
        color = PastelMintWhite,
        border = BorderStroke(0.8.dp, PastelGreenOutlineVariant),
        modifier = modifier
            .fillMaxHeight()
            .testTag("toc_sidebar_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 1. Top Search Header (Search input "Cari tajuk..." + Clear X + Close sidebar button)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PastelGreenSurface)
                    .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PastelMintWhite,
                    border = BorderStroke(0.8.dp, PastelGreenOutlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.toc_search_hint),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(PastelEmeraldPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("toc_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("toc_search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Kosongkan carian",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("toc_close_sidebar_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Tutup panel Daftar Isi",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider(thickness = 0.8.dp, color = PastelGreenOutlineVariant)

            // 2 & 3. Content Area ("Bab" hierarchical tree OR "Jilid" list)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeTab) {
                    TocBottomTab.BAB -> {
                        if (filteredToc.isEmpty()) {
                            EmptyTocPlaceholder(
                                message = if (searchQuery.isNotBlank()) {
                                    "Tiada tajuk ditemui untuk \"$searchQuery\"."
                                } else {
                                    "Tiada senarai bab untuk kitab ini."
                                }
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("toc_bab_list"),
                                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                items(filteredToc, key = { it.id }) { rootItem ->
                                    TocTreeNode(
                                        item = rootItem,
                                        depth = 0,
                                        activeTocId = activeTocId,
                                        forceExpandAll = searchQuery.isNotBlank(),
                                        expandedNodeIds = expandedNodeIds,
                                        onToggleExpand = { id ->
                                            val current = expandedNodeIds[id] ?: false
                                            expandedNodeIds[id] = !current
                                        },
                                        onSelectPage = onSelectPage
                                    )
                                }
                            }
                        }
                    }

                    TocBottomTab.JILID -> {
                        if (filteredVolumes.isEmpty()) {
                            EmptyTocPlaceholder(
                                message = "Tiada jilid sepadan ditemui."
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("toc_jilid_list"),
                                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(filteredVolumes, key = { it.volumeNumber }) { vol ->
                                    val isActiveVol = currentPage in vol.startPage..vol.endPage
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (isActiveVol) PastelGreenModeSelected else Color.Transparent
                                            )
                                            .clickable { onSelectPage(vol.startPage) }
                                            .padding(horizontal = 12.dp, vertical = 12.dp)
                                            .testTag("toc_jilid_item_${vol.volumeNumber}"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = vol.label,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (isActiveVol) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (isActiveVol) PastelEmeraldPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                        )
                                        Text(
                                            text = "Hal. ${vol.startPage} – ${vol.endPage}",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = if (isActiveVol) {
                                                    PastelEmeraldPrimary.copy(alpha = 0.85f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                                }
                                            )
                                        )
                                    }
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = PastelGreenOutlineVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.8.dp, color = PastelGreenOutlineVariant)

            // 4. Minimalist Bottom Tab Bar: STRICTLY TWO (2) TABS ONLY — "Bab" and "Jilid"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PastelGreenSurface)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TocBottomTabButton(
                    label = stringResource(R.string.toc_tab_bab),
                    icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                    selected = activeTab == TocBottomTab.BAB,
                    onClick = { activeTab = TocBottomTab.BAB },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("toc_bottom_tab_bab")
                )
                TocBottomTabButton(
                    label = stringResource(R.string.toc_tab_jilid),
                    icon = Icons.Filled.Layers,
                    selected = activeTab == TocBottomTab.JILID,
                    onClick = { activeTab = TocBottomTab.JILID },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("toc_bottom_tab_jilid")
                )
            }
        }
    }
}

@Composable
private fun TocBottomTabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) PastelEmeraldPrimary else Color.Transparent,
        border = if (selected) null else BorderStroke(0.8.dp, PastelGreenOutlineVariant),
        modifier = modifier
            .height(44.dp)
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                )
            )
        }
    }
}

@Composable
private fun TocTreeNode(
    item: KitabTocItem,
    depth: Int,
    activeTocId: String?,
    forceExpandAll: Boolean,
    expandedNodeIds: Map<String, Boolean>,
    onToggleExpand: (String) -> Unit,
    onSelectPage: (Int) -> Unit
) {
    val hasChildren = item.children.isNotEmpty()
    val isExpanded = forceExpandAll || (expandedNodeIds[item.id] ?: (depth == 0))
    val isActive = item.id == activeTocId
    val isArabicTitle = item.title.any { ch -> ch in '\u0600'..'\u06FF' }
    val indentDp = (depth * 14).dp

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(if (isActive) PastelGreenModeSelected else Color.Transparent)
                .clickable { onSelectPage(item.pageNumber) }
                .padding(start = 6.dp + indentDp, end = 10.dp, top = 8.dp, bottom = 8.dp)
                .testTag("toc_node_${item.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasChildren) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onToggleExpand(item.id) }
                        .testTag("toc_expand_${item.id}")
                ) {
                    Icon(
                        imageVector = if (isExpanded) {
                            Icons.Filled.KeyboardArrowDown
                        } else {
                            Icons.AutoMirrored.Filled.KeyboardArrowRight
                        },
                        contentDescription = if (isExpanded) "Kuncupkan bab" else "Kembangkan bab",
                        tint = if (isActive) PastelEmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(24.dp))
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = if (isArabicTitle) AmiriFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
                    fontSize = if (isArabicTitle) 15.sp else 13.5.sp,
                    lineHeight = if (isArabicTitle) 21.sp else 19.sp,
                    fontWeight = when {
                        isActive -> FontWeight.SemiBold
                        depth == 0 -> FontWeight.Medium
                        else -> FontWeight.Normal
                    },
                    color = if (isActive) PastelEmeraldPrimary else MaterialTheme.colorScheme.onSurface
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )

            Text(
                text = "${item.pageNumber}",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (isActive) {
                        PastelEmeraldPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    },
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                )
            )
        }

        if (hasChildren) {
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    item.children.forEach { child ->
                        TocTreeNode(
                            item = child,
                            depth = (depth + 1).coerceAtMost(4),
                            activeTocId = activeTocId,
                            forceExpandAll = forceExpandAll,
                            expandedNodeIds = expandedNodeIds,
                            onToggleExpand = onToggleExpand,
                            onSelectPage = onSelectPage
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyTocPlaceholder(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
    }
}

private fun filterTocTree(items: List<KitabTocItem>, queryLower: String): List<KitabTocItem> {
    val result = mutableListOf<KitabTocItem>()
    for (item in items) {
        val matchedChildren = filterTocTree(item.children, queryLower)
        val selfMatches = item.title.lowercase().contains(queryLower) ||
            item.pageNumber.toString().contains(queryLower)
        if (selfMatches || matchedChildren.isNotEmpty()) {
            result.add(item.copy(children = matchedChildren))
        }
    }
    return result
}
