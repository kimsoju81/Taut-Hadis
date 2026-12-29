package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.CitationCard
import com.example.ui.components.MarkdownArabicText
import com.example.ui.model.AiMode
import com.example.ui.model.ChatMessageUi
import com.example.ui.model.InferenceStage
import com.example.ui.model.MessageRole
import com.example.ui.model.TurathCitation
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.MaroonWarningBorder
import com.example.ui.theme.MaroonWarningContainer
import com.example.ui.theme.MaroonWarningText
import com.example.ui.theme.PastelGreenComposerBorder
import com.example.ui.theme.PastelGreenComposerFill
import com.example.ui.theme.PastelGreenIconCircle
import com.example.ui.theme.PastelGreenModeSelected
import com.example.ui.theme.PastelGreenNewChatFill
import com.example.ui.theme.PastelGreenOutline
import com.example.ui.theme.PastelGreenOutlineVariant
import com.example.ui.theme.PastelMintWhite
import com.example.ui.viewmodel.ChatScreenUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.URLEncoder

@Composable
fun ChatScreen(
    uiState: ChatScreenUiState,
    onOpenMenuDrawer: () -> Unit,
    onOpenHistoryOverlay: () -> Unit,
    onNewChat: () -> Unit,
    onSelectAiMode: (AiMode) -> Unit,
    onNavigateToCariSemua: () -> Unit,
    onSendMessage: (String) -> Unit,
    onStartEditingMessage: (ChatMessageUi) -> Unit,
    onCancelEditingMessage: () -> Unit,
    onStopGeneration: () -> Unit,
    onOpenCitationReader: (bookId: Int, pageNumber: Int) -> Unit,
    onToggleBookmark: (TurathCitation) -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var isModePickerOpen by remember { mutableStateOf(false) }
    var shareTargetText by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    BackHandler(enabled = isModePickerOpen) {
        isModePickerOpen = false
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            focusManager.clearFocus()
            isModePickerOpen = false
        }
    }

    // Scroll when message count changes or inference stage completes
    LaunchedEffect(uiState.messages.size, uiState.isGenerating) {
        val totalItems = uiState.messages.size + if (uiState.isGenerating) 1 else 0
        if (totalItems > 0) {
            listState.scrollToItem(totalItems - 1)
        }
    }

    // Smooth throttled scroll during active streaming without animation thrashing
    LaunchedEffect(uiState.isGenerating) {
        if (uiState.isGenerating) {
            while (isActive) {
                delay(220L)
                val totalItems = uiState.messages.size + 1
                if (totalItems > 0 && !listState.isScrollInProgress) {
                    val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                    if (lastVisible >= totalItems - 2) {
                        listState.scrollToItem(totalItems - 1)
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Minimal Serene Top Bar: Left Hamburger (☰) & Right History Icon (↺)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        isModePickerOpen = false
                        onOpenMenuDrawer()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("open_menu_drawer_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = "Menu Modul",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(26.dp)
                    )
                }

                IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        isModePickerOpen = false
                        onOpenHistoryOverlay()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("open_history_overlay_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = stringResource(R.string.chat_history),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            // Main Canvas: Centered Emblem Hero (Empty) OR Active Chat Messages
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (uiState.messages.isEmpty() && !uiState.isGenerating) {
                    TautHadisHeroCanvas(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(uiState.messages, key = { it.id }) { msg ->
                            ChatMessageItem(
                                message = msg,
                                bookmarkedKeys = uiState.bookmarkedKeys,
                                onEditUserMessage = {
                                    onStartEditingMessage(msg)
                                    inputText = msg.content
                                },
                                onShareAnswer = { textToShare ->
                                    shareTargetText = textToShare
                                },
                                onNavigateToCariSemua = onNavigateToCariSemua,
                                onOpenCitationReader = onOpenCitationReader,
                                onToggleBookmark = onToggleBookmark
                            )
                        }

                        if (uiState.isGenerating) {
                            item(key = "streaming_assistant") {
                                StreamingAssistantBubble(
                                    stage = uiState.inferenceStage,
                                    streamingText = uiState.streamingContent,
                                    arabicQueries = uiState.streamingQueries,
                                    citations = uiState.streamingCitations,
                                    bookmarkedKeys = uiState.bookmarkedKeys,
                                    onOpenCitationReader = onOpenCitationReader,
                                    onToggleBookmark = onToggleBookmark
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Composer Dock matching Reference Screenshot 1 & 3
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (uiState.editingMessageId != null) {
                    Surface(
                        color = PastelMintWhite,
                        border = BorderStroke(1.dp, PastelGreenOutline),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Menyunting soalan untuk dihantar semula",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            IconButton(
                                onClick = {
                                    onCancelEditingMessage()
                                    inputText = ""
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Batal sunting",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Row of 2 Pill Buttons: [ ⚡ Laju ⌄ ]   [ 💬 Soalan Baru ]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { isModePickerOpen = !isModePickerOpen },
                        shape = RoundedCornerShape(50),
                        color = PastelMintWhite,
                        border = BorderStroke(1.dp, PastelGreenOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("mode_selector_pill")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = aiModeIcon(uiState.aiMode),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = uiState.aiMode.label,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (isModePickerOpen) {
                                    Icons.Filled.KeyboardArrowUp
                                } else {
                                    Icons.Filled.KeyboardArrowDown
                                },
                                contentDescription = "Pilih mod perbualan",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            focusManager.clearFocus()
                            isModePickerOpen = false
                            inputText = ""
                            onNewChat()
                        },
                        shape = RoundedCornerShape(50),
                        color = PastelGreenNewChatFill,
                        border = BorderStroke(1.dp, PastelGreenOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("new_chat_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.new_chat),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }
                }

                // Soft Pastel Green Pill Input: "Soal Taut Hadis" + Trailing Send/Stop Icon
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = PastelGreenComposerFill,
                    border = BorderStroke(1.dp, PastelGreenComposerBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 20.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (inputText.isEmpty()) {
                                Text(
                                    text = "Soal Taut Hadis",
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (inputText.isNotBlank() && !uiState.isGenerating) {
                                            focusManager.clearFocus()
                                            isModePickerOpen = false
                                            val prompt = inputText
                                            inputText = ""
                                            onSendMessage(prompt)
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("chat_prompt_input")
                            )
                        }

                        if (uiState.isGenerating) {
                            IconButton(
                                onClick = onStopGeneration,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("stop_generation_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Stop,
                                    contentDescription = stringResource(R.string.stop_generation),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        } else {
                            val canSend = inputText.isNotBlank()
                            IconButton(
                                onClick = {
                                    if (canSend) {
                                        focusManager.clearFocus()
                                        isModePickerOpen = false
                                        val prompt = inputText
                                        inputText = ""
                                        onSendMessage(prompt)
                                    }
                                },
                                enabled = canSend,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("send_prompt_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = stringResource(R.string.send_message),
                                    tint = if (canSend) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Scrim + Floating Mode Selector Popover Card anchored cleanly above the 2 pills (Screenshot 1)
        AnimatedVisibility(
            visible = isModePickerOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.08f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { isModePickerOpen = false }
                    )
            )
        }

        AnimatedVisibility(
            visible = isModePickerOpen,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 4 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 4 }),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 144.dp)
                .widthIn(max = 560.dp)
        ) {
            ModeSelectorPopoverCard(
                selectedMode = uiState.aiMode,
                onSelectMode = { mode ->
                    isModePickerOpen = false
                    if (mode == AiMode.CARI_SEMUA) {
                        onNavigateToCariSemua()
                    } else {
                        onSelectAiMode(mode)
                    }
                }
            )
        }
    }

    val textForShare = shareTargetText
    if (textForShare != null) {
        SharePlatformBottomSheet(
            shareText = textForShare,
            onDismiss = { shareTargetText = null },
            onSharePlatform = { platform ->
                launchSocialShare(context, platform, textForShare)
                shareTargetText = null
            }
        )
    }
}

@Composable
private fun TautHadisHeroCanvas(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_taut_hadis_logo_emblem),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Fit,
            alpha = 0.70f,
            modifier = Modifier
                .size(228.dp)
                .testTag("taut_hadis_hero_logo")
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            HorizontalDivider(
                modifier = Modifier.width(34.dp),
                color = PastelGreenOutline
            )
            Text(
                text = "MENCARI SINAR NUR ILAHI",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                ),
                textAlign = TextAlign.Center
            )
            HorizontalDivider(
                modifier = Modifier.width(34.dp),
                color = PastelGreenOutline
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Rantaian Sanad Muktabar · Integrasi 111+ Kitab Turath\n& Al-Quran",
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 23.sp
            ),
            textAlign = TextAlign.Center
        )
    }
}

private data class ModeOptionSpec(
    val mode: AiMode,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

@Composable
private fun ModeSelectorPopoverCard(
    selectedMode: AiMode,
    onSelectMode: (AiMode) -> Unit
) {
    val options = remember {
        listOf(
            ModeOptionSpec(
                mode = AiMode.CARI_SEMUA,
                title = "Cari Semua",
                subtitle = "Buka modul Carian Hadis & seluruh kitab",
                icon = Icons.Filled.Search
            ),
            ModeOptionSpec(
                mode = AiMode.KAMI_JAWAB,
                title = "Kami Jawab",
                subtitle = "JSON IndexedDB -> Universal AI Chat API (Mazhab Syafi'i)",
                icon = Icons.Outlined.DarkMode
            ),
            ModeOptionSpec(
                mode = AiMode.OFFLINE,
                title = "Offline",
                subtitle = "JSON IndexedDB · Mod Offline",
                icon = Icons.Outlined.CloudOff
            ),
            ModeOptionSpec(
                mode = AiMode.LAJU,
                title = "Laju",
                subtitle = "tauthadis.ai.studio -> Universal AI Chat API · Jawab pantas",
                icon = Icons.Outlined.Bolt
            )
        )
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PastelMintWhite,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, PastelGreenOutlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mode_selector_popover")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Popover Header: Gem icon + Taut Hadis / Agama Dirujuk Kitab
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = PastelGreenIconCircle,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Diamond,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    )
                    Text(
                        text = "Agama Dirujuk Kitab",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }

            HorizontalDivider(color = PastelGreenOutlineVariant.copy(alpha = 0.7f))

            options.forEach { option ->
                val isSelected = selectedMode == option.mode
                Surface(
                    onClick = { onSelectMode(option.mode) },
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) PastelGreenModeSelected else Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("ai_mode_option_${option.mode.code.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                PastelGreenIconCircle
                            },
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = option.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            )
                            Text(
                                text = option.subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Dipilih",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun aiModeIcon(mode: AiMode): ImageVector = when (mode) {
    AiMode.LAJU -> Icons.Outlined.Bolt
    AiMode.KAMI_JAWAB -> Icons.Outlined.DarkMode
    AiMode.CARI_SEMUA -> Icons.Filled.Search
    AiMode.OFFLINE -> Icons.Outlined.CloudOff
}

private enum class SharePlatform(val label: String, val subtitle: String) {
    WHATSAPP("WhatsApp", "Kongsi ke perbualan atau status WhatsApp"),
    X_COM("X.com", "Hantar ciapan rujukan ilmiah ke X"),
    THREADS("Threads", "Terbitkan petikan ilmu ke Threads")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SharePlatformBottomSheet(
    shareText: String,
    onDismiss: () -> Unit,
    onSharePlatform: (SharePlatform) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PastelMintWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Kongsi Jawapan TautHadisAi",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Pilih platform untuk berkongsi jawapan beserta rujukan kitab:",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
            SharePlatform.entries.forEach { platform ->
                Surface(
                    onClick = { onSharePlatform(platform) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("share_platform_${platform.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = platform.label,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = MaterialTheme.colorScheme.primary
                                )
                            )
                            Text(
                                text = platform.subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = platform.label,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

private fun launchSocialShare(context: Context, platform: SharePlatform, rawText: String) {
    val cleanBody = buildString {
        append(rawText.trim().take(1200))
        append("\n\n— Taut Hadis · Mencari Sinar Nur Ilahi")
    }
    val encoded = URLEncoder.encode(cleanBody, "UTF-8")
    val url = when (platform) {
        SharePlatform.WHATSAPP -> "https://wa.me/?text=$encoded"
        SharePlatform.X_COM -> "https://x.com/intent/tweet?text=$encoded"
        SharePlatform.THREADS -> "https://www.threads.net/intent/post?text=$encoded"
    }
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, cleanBody)
        }
        context.startActivity(Intent.createChooser(fallback, "Kongsi ke ${platform.label}"))
    }
}

@Composable
private fun ChatMessageItem(
    message: ChatMessageUi,
    bookmarkedKeys: Set<String>,
    onEditUserMessage: () -> Unit,
    onShareAnswer: (String) -> Unit,
    onNavigateToCariSemua: () -> Unit,
    onOpenCitationReader: (Int, Int) -> Unit,
    onToggleBookmark: (TurathCitation) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (message.role == MessageRole.USER) {
        var copied by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.widthIn(max = 540.dp)
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(message.content))
                        copied = true
                        Toast.makeText(context, "Soalan disalin", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            delay(2000L)
                            copied = false
                        }
                    },
                    modifier = Modifier.testTag("copy_user_msg_${message.id}")
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.action_copy),
                        modifier = Modifier.size(16.dp),
                        tint = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (copied) stringResource(R.string.action_copied) else stringResource(R.string.action_copy),
                        color = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(
                    onClick = onEditUserMessage,
                    modifier = Modifier.testTag("edit_user_msg_${message.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.action_edit),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_edit),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        AssistantMessageBlock(
            message = message,
            bookmarkedKeys = bookmarkedKeys,
            onShareAnswer = onShareAnswer,
            onNavigateToCariSemua = onNavigateToCariSemua,
            onOpenCitationReader = onOpenCitationReader,
            onToggleBookmark = onToggleBookmark
        )
    }
}

@Composable
private fun StreamingAssistantBubble(
    stage: InferenceStage,
    streamingText: String,
    arabicQueries: List<String>,
    citations: List<TurathCitation>,
    bookmarkedKeys: Set<String>,
    onOpenCitationReader: (Int, Int) -> Unit,
    onToggleBookmark: (TurathCitation) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PastelMintWhite,
            border = BorderStroke(1.dp, PastelGreenOutlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stage.label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        }

        if (arabicQueries.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(arabicQueries) { q ->
                    AssistChip(
                        onClick = {},
                        label = {
                            Text(
                                text = q,
                                fontFamily = AmiriFontFamily
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = PastelMintWhite
                        )
                    )
                }
            }
        }

        if (streamingText.isNotBlank()) {
            MarkdownArabicText(markdown = streamingText)
        }

        if (citations.isNotEmpty()) {
            CitationsSection(
                citations = citations,
                bookmarkedKeys = bookmarkedKeys,
                initiallyExpanded = false,
                onOpenCitationReader = onOpenCitationReader,
                onToggleBookmark = onToggleBookmark
            )
        }
    }
}

@Composable
private fun AssistantMessageBlock(
    message: ChatMessageUi,
    bookmarkedKeys: Set<String>,
    onShareAnswer: (String) -> Unit,
    onNavigateToCariSemua: () -> Unit,
    onOpenCitationReader: (Int, Int) -> Unit,
    onToggleBookmark: (TurathCitation) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_taut_hadis_logo_emblem),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                alpha = 0.70f,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
            )
            Text(
                text = stringResource(R.string.ai_assistant_name),
                style = MaterialTheme.typography.titleSmall.copy(
                    color = MaterialTheme.colorScheme.primary
                )
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = message.aiMode.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            if (message.arabicQueries.isNotEmpty()) {
                Text(
                    text = "• ${message.arabicQueries.first()}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = AmiriFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (message.isOfflineFallback) {
            Surface(
                color = MaroonWarningContainer,
                border = BorderStroke(1.dp, MaroonWarningBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("offline_warning_banner_${message.id}")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = MaroonWarningText,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.offline_badge_title),
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = MaroonWarningText,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Text(
                        text = stringResource(R.string.offline_warning_note),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaroonWarningText,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Button(
                        onClick = onNavigateToCariSemua,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaroonWarningText,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("offline_banner_cari_semua_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cari Semua")
                    }
                }
            }
        }

        if (message.isError) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            MarkdownArabicText(markdown = message.content)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(message.content))
                        copied = true
                        Toast.makeText(context, "Jawapan disalin", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            delay(2000L)
                            copied = false
                        }
                    },
                    modifier = Modifier.testTag("copy_answer_button_${message.id}")
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.action_copy),
                        tint = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (copied) stringResource(R.string.action_copied) else stringResource(R.string.action_copy),
                        color = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(
                    onClick = { onShareAnswer(message.content) },
                    modifier = Modifier.testTag("share_answer_button_${message.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(R.string.action_share),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_share),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (message.citations.isNotEmpty()) {
            CitationsSection(
                citations = message.citations,
                bookmarkedKeys = bookmarkedKeys,
                initiallyExpanded = true,
                onOpenCitationReader = onOpenCitationReader,
                onToggleBookmark = onToggleBookmark
            )
        }
    }
}

@Composable
private fun CitationsSection(
    citations: List<TurathCitation>,
    bookmarkedKeys: Set<String>,
    initiallyExpanded: Boolean,
    onOpenCitationReader: (Int, Int) -> Unit,
    onToggleBookmark: (TurathCitation) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            onClick = { expanded = !expanded },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("toggle_citations_section")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${stringResource(R.string.sources_label)} (${citations.size})",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Tutup rujukan" else "Lihat rujukan"
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                citations.forEach { citation ->
                    val isBookmarked = "${citation.bookId}_${citation.pageNumber}" in bookmarkedKeys
                    CitationCard(
                        citation = citation,
                        isBookmarked = isBookmarked,
                        onReadClick = { onOpenCitationReader(citation.bookId, citation.pageNumber) },
                        onToggleBookmark = { onToggleBookmark(citation) }
                    )
                }
            }
        }
    }
}
