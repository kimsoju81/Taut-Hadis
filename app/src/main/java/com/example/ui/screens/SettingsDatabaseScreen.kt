package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SyncedJsonSourceEntity
import com.example.ui.components.LiveStatsBanner
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.viewmodel.SettingsDatabaseUiState

private enum class SettingsSubTab(val label: String) {
    DATABASE("Urus Pangkalan Data"),
    TERMS("Terma Penggunaan")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDatabaseScreen(
    uiState: SettingsDatabaseUiState,
    onStartDownloadAllOffline: () -> Unit,
    onToggleBackgroundDownload: (Boolean) -> Unit,
    onDiscoverAndDownloadStudioJson: (String) -> Unit,
    onDownloadSingleJsonSource: (String) -> Unit,
    onImportLocalJson: (Uri, String) -> Unit,
    onExportDatabaseJson: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeTab by rememberSaveable { mutableStateOf(SettingsSubTab.DATABASE) }
    var studioUrlInput by rememberSaveable(uiState.studioBaseUrl) {
        mutableStateOf(uiState.studioBaseUrl)
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = resolveDisplayName(context, uri)
            onImportLocalJson(uri, fileName)
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExportDatabaseJson(uri)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            title = {
                Column {
                    Text(
                        text = stringResource(R.string.nav_settings),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Pangkalan Data Offline, IndexedDB JSON & Terma",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LiveStatsBanner(
                        cachedKitabCount = uiState.cachedKitabCount,
                        cachedEntryCount = uiState.cachedEntryCount
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = activeTab == SettingsSubTab.DATABASE,
                            onClick = { activeTab = SettingsSubTab.DATABASE },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Storage,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = { Text(stringResource(R.string.manage_database_title)) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_tab_database")
                        )
                        FilterChip(
                            selected = activeTab == SettingsSubTab.TERMS,
                            onClick = { activeTab = SettingsSubTab.TERMS },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Gavel,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = { Text(stringResource(R.string.terms_of_use_title)) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_tab_terms")
                        )
                    }
                }

                if (activeTab == SettingsSubTab.DATABASE) {
                    // Card 1: Full 100% Auto & Background Offline Room Sync
                    item {
                        OfflineRoomSyncCard(
                            uiState = uiState,
                            onStartDownloadAllOffline = onStartDownloadAllOffline,
                            onToggleBackgroundDownload = onToggleBackgroundDownload
                        )
                    }

                    // Card 2: tauthadis.ai.studio IndexedDB & JSON Linker + Local Import/Export
                    item {
                        TautHadisStudioJsonCard(
                            uiState = uiState,
                            studioUrlInput = studioUrlInput,
                            onStudioUrlChange = { studioUrlInput = it },
                            onDiscoverAndDownload = { onDiscoverAndDownloadStudioJson(studioUrlInput) },
                            onDownloadSingleJsonSource = onDownloadSingleJsonSource,
                            onPickLocalJson = {
                                importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onExportJson = {
                                exportJsonLauncher.launch("tauthadis_indexeddb_backup.json")
                            },
                            onOpenStudioWeb = {
                                val target = studioUrlInput.trim().ifBlank { "https://app.turath.io" }
                                val openUrl = if (target.contains("api.turath.io", ignoreCase = true)) {
                                    "https://app.turath.io"
                                } else if (target.startsWith("http://", true) || target.startsWith("https://", true)) {
                                    target
                                } else {
                                    "https://$target"
                                }
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(openUrl)))
                                }
                            }
                        )
                    }

                    item {
                        Text(
                            text = "Pecahan 10 Modul Kitab Muktabar (110 Kitab)",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    items(uiState.moduleStats, key = { it.module.id }) { stat ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stat.module.title,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = stat.module.arabicTag,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = AmiriFontFamily,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (stat.cachedKitab >= stat.totalKitab) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    }
                                ) {
                                    Text(
                                        text = "${stat.cachedKitab} / ${stat.totalKitab} Kitab",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item {
                        TermsOfUseCard()
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineRoomSyncCard(
    uiState: SettingsDatabaseUiState,
    onStartDownloadAllOffline: () -> Unit,
    onToggleBackgroundDownload: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (uiState.isInitialFullSyncComplete) {
                        Icons.Filled.CloudDone
                    } else {
                        Icons.Filled.CloudDownload
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Data Kitab Offline (Room Database)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Dimuat turun: ${uiState.cachedKitabCount}/${uiState.totalKitabTarget} kitab · ${uiState.cachedEntryCount} halaman sebenar · ${uiState.structuredKitabCount} struktur jilid/bab",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                    Text(
                        text = "Terjemahan BM Rasmi: ${uiState.translatedKitabCount} kitab (${uiState.translatedPageCount} halaman)",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (uiState.syncProgressPercent >= 100) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = "${uiState.syncProgressPercent}%",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { (uiState.syncProgressPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
            )

            if (uiState.downloadProgress.currentTitle.isNotBlank()) {
                Text(
                    text = uiState.downloadProgress.currentTitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                )
            }

            uiState.downloadProgress.errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.error
                    )
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Muat Turun Latar Belakang (Auto 100%)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Muat turun automatik ketika aplikasi dibuka dan sambung di latar belakang jika belum lengkap 100%.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = uiState.backgroundDownloadEnabled,
                    onCheckedChange = onToggleBackgroundDownload,
                    modifier = Modifier.testTag("background_download_switch")
                )
            }

            Button(
                onClick = onStartDownloadAllOffline,
                enabled = !uiState.downloadProgress.isDownloading,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("download_110_kitab_button")
            ) {
                if (uiState.downloadProgress.isDownloading) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    when {
                        uiState.downloadProgress.isDownloading ->
                            "Memuat turun 100% (${uiState.syncProgressPercent}%)…"
                        uiState.isWaitingForNetwork ->
                            "Menunggu Internet (Latar Belakang Aktif)…"
                        uiState.isInitialFullSyncComplete ->
                            "Muat Turun Semula 100% dari Turath.io"
                        else ->
                            "Muat Turun Semua Kitab Sekarang"
                    }
                )
            }
        }
    }
}

@Composable
private fun TautHadisStudioJsonCard(
    uiState: SettingsDatabaseUiState,
    studioUrlInput: String,
    onStudioUrlChange: (String) -> Unit,
    onDiscoverAndDownload: () -> Unit,
    onDownloadSingleJsonSource: (String) -> Unit,
    onPickLocalJson: () -> Unit,
    onExportJson: () -> Unit,
    onOpenStudioWeb: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pautan IndexedDB & Fail JSON (tauthadis.ai.studio)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Imbas & muat turun semua fail JSON / eksport IndexedDB daripada tauthadis.ai.studio ke Room Database.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }

            OutlinedTextField(
                value = studioUrlInput,
                onValueChange = onStudioUrlChange,
                singleLine = true,
                label = { Text("Pelayan API Turath.io / URL Fail JSON") },
                placeholder = { Text("https://api.turath.io") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_url_input")
            )

            FilledTonalButton(
                onClick = onDiscoverAndDownload,
                enabled = !uiState.isScanningStudio,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("scan_download_studio_json_button")
            ) {
                if (uiState.isScanningStudio) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (uiState.isScanningStudio) {
                        "Mengimbas & memuat turun JSON…"
                    } else {
                        "Paut & Muat Turun JSON tauthadis.ai.studio"
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPickLocalJson,
                    enabled = !uiState.isScanningStudio,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("import_local_json_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FileOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Import .json", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = onExportJson,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("export_local_json_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SaveAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Eksport", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = onOpenStudioWeb,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("open_studio_web_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Buka Web", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            val feedbackText = uiState.importExportFeedback?.takeIf { it.isNotBlank() }
                ?: uiState.studioDiagnosticMessage.takeIf { it.isNotBlank() }
            if (feedbackText != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = feedbackText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (uiState.syncedJsonSources.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Fail JSON / IndexedDB Dipautkan (${uiState.syncedJsonSources.size})",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.syncedJsonSources.take(12).forEach { source ->
                        SyncedJsonSourceRow(
                            source = source,
                            onDownload = {
                                if (source.url.startsWith("http://", true) || source.url.startsWith("https://", true)) {
                                    onDownloadSingleJsonSource(source.url)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncedJsonSourceRow(
    source: SyncedJsonSourceEntity,
    onDownload: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (source.status == "DOWNLOADED") {
                    Icons.Filled.CheckCircle
                } else {
                    Icons.Filled.ErrorOutline
                },
                contentDescription = null,
                tint = if (source.status == "DOWNLOADED") {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = source.fileName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (source.status == "DOWNLOADED") {
                        "${source.sourceType} · ${source.recordCount} rekod"
                    } else {
                        source.lastError.ifBlank { source.url }
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (source.url.startsWith("http://", true) || source.url.startsWith("https://", true)) {
                IconButton(
                    onClick = onDownload,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "Muat turun ${source.fileName}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private data class TermsClause(
    val number: Int,
    val title: String,
    val body: String
)

@Composable
private fun TermsOfUseCard() {
    val context = LocalContext.current
    val clauses = listOf(
        TermsClause(
            number = 1,
            title = "Tujuan Pendidikan & Sumber Kitab Muktabar",
            body = "TautHadis dibangunkan khusus sebagai wadah rujukan ilmiah dan pendidikan Islam yang menghimpunkan koleksi kitab muktabar Ahlus Sunnah wal Jama'ah daripada tauthadis.ai.studio. Semua kandungan disediakan untuk tujuan bacaan, tadabbur, dan penyelidikan ilmu serta hendaklah difahami mengikut konteks bab dan jilid asalnya."
        ),
        TermsClause(
            number = 2,
            title = "Bukan Pengganti Fatwa & Tanggungjawab Pengguna",
            body = "Sebarang huraian, carian dalil, atau terjemahan yang dipaparkan melalui TautHadisAi dan modul bacaan bertujuan membantu rujukan awal semata-mata dan bukan pengganti fatwa rasmi. Bagi persoalan hukum sensitif seperti kekeluargaan, munakahat, faraid, muamalat khusus, dan kehakiman syariah, pengguna dinasihatkan merujuk mufti, pihak berkuasa agama, atau asatizah bertauliah."
        ),
        TermsClause(
            number = 3,
            title = "Penggunaan Beretika & Integriti Nas",
            body = "Pengguna bersetuju menggunakan aplikasi ini secara beradab dan bertanggungjawab, serta tidak memetik ayat al-Quran, hadis, atau kalam ulama di luar konteks yang sahih, memutarbelitkan maksud asal, atau menyebarkan bahan yang mencetuskan perbalahan dan fitnah."
        ),
        TermsClause(
            number = 4,
            title = "Ketersediaan Data Luar Talian & Penyegerakan",
            body = "Muat turun kitab lengkap untuk bacaan luar talian — termasuk penyegerakan latar belakang serta import dan eksport fail JSON — bergantung pada capaian internet, ruang storan peranti, dan ketersediaan pelayan tauthadis.ai.studio. Pembangun sentiasa berusaha menjaga kelengkapan jilid dan halaman, namun tidak menjamin perkhidmatan bebas gangguan sepanjang masa."
        ),
        TermsClause(
            number = 5,
            title = "Privasi, Simpanan Tempatan & Kunci API Peribadi",
            body = "Sejarah perbualan, penanda buku rujukan, dan salinan kitab luar talian disimpan secara tempatan pada peranti pengguna. Sekiranya pengguna memasukkan kunci API AI peribadi, kawalan keselamatan kunci, had penggunaan, dan pematuhan polisi penyedia API pihak ketiga adalah di bawah tanggungjawab pengguna sendiri."
        ),
        TermsClause(
            number = 6,
            title = "Hak Cipta, Penafian Liabiliti & Kemas Kini Terma",
            body = "Reka bentuk antara muka, struktur aplikasi, dan susunan ciri TautHadis adalah milik pembangun, manakala hak karya teks kitab asal kekal pada pengarang dan sumber penerbitan asalnya. Aplikasi ini disediakan sebagaimana adanya, dan pembangun berhak mengemas kini terma penggunaan ini dari semasa ke semasa demi penambahbaikan perkhidmatan."
        )
    )

    fun copyAccountNumber(label: String, accountNumber: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, accountNumber))
        Toast.makeText(context, "Nombor akaun $label disalin: $accountNumber", Toast.LENGTH_SHORT).show()
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("terms_of_use_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Gavel,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "Terma Penggunaan — TautHadis",
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "7 Perkara Utama Penggunaan & Sumbangan Sukarela",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            clauses.forEach { clause ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("terms_item_${clause.number}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(26.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = clause.number.toString(),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                        Text(
                            text = clause.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                    Text(
                        text = clause.body,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }

            // Perkara 7: Sumbangan Ikhlas Sukarela
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("terms_item_7")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "7",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Filled.VolunteerActivism,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Aplikasi Percuma & Sumbangan Ikhlas",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    Text(
                        text = "Aplikasi ini disediakan secara percuma untuk manfaat umat. Sekiranya anda berhasrat menghulurkan sumbangan ikhlas bagi menampung kos penyelenggaraan pelayan, pangkalan data, dan pembangunan berterusan aplikasi ini, sumbangan boleh disalurkan secara sukarela tanpa sebarang paksaan melalui akaun rasmi pembangun berikut: Syaitul Mustakim — Bank Muamalat (Nombor Akaun: 12050055977725) bagi penyumbang di Malaysia, atau Touch N Go (Nombor Akaun: 182128421248) bagi penyumbang di luar Malaysia.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    )

                    DonationAccountCopyRow(
                        regionLabel = "Penyumbang di Malaysia",
                        bankName = "Bank Muamalat · Syaitul Mustakim",
                        accountNumber = "12050055977725",
                        testTag = "copy_muamalat_account",
                        onCopy = { copyAccountNumber("Bank Muamalat", "12050055977725") }
                    )

                    DonationAccountCopyRow(
                        regionLabel = "Penyumbang di Luar Malaysia",
                        bankName = "Touch N Go · Syaitul Mustakim",
                        accountNumber = "182128421248",
                        testTag = "copy_tng_account",
                        onCopy = { copyAccountNumber("Touch N Go", "182128421248") }
                    )
                }
            }
        }
    }
}

@Composable
private fun DonationAccountCopyRow(
    regionLabel: String,
    bankName: String,
    accountNumber: String,
    testTag: String,
    onCopy: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = regionLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Text(
                    text = bankName,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                Text(
                    text = accountNumber,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(testTag)
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "Salin nombor akaun $bankName",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "indexeddb_import.json"
}
