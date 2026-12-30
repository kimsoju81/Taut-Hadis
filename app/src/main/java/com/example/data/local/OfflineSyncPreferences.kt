package com.example.data.local

import android.content.Context
import com.example.data.remote.TautHadisStudioSyncRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OfflineSyncSettings(
    val studioBaseUrl: String = TautHadisStudioSyncRepository.DEFAULT_STUDIO_BASE_URL,
    val backgroundDownloadEnabled: Boolean = true,
    val isInitialFullSyncComplete: Boolean = false,
    val progressPercent: Int = 0,
    val lastStatusMessage: String = "",
    val lastDiagnosticMessage: String = "",
    val lastSyncedAt: Long = 0L
)

class OfflineSyncPreferences private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(readSnapshot())
    val settings: StateFlow<OfflineSyncSettings> = _settings.asStateFlow()

    fun getSnapshot(): OfflineSyncSettings = readSnapshot()

    fun setStudioBaseUrl(url: String) {
        val clean = url.trim().ifBlank { TautHadisStudioSyncRepository.DEFAULT_STUDIO_BASE_URL }
        prefs.edit().putString(KEY_STUDIO_BASE_URL, clean).apply()
        _settings.value = readSnapshot()
    }

    fun setBackgroundDownloadEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BG_DOWNLOAD_ENABLED, enabled).apply()
        _settings.value = readSnapshot()
    }

    fun updateSyncProgress(
        percent: Int,
        statusMessage: String,
        diagnosticMessage: String? = null,
        isComplete: Boolean? = null
    ) {
        val editor = prefs.edit()
            .putInt(KEY_PROGRESS_PERCENT, percent.coerceIn(0, 100))
            .putString(KEY_LAST_STATUS, statusMessage)
        if (diagnosticMessage != null) {
            editor.putString(KEY_LAST_DIAGNOSTIC, diagnosticMessage)
        }
        if (isComplete != null) {
            editor.putBoolean(KEY_INITIAL_SYNC_COMPLETE, isComplete)
            if (isComplete) {
                editor.putLong(KEY_LAST_SYNCED_AT, System.currentTimeMillis())
            }
        }
        editor.apply()
        _settings.value = readSnapshot()
    }

    private fun readSnapshot(): OfflineSyncSettings {
        val rawUrl = prefs.getString(
            KEY_STUDIO_BASE_URL,
            TautHadisStudioSyncRepository.DEFAULT_STUDIO_BASE_URL
        ).orEmpty().trim()
        val migratedUrl = if (
            rawUrl.isBlank() ||
            rawUrl.equals("https://tauthadis.ai.studio", ignoreCase = true) ||
            rawUrl.equals("http://tauthadis.ai.studio", ignoreCase = true) ||
            rawUrl.equals("tauthadis.ai.studio", ignoreCase = true)
        ) {
            TautHadisStudioSyncRepository.DEFAULT_STUDIO_BASE_URL
        } else {
            rawUrl
        }
        return OfflineSyncSettings(
            studioBaseUrl = migratedUrl,
            backgroundDownloadEnabled = prefs.getBoolean(KEY_BG_DOWNLOAD_ENABLED, true),
            isInitialFullSyncComplete = prefs.getBoolean(KEY_INITIAL_SYNC_COMPLETE, false),
            progressPercent = prefs.getInt(KEY_PROGRESS_PERCENT, 0).coerceIn(0, 100),
            lastStatusMessage = prefs.getString(KEY_LAST_STATUS, "").orEmpty(),
            lastDiagnosticMessage = prefs.getString(KEY_LAST_DIAGNOSTIC, "").orEmpty(),
            lastSyncedAt = prefs.getLong(KEY_LAST_SYNCED_AT, 0L)
        )
    }

    companion object {
        private const val PREFS_NAME = "taut_hadis_offline_sync_prefs"
        private const val KEY_STUDIO_BASE_URL = "studio_base_url"
        private const val KEY_BG_DOWNLOAD_ENABLED = "background_download_enabled"
        private const val KEY_INITIAL_SYNC_COMPLETE = "initial_full_sync_complete"
        private const val KEY_PROGRESS_PERCENT = "sync_progress_percent"
        private const val KEY_LAST_STATUS = "last_status_message"
        private const val KEY_LAST_DIAGNOSTIC = "last_diagnostic_message"
        private const val KEY_LAST_SYNCED_AT = "last_synced_at"

        @Volatile
        private var INSTANCE: OfflineSyncPreferences? = null

        fun getInstance(context: Context): OfflineSyncPreferences =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: OfflineSyncPreferences(context).also { INSTANCE = it }
            }
    }
}
