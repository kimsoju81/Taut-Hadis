package com.example.data.local

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.example.data.remote.TautHadisStudioSyncRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Imports JSON / IndexedDB datasets bundled into `app/src/main/assets/data/`
 * directly into Room using `context.assets.open("data/<nama_fail>.json")`.
 *
 * Works 100% offline with zero internet required. Re-imports automatically
 * whenever the APK is updated (e.g. after re-running GitHub Actions with fresh
 * data synced from TautHadisAI-/public/data).
 */
class BundledAssetsImporter(
    private val context: Context,
    private val chatRepository: ChatRepository,
    private val studioSyncRepository: TautHadisStudioSyncRepository = TautHadisStudioSyncRepository()
) {
    data class ImportSummary(
        val fileCount: Int,
        val totalRecords: Int,
        val skippedAlreadyImported: Boolean
    )

    suspend fun importBundledDataIfNeeded(force: Boolean = false): ImportSummary =
        withContext(Dispatchers.IO) {
            val assetFiles = runCatching {
                collectJsonAssetsRecursively(ASSETS_DATA_DIR).sorted()
            }.getOrDefault(emptyList())

            if (assetFiles.isEmpty()) {
                return@withContext ImportSummary(fileCount = 0, totalRecords = 0, skippedAlreadyImported = true)
            }

            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val buildSignature = computeBuildSignature(assetFiles)
            val previousSignature = prefs.getString(KEY_IMPORTED_SIGNATURE, null)

            if (!force && previousSignature == buildSignature) {
                return@withContext ImportSummary(
                    fileCount = assetFiles.size,
                    totalRecords = 0,
                    skippedAlreadyImported = true
                )
            }

            var totalRecords = 0
            var importedFiles = 0

            for (assetPath in assetFiles) {
                val fileName = assetPath.removePrefix("$ASSETS_DATA_DIR/")
                val sourceKey = "asset://$assetPath"
                try {
                    val rawJson = context.assets.open(assetPath)
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                    if (rawJson.isBlank()) continue

                    val bundle = studioSyncRepository.parseJsonPayload(rawJson, sourceKey)
                    if (bundle.structures.isNotEmpty()) {
                        chatRepository.saveBookStructures(bundle.structures)
                    }
                    if (bundle.entries.isNotEmpty()) {
                        chatRepository.insertCachedEntries(bundle.entries)
                    }
                    if (bundle.translations.isNotEmpty()) {
                        chatRepository.savePageTranslations(bundle.translations)
                    }

                    totalRecords += bundle.totalRecords
                    importedFiles++

                    chatRepository.upsertSyncedJsonSource(
                        SyncedJsonSourceEntity(
                            url = sourceKey,
                            fileName = fileName,
                            sourceType = "BUNDLED_ASSET",
                            status = if (bundle.totalRecords > 0) "DOWNLOADED" else "FAILED",
                            recordCount = bundle.totalRecords,
                            lastError = if (bundle.totalRecords == 0) "Tiada rekod kitab/halaman sepadan" else "",
                            syncedAt = System.currentTimeMillis()
                        )
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Failed importing bundled asset $assetPath: ${e.message}")
                    chatRepository.upsertSyncedJsonSource(
                        SyncedJsonSourceEntity(
                            url = sourceKey,
                            fileName = fileName,
                            sourceType = "BUNDLED_ASSET",
                            status = "FAILED",
                            recordCount = 0,
                            lastError = e.localizedMessage ?: "Gagal membaca fail JSON asset",
                            syncedAt = System.currentTimeMillis()
                        )
                    )
                }
            }

            if (importedFiles > 0) {
                prefs.edit().putString(KEY_IMPORTED_SIGNATURE, buildSignature).apply()
            }

            ImportSummary(
                fileCount = importedFiles,
                totalRecords = totalRecords,
                skippedAlreadyImported = false
            )
        }

    private fun collectJsonAssetsRecursively(dir: String): List<String> {
        val children = context.assets.list(dir).orEmpty()
        val result = mutableListOf<String>()
        for (name in children) {
            val childPath = "$dir/$name"
            val grandChildren = context.assets.list(childPath)
            if (!grandChildren.isNullOrEmpty()) {
                result.addAll(collectJsonAssetsRecursively(childPath))
            } else if (name.endsWith(".json", ignoreCase = true)) {
                result.add(childPath)
            }
        }
        return result
    }

    private fun computeBuildSignature(files: List<String>): String {
        val lastUpdate = runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.lastUpdateTime
        }.getOrDefault(0L)
        return "${lastUpdate}_${files.joinToString("|").hashCode()}"
    }

    companion object {
        private const val TAG = "BundledAssetsImporter"
        const val ASSETS_DATA_DIR = "data"
        private const val PREFS_NAME = "taut_hadis_bundled_assets_prefs"
        private const val KEY_IMPORTED_SIGNATURE = "imported_signature"
    }
}
