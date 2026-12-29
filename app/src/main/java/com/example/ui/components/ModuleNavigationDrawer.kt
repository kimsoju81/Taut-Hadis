package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.model.KitabModuleCategory
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.Forest800
import com.example.ui.theme.Forest900
import com.example.ui.theme.PastelEmeraldPrimary
import com.example.ui.theme.PastelGreenOutlineVariant
import com.example.ui.theme.PastelMintWhite

private data class DrawerCategoryEntry(
    val category: KitabModuleCategory,
    val displayLabel: String,
    val icon: ImageVector
)

private val SIDEBAR_CATEGORIES = listOf(
    DrawerCategoryEntry(KitabModuleCategory.KITAB_HADIS, "Kitab Hadis", Icons.AutoMirrored.Outlined.MenuBook),
    DrawerCategoryEntry(KitabModuleCategory.AL_QURAN, "Al-Quran", Icons.Outlined.AutoStories),
    DrawerCategoryEntry(KitabModuleCategory.PERAWI_RIJAL, "Perawi", Icons.Outlined.Groups),
    DrawerCategoryEntry(KitabModuleCategory.TAFSIR_AL_QURAN, "Tafsir Al-Quran", Icons.Outlined.Book),
    DrawerCategoryEntry(KitabModuleCategory.ASBAB_AL_NUZUL, "Asbab Al-Nuzul", Icons.AutoMirrored.Outlined.Article),
    DrawerCategoryEntry(KitabModuleCategory.TAUHID, "Tauhid", Icons.Outlined.Explore),
    DrawerCategoryEntry(KitabModuleCategory.MAZHAB_FIQAH, "Mazhab", Icons.Outlined.Balance),
    DrawerCategoryEntry(KitabModuleCategory.DARJAT_HADIS, "Darjat Hadis", Icons.Outlined.VerifiedUser),
    DrawerCategoryEntry(KitabModuleCategory.SIRAH_NABAWIYYAH, "Sirah", Icons.AutoMirrored.Outlined.MenuBook),
    DrawerCategoryEntry(KitabModuleCategory.HADIS_DAIF_MAUDU, "Hadis Daif", Icons.Outlined.GppMaybe)
)

private val ActivePillGreen = Color(0xFF47815F)
private val UnselectedPillBorder = Color(0xFFC2DACB)
private val UnselectedIconGreen = Color(0xFF3E7A58)

/**
 * Left Navigation Sidebar Drawer ("BACALAH KITAB") with direct access to Menu Utama,
 * all 10 classical Islamic book categories (opening directly into the Bacaan bookshelf for reading),
 * and Tetapan.
 */
@Composable
fun ModuleNavigationDrawerSheet(
    currentRoute: String?,
    selectedCategory: KitabModuleCategory?,
    onNavigate: (String) -> Unit,
    onSelectCategory: (KitabModuleCategory) -> Unit,
    onClose: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = PastelMintWhite,
        drawerShape = RoundedCornerShape(topEnd = 0.dp, bottomEnd = 0.dp),
        modifier = Modifier
            .width(292.dp)
            .testTag("left_module_sidebar_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Header: Arabic Selawat calligraphy on left + Close X button on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "لو كان بيننا الحبيب",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            lineHeight = 28.sp,
                            color = Forest900
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "اللهم صل على محمد وآل محمد",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = AmiriFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = Forest800.copy(alpha = 0.85f)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("drawer_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Tutup menu sisi",
                        tint = Forest900
                    )
                }
            }

            HorizontalDivider(thickness = 0.8.dp, color = PastelGreenOutlineVariant)

            // Scrollable Category List ("BACALAH KITAB")
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "section_header") {
                    Text(
                        text = "BACALAH KITAB",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = PastelEmeraldPrimary
                        ),
                        modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
                    )
                }

                // Menu Utama
                item(key = "menu_utama") {
                    SidebarCategoryPill(
                        label = "Menu Utama",
                        icon = Icons.Outlined.Explore,
                        selected = currentRoute == "chat",
                        onClick = { onNavigate("chat") },
                        testTagName = "drawer_nav_chat"
                    )
                }

                // All 10 Kitab Categories — clicking opens that category directly to read
                items(SIDEBAR_CATEGORIES, key = { it.category.id }) { entry ->
                    val isSelected = currentRoute == "bookmarks" && selectedCategory == entry.category
                    SidebarCategoryPill(
                        label = entry.displayLabel,
                        icon = entry.icon,
                        selected = isSelected,
                        onClick = { onSelectCategory(entry.category) },
                        testTagName = "drawer_cat_${entry.category.id}"
                    )
                }

                // Tetapan
                item(key = "tetapan") {
                    SidebarCategoryPill(
                        label = "Tetapan",
                        icon = Icons.Outlined.Hub,
                        selected = currentRoute == "settings",
                        onClick = { onNavigate("settings") },
                        testTagName = "drawer_nav_settings"
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarCategoryPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTagName: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) ActivePillGreen else Color.White,
        border = if (selected) null else BorderStroke(1.dp, UnselectedPillBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else UnselectedIconGreen,
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 15.sp,
                    color = if (selected) Color.White else Forest900
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
