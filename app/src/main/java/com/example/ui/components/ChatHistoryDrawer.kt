package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.UniversalAiConfig
import com.example.data.local.UniversalAiProvider
import com.example.ui.model.ChatSessionUi
import com.example.ui.theme.PastelGreenBackground
import com.example.ui.theme.PastelGreenOutlineVariant
import com.example.ui.theme.PastelGreenSurface
import com.example.ui.theme.PastelMintWhite
import com.example.ui.theme.SoftBlushContainer
import com.example.ui.theme.SoftBlushText

/**
 * Full-screen Sejarah Perbualan overlay matching the Taut Hadis layout:
 * - Header: History icon + "Sejarah Perbualan" / "Simpanan automatik kekal 30 hari" + Padam pill + Close (X)
 * - Body: Clean empty state card or multi-select sessions with 3-dot rename & Kitar Semula (90 days)
 * - Footer: Two rounded pill buttons (Kunci API AI / Kitar Semula)
 */
@Composable
fun SejarahPerbualanOverlay(
    activeSessions: List<ChatSessionUi>,
    trashedSessions: List<ChatSessionUi>,
    activeSessionId: Long?,
    aiConfig: UniversalAiConfig,
    onClose: () -> Unit,
    onSelectSession: (ChatSessionUi) -> Unit,
    onRenameSession: (Long, String) -> Unit,
    onSoftDeleteSessions: (List<Long>) -> Unit,
    onRestoreSessions: (List<Long>) -> Unit,
    onSaveUniversalAiConfig: (apiKey: String, providerId: String, customBaseUrl: String, customModel: String) -> Unit,
    onDeleteUniversalAiConfig: () -> Unit
) {
    var showTrashView by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var renamingSession by remember { mutableStateOf<ChatSessionUi?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var apiKeyDraft by remember(aiConfig) { mutableStateOf(aiConfig.apiKey) }
    var providerDraft by remember(aiConfig) { mutableStateOf(aiConfig.selectedProvider) }
    var baseUrlDraft by remember(aiConfig) { mutableStateOf(aiConfig.customBaseUrl) }
    var modelDraft by remember(aiConfig) { mutableStateOf(aiConfig.customModel) }
    var showAdvancedFields by remember(aiConfig) {
        mutableStateOf(
            aiConfig.selectedProvider == UniversalAiProvider.UNIVERSAL ||
                aiConfig.selectedProvider == UniversalAiProvider.ROUTER370 ||
                aiConfig.customBaseUrl.isNotBlank() ||
                aiConfig.customModel.isNotBlank()
        )
    }
    var showKeyText by remember { mutableStateOf(false) }

    BackHandler {
        if (showTrashView) {
            showTrashView = false
            selectedIds = emptySet()
        } else {
            onClose()
        }
    }

    val displayedSessions = if (showTrashView) trashedSessions else activeSessions
    val hasSelection = selectedIds.isNotEmpty()

    Surface(
        color = PastelGreenSurface,
        modifier = Modifier
            .fillMaxSize()
            .testTag("sejarah_perbualan_overlay")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (showTrashView) Icons.Filled.Restore else Icons.Filled.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (showTrashView) {
                            stringResource(R.string.recycle_bin)
                        } else {
                            "Sejarah Perbualan"
                        },
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    )
                    Text(
                        text = if (showTrashView) {
                            "Simpanan automatik kekal 90 hari"
                        } else {
                            "Simpanan automatik kekal 30 hari"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }

                if (!showTrashView) {
                    Surface(
                        onClick = {
                            if (hasSelection) {
                                onSoftDeleteSessions(selectedIds.toList())
                                selectedIds = emptySet()
                            }
                        },
                        enabled = hasSelection,
                        shape = RoundedCornerShape(50),
                        color = if (hasSelection) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            SoftBlushContainer
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("history_padam_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = if (hasSelection) MaterialTheme.colorScheme.error else SoftBlushText,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (hasSelection) {
                                    "Padam (${selectedIds.size})"
                                } else {
                                    "Padam"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = if (hasSelection) MaterialTheme.colorScheme.error else SoftBlushText
                                )
                            )
                        }
                    }
                } else if (hasSelection) {
                    Button(
                        onClick = {
                            onRestoreSessions(selectedIds.toList())
                            selectedIds = emptySet()
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("history_restore_selected_pill")
                    ) {
                        Text("Pulihkan (${selectedIds.size})")
                    }
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("history_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Tutup Sejarah Perbualan",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider(color = PastelGreenOutlineVariant)

            // Main History List / Empty Card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (displayedSessions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 22.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = PastelMintWhite,
                            border = BorderStroke(1.dp, PastelGreenOutlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("history_empty_card")
                        ) {
                            val emptyAnnotated = buildAnnotatedString {
                                if (showTrashView) {
                                    append("Kitar Semula kosong.\nSesi yang dipadam akan disimpan sementara selama ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        append("90 hari")
                                    }
                                    append(" di sini.")
                                } else {
                                    append("Tiada sejarah perbualan tersimpan lagi.\nMulakan soalan pada ruang ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        append("Soal Taut Hadis")
                                    }
                                    append(".")
                                }
                            }
                            Text(
                                text = emptyAnnotated,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 30.dp)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(displayedSessions, key = { it.id }) { session ->
                            val isSelected = session.id in selectedIds
                            val isActive = !showTrashView && session.id == activeSessionId
                            var menuExpanded by remember { mutableStateOf(false) }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = when {
                                    isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    isSelected -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    else -> PastelMintWhite
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    else PastelGreenOutlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (showTrashView) {
                                            selectedIds = if (isSelected) selectedIds - session.id else selectedIds + session.id
                                        } else {
                                            onSelectSession(session)
                                        }
                                    }
                                    .testTag("session_row_${session.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) selectedIds + session.id else selectedIds - session.id
                                        },
                                        modifier = Modifier.testTag("session_checkbox_${session.id}")
                                    )

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 4.dp)
                                    ) {
                                        Text(
                                            text = session.title,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${session.aiMode.label} · ID: ${session.sessionUuid.take(8)}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            ),
                                            maxLines = 1
                                        )
                                    }

                                    if (showTrashView) {
                                        TextButton(
                                            onClick = { onRestoreSessions(listOf(session.id)) },
                                            modifier = Modifier.testTag("restore_session_${session.id}")
                                        ) {
                                            Text(stringResource(R.string.restore_session))
                                        }
                                    } else {
                                        Box {
                                            IconButton(
                                                onClick = { menuExpanded = true },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("session_more_${session.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.MoreVert,
                                                    contentDescription = "Pilihan sesi"
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = menuExpanded,
                                                onDismissRequest = { menuExpanded = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text(stringResource(R.string.rename_session)) },
                                                    leadingIcon = {
                                                        Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null)
                                                    },
                                                    onClick = {
                                                        menuExpanded = false
                                                        renamingSession = session
                                                        renameDraft = session.title
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Alih ke Kitar Semula") },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Filled.DeleteOutline,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.error
                                                        )
                                                    },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onSoftDeleteSessions(listOf(session.id))
                                                    }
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

            // Footer Bar with 2 Symmetric Rounded Pill Buttons
            HorizontalDivider(color = PastelGreenOutlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PastelGreenBackground.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val hasSavedKey = aiConfig.apiKey.isNotBlank()
                val activeProviderLabel = aiConfig.resolveEffectiveProvider().displayName
                Surface(
                    onClick = {
                        apiKeyDraft = aiConfig.apiKey
                        providerDraft = aiConfig.selectedProvider
                        baseUrlDraft = aiConfig.customBaseUrl
                        modelDraft = aiConfig.customModel
                        showAdvancedFields = aiConfig.selectedProvider == UniversalAiProvider.UNIVERSAL ||
                            aiConfig.selectedProvider == UniversalAiProvider.ROUTER370 ||
                            aiConfig.customBaseUrl.isNotBlank() ||
                            aiConfig.customModel.isNotBlank()
                        showKeyText = false
                        showApiKeyDialog = true
                    },
                    shape = RoundedCornerShape(50),
                    color = if (hasSavedKey) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else PastelMintWhite,
                    border = BorderStroke(
                        1.dp,
                        if (hasSavedKey) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("history_footer_deepseek_key_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Kunci API AI",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = {
                        showTrashView = !showTrashView
                        selectedIds = emptySet()
                    },
                    shape = RoundedCornerShape(50),
                    color = if (showTrashView) MaterialTheme.colorScheme.primaryContainer else PastelMintWhite,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("history_footer_trash_button")
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (showTrashView) Icons.Filled.History else Icons.Filled.Restore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (showTrashView) {
                                "Sejarah (${activeSessions.size})"
                            } else if (trashedSessions.isNotEmpty()) {
                                "Kitar Semula (${trashedSessions.size})"
                            } else {
                                "Kitar Semula"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    }
                }
            }
        }
    }

    val target = renamingSession
    if (target != null) {
        AlertDialog(
            onDismissRequest = { renamingSession = null },
            title = { Text(stringResource(R.string.rename_session)) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    label = { Text("Tajuk sesi") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_session_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameSession(target.id, renameDraft)
                        renamingSession = null
                    },
                    modifier = Modifier.testTag("confirm_rename_session")
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingSession = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showApiKeyDialog) {
        val hasSavedKey = aiConfig.apiKey.isNotBlank()
        var apiKeyError by remember { mutableStateOf<String?>(null) }
        val maskedPreview = aiConfig.maskedKey()
        val effectiveSavedProvider = aiConfig.resolveEffectiveProvider()
        val autoDetectedFromDraft = remember(apiKeyDraft) {
            UniversalAiProvider.detectFromKey(apiKeyDraft)
        }
        val activePresetForHint = if (providerDraft == UniversalAiProvider.AUTO) {
            autoDetectedFromDraft ?: UniversalAiProvider.DEEPSEEK
        } else {
            providerDraft
        }

        AlertDialog(
            onDismissRequest = { showApiKeyDialog = false },
            containerColor = PastelMintWhite,
            icon = {
                Icon(
                    imageVector = Icons.Filled.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = "Kunci API AI Universal",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasSavedKey) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(1.dp, PastelGreenOutlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val activeModelLabel = aiConfig.customModel.ifBlank { effectiveSavedProvider.defaultModel }
                        Text(
                            text = if (hasSavedKey) {
                                "Aktif: ${effectiveSavedProvider.displayName} ($maskedPreview)" +
                                    if (activeModelLabel.isNotBlank()) " · $activeModelLabel" else ""
                            } else {
                                "Sokong ILMU, OpenAI, Gemini, DeepSeek, Groq, OpenRouter, Router370, Together & Custom."
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (hasSavedKey) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    Text(
                        text = "Penyedia AI (Auto-kesan atau pilih manual):",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(UniversalAiProvider.entries, key = { it.id }) { provider ->
                            FilterChip(
                                selected = providerDraft == provider,
                                onClick = {
                                    providerDraft = provider
                                    if (provider == UniversalAiProvider.UNIVERSAL ||
                                        provider == UniversalAiProvider.ROUTER370
                                    ) {
                                        showAdvancedFields = true
                                    }
                                    if (apiKeyError != null) apiKeyError = null
                                },
                                label = { Text(provider.displayName) },
                                modifier = Modifier.testTag("provider_chip_${provider.id}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = apiKeyDraft,
                        onValueChange = {
                            apiKeyDraft = it
                            if (apiKeyError != null) apiKeyError = null
                        },
                        singleLine = true,
                        isError = apiKeyError != null,
                        label = { Text("Kunci API (${providerDraft.displayName})") },
                        placeholder = { Text(providerDraft.keyHint) },
                        supportingText = {
                            val err = apiKeyError
                            if (err != null) {
                                Text(err, color = MaterialTheme.colorScheme.error)
                            } else if (providerDraft == UniversalAiProvider.AUTO && apiKeyDraft.isNotBlank()) {
                                val hintText = when (autoDetectedFromDraft) {
                                    UniversalAiProvider.OPENAI -> "Auto-kesan: OpenAI (pilih cip DeepSeek jika kunci DeepSeek)"
                                    null -> "Auto-kesan: DeepSeek (atau tetapkan Base URL bagi Universal)"
                                    else -> "Auto-kesan: ${autoDetectedFromDraft.displayName} (${autoDetectedFromDraft.defaultModel})"
                                }
                                Text(hintText, color = MaterialTheme.colorScheme.primary)
                            }
                        },
                        visualTransformation = if (showKeyText) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showKeyText = !showKeyText },
                                modifier = Modifier.testTag("toggle_deepseek_key_visibility")
                            ) {
                                Icon(
                                    imageVector = if (showKeyText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showKeyText) "Sembunyi kunci" else "Papar kunci"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("deepseek_api_key_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showAdvancedFields = !showAdvancedFields }
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tetapan Lanjutan (Base URL & Model)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Icon(
                            imageVector = if (showAdvancedFields) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (showAdvancedFields) {
                        OutlinedTextField(
                            value = baseUrlDraft,
                            onValueChange = {
                                baseUrlDraft = it
                                if (apiKeyError != null) apiKeyError = null
                            },
                            singleLine = true,
                            label = {
                                Text(
                                    if (providerDraft == UniversalAiProvider.UNIVERSAL) "Base URL (Wajib)"
                                    else "Base URL (Pilihan)"
                                )
                            },
                            placeholder = {
                                Text(
                                    activePresetForHint.defaultBaseUrl.ifBlank { "https://api.example.com/v1" }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("universal_base_url_input")
                        )

                        OutlinedTextField(
                            value = modelDraft,
                            onValueChange = {
                                modelDraft = it
                                if (apiKeyError != null) apiKeyError = null
                            },
                            singleLine = true,
                            label = {
                                Text(
                                    if (providerDraft == UniversalAiProvider.UNIVERSAL) "Model AI (Wajib)"
                                    else "Model AI (Pilihan)"
                                )
                            },
                            placeholder = {
                                Text(
                                    activePresetForHint.defaultModel.ifBlank { "gpt-4o-mini / llama-3.3-70b-versatile" }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("universal_model_input")
                        )
                    }
                }
            },
            confirmButton = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val canDelete = hasSavedKey || apiKeyDraft.isNotBlank() ||
                        baseUrlDraft.isNotBlank() || modelDraft.isNotBlank()
                    Surface(
                        onClick = {
                            onDeleteUniversalAiConfig()
                            apiKeyDraft = ""
                            providerDraft = UniversalAiProvider.AUTO
                            baseUrlDraft = ""
                            modelDraft = ""
                            apiKeyError = null
                            showApiKeyDialog = false
                        },
                        enabled = canDelete,
                        shape = RoundedCornerShape(50),
                        color = if (canDelete) MaterialTheme.colorScheme.errorContainer else SoftBlushContainer,
                        border = BorderStroke(
                            1.dp,
                            if (canDelete) MaterialTheme.colorScheme.error.copy(alpha = 0.35f) else PastelGreenOutlineVariant
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("delete_deepseek_key_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Padam kunci API",
                                tint = if (canDelete) MaterialTheme.colorScheme.error else SoftBlushText,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val trimmedKey = apiKeyDraft.trim()
                            val trimmedUrl = baseUrlDraft.trim()
                            val trimmedModel = modelDraft.trim()
                            when {
                                trimmedKey.isEmpty() -> {
                                    apiKeyError = "Sila masukkan kunci API terlebih dahulu."
                                }
                                providerDraft == UniversalAiProvider.UNIVERSAL && trimmedUrl.isEmpty() -> {
                                    showAdvancedFields = true
                                    apiKeyError = "Sila masukkan Base URL bagi mod Universal."
                                }
                                providerDraft == UniversalAiProvider.UNIVERSAL && trimmedModel.isEmpty() -> {
                                    showAdvancedFields = true
                                    apiKeyError = "Sila masukkan nama Model bagi mod Universal."
                                }
                                else -> {
                                    onSaveUniversalAiConfig(
                                        trimmedKey,
                                        providerDraft.id,
                                        trimmedUrl,
                                        trimmedModel
                                    )
                                    apiKeyError = null
                                    showApiKeyDialog = false
                                }
                            }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("save_deepseek_key_button")
                    ) {
                        Text("Simpan Kunci")
                    }
                }
            }
        )
    }
}

