package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

enum class UniversalAiProvider(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val keyHint: String
) {
    AUTO(
        id = "auto",
        displayName = "Auto",
        defaultBaseUrl = "",
        defaultModel = "",
        keyHint = "sk-..., gsk_..., AIza..., sk-or-..."
    ),
    ILMU(
        id = "ilmu",
        displayName = "ILMU",
        defaultBaseUrl = "https://api.ilmu.ai/v1",
        defaultModel = "ilmu-mini-v3.3",
        keyHint = "Kunci API ILMU (ilmu.ai)"
    ),
    DEEPSEEK(
        id = "deepseek",
        displayName = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com",
        defaultModel = "deepseek-chat",
        keyHint = "sk-xxxxxxxxxxxxxxxx"
    ),
    OPENAI(
        id = "openai",
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        keyHint = "sk-proj-xxxxxxxx"
    ),
    GEMINI(
        id = "gemini",
        displayName = "Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai/",
        defaultModel = "gemini-2.5-flash",
        keyHint = "AIzaSyxxxxxxxx"
    ),
    GROQ(
        id = "groq",
        displayName = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        keyHint = "gsk_xxxxxxxxxxxx"
    ),
    OPENROUTER(
        id = "openrouter",
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "openai/gpt-4o-mini",
        keyHint = "sk-or-v1-xxxxxxxx"
    ),
    ROUTER370(
        id = "router370",
        displayName = "Router370",
        defaultBaseUrl = "https://api.router.ai/v1",
        defaultModel = "gpt-4o-mini",
        keyHint = "Kunci API Router370"
    ),
    TOGETHER(
        id = "together",
        displayName = "Together",
        defaultBaseUrl = "https://api.together.ai/v1",
        defaultModel = "meta-llama/Llama-3.3-70B-Instruct-Turbo",
        keyHint = "Kunci API Together AI"
    ),
    UNIVERSAL(
        id = "universal",
        displayName = "Universal",
        defaultBaseUrl = "",
        defaultModel = "",
        keyHint = "Kunci API OpenAI-compatible"
    );

    companion object {
        fun fromId(id: String?): UniversalAiProvider {
            val normalized = id.orEmpty().trim().lowercase()
            return entries.firstOrNull { it.id == normalized } ?: AUTO
        }

        /**
         * Auto-detects the AI provider from the API key prefix.
         */
        fun detectFromKey(apiKey: String): UniversalAiProvider? {
            val k = apiKey.trim()
            if (k.isBlank()) return null
            return when {
                k.startsWith("sk-or-") -> OPENROUTER
                k.startsWith("gsk_") -> GROQ
                k.startsWith("AIza") -> GEMINI
                k.startsWith("sk-proj-") || k.startsWith("sk-") -> OPENAI
                else -> null
            }
        }
    }
}

data class UniversalAiConfig(
    val apiKey: String = "",
    val providerId: String = UniversalAiProvider.AUTO.id,
    val customBaseUrl: String = "",
    val customModel: String = ""
) {
    val selectedProvider: UniversalAiProvider
        get() = UniversalAiProvider.fromId(providerId)

    /**
     * Resolves the effective provider for UI display & requests.
     */
    fun resolveEffectiveProvider(): UniversalAiProvider {
        val explicit = selectedProvider
        if (explicit != UniversalAiProvider.AUTO) return explicit
        if (customBaseUrl.isNotBlank()) return UniversalAiProvider.UNIVERSAL
        return UniversalAiProvider.detectFromKey(apiKey) ?: UniversalAiProvider.DEEPSEEK
    }

    fun maskedKey(): String {
        val k = apiKey.trim()
        if (k.isBlank()) return ""
        return if (k.length <= 8) {
            "••••${k.takeLast(2)}"
        } else {
            "${k.take(5)}••••••${k.takeLast(4)}"
        }
    }
}

/**
 * Local on-device storage for Universal AI API Key & OpenAI-compatible provider settings.
 * Supports ILMU, OpenAI, Gemini, DeepSeek, Groq, OpenRouter, Router370, Together, and Custom/Universal
 * endpoints. Automatically preloads configured BuildConfig secrets on first launch unless the
 * user explicitly cleared the key.
 */
class ApiKeyStore private constructor(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _aiConfig = MutableStateFlow(resolveInitialConfig())
    val aiConfig: StateFlow<UniversalAiConfig> = _aiConfig.asStateFlow()

    // Backward-compatible StateFlow exposing the stored key string
    private val _deepSeekApiKey = MutableStateFlow(_aiConfig.value.apiKey)
    val deepSeekApiKey: StateFlow<String> = _deepSeekApiKey.asStateFlow()

    private fun resolveInitialConfig(): UniversalAiConfig {
        val storedKey = prefs.getString(KEY_UNIVERSAL_API, "").orEmpty().trim()
            .ifEmpty { prefs.getString(KEY_LEGACY_DEEPSEEK_API, "").orEmpty().trim() }
        val storedProvider = prefs.getString(KEY_PROVIDER_ID, "").orEmpty().trim()
        val storedBaseUrl = prefs.getString(KEY_CUSTOM_BASE_URL, "").orEmpty().trim()
        val storedModel = prefs.getString(KEY_CUSTOM_MODEL, "").orEmpty().trim()

        if (storedKey.isNotEmpty()) {
            val resolvedProviderId = storedProvider.ifBlank {
                // Preserve DeepSeek default for legacy keys saved before universal upgrade
                if (prefs.contains(KEY_LEGACY_DEEPSEEK_API) && !prefs.contains(KEY_UNIVERSAL_API)) {
                    UniversalAiProvider.DEEPSEEK.id
                } else {
                    UniversalAiProvider.AUTO.id
                }
            }
            return UniversalAiConfig(
                apiKey = storedKey,
                providerId = resolvedProviderId,
                customBaseUrl = storedBaseUrl,
                customModel = storedModel
            )
        }

        val userCleared = prefs.getBoolean(KEY_USER_CLEARED, false)
        if (!userCleared) {
            val preloaded = resolveFirstInjectedBuildSecret()
            if (preloaded != null) {
                prefs.edit()
                    .putString(KEY_UNIVERSAL_API, preloaded.apiKey)
                    .putString(KEY_PROVIDER_ID, preloaded.providerId)
                    .putString(KEY_CUSTOM_BASE_URL, preloaded.customBaseUrl)
                    .putString(KEY_CUSTOM_MODEL, preloaded.customModel)
                    .apply()
                return preloaded
            }
        }

        return UniversalAiConfig(
            apiKey = "",
            providerId = storedProvider.ifBlank { UniversalAiProvider.AUTO.id },
            customBaseUrl = storedBaseUrl,
            customModel = storedModel
        )
    }

    private fun sanitizeInjectedValue(candidate: String): String {
        val trimmed = candidate.trim()
        return if (isValidInjectedKey(trimmed)) trimmed else ""
    }

    private fun resolveFirstInjectedBuildSecret(): UniversalAiConfig? {
        val candidates = listOf(
            UniversalAiConfig(
                apiKey = BuildConfig.UNIVERSAL_API_KEY.trim(),
                providerId = UniversalAiProvider.UNIVERSAL.id,
                customBaseUrl = sanitizeInjectedValue(BuildConfig.UNIVERSAL_BASE_URL),
                customModel = sanitizeInjectedValue(BuildConfig.UNIVERSAL_MODEL)
            ),
            UniversalAiConfig(
                apiKey = BuildConfig.ILMU_API_KEY.trim(),
                providerId = UniversalAiProvider.ILMU.id,
                customModel = sanitizeInjectedValue(BuildConfig.ILMU_MODEL)
            ),
            UniversalAiConfig(
                apiKey = BuildConfig.DEEPSEEK_API_KEY.trim(),
                providerId = UniversalAiProvider.DEEPSEEK.id,
                customModel = sanitizeInjectedValue(BuildConfig.DEEPSEEK_MODEL)
            ),
            UniversalAiConfig(
                apiKey = BuildConfig.OPENAI_API_KEY.trim(),
                providerId = UniversalAiProvider.OPENAI.id,
                customModel = sanitizeInjectedValue(BuildConfig.OPENAI_MODEL)
            ),
            UniversalAiConfig(
                apiKey = BuildConfig.GROQ_API_KEY.trim(),
                providerId = UniversalAiProvider.GROQ.id,
                customModel = sanitizeInjectedValue(BuildConfig.GROQ_MODEL)
            ),
            UniversalAiConfig(
                apiKey = BuildConfig.OPENROUTER_API_KEY.trim(),
                providerId = UniversalAiProvider.OPENROUTER.id,
                customModel = sanitizeInjectedValue(BuildConfig.OPENROUTER_MODEL)
            ),
            UniversalAiConfig(
                apiKey = BuildConfig.ROUTER370_API_KEY.trim(),
                providerId = UniversalAiProvider.ROUTER370.id,
                customModel = sanitizeInjectedValue(BuildConfig.ROUTER370_MODEL)
            ),
            UniversalAiConfig(
                apiKey = BuildConfig.TOGETHER_API_KEY.trim(),
                providerId = UniversalAiProvider.TOGETHER.id,
                customModel = sanitizeInjectedValue(BuildConfig.TOGETHER_MODEL)
            )
        )
        return candidates.firstOrNull { isValidInjectedKey(it.apiKey) }
    }

    fun isValidInjectedKey(candidate: String): Boolean {
        val trimmed = candidate.trim()
        if (trimmed.isBlank()) return false
        val upper = trimmed.uppercase()
        val lower = trimmed.lowercase()
        return !upper.startsWith("MY_") &&
            !lower.startsWith("your_") &&
            !lower.contains("placeholder") &&
            !lower.contains("_default_value")
    }

    fun getConfig(): UniversalAiConfig = _aiConfig.value

    fun getDeepSeekKey(): String = _aiConfig.value.apiKey

    fun hasDeepSeekKey(): Boolean = _aiConfig.value.apiKey.isNotBlank()

    fun saveUniversalConfig(
        apiKey: String,
        providerId: String = UniversalAiProvider.AUTO.id,
        customBaseUrl: String = "",
        customModel: String = ""
    ) {
        val cleanedKey = apiKey.trim()
        val cleanedProvider = UniversalAiProvider.fromId(providerId).id
        val cleanedBaseUrl = customBaseUrl.trim()
        val cleanedModel = customModel.trim()

        prefs.edit()
            .putString(KEY_UNIVERSAL_API, cleanedKey)
            .putString(KEY_LEGACY_DEEPSEEK_API, cleanedKey)
            .putString(KEY_PROVIDER_ID, cleanedProvider)
            .putString(KEY_CUSTOM_BASE_URL, cleanedBaseUrl)
            .putString(KEY_CUSTOM_MODEL, cleanedModel)
            .putBoolean(KEY_USER_CLEARED, cleanedKey.isEmpty())
            .apply()

        val updated = UniversalAiConfig(
            apiKey = cleanedKey,
            providerId = cleanedProvider,
            customBaseUrl = cleanedBaseUrl,
            customModel = cleanedModel
        )
        _aiConfig.value = updated
        _deepSeekApiKey.value = cleanedKey
    }

    fun saveDeepSeekKey(rawKey: String) {
        saveUniversalConfig(
            apiKey = rawKey,
            providerId = UniversalAiProvider.AUTO.id,
            customBaseUrl = _aiConfig.value.customBaseUrl,
            customModel = _aiConfig.value.customModel
        )
    }

    fun clearUniversalConfig() {
        prefs.edit()
            .remove(KEY_UNIVERSAL_API)
            .remove(KEY_LEGACY_DEEPSEEK_API)
            .remove(KEY_CUSTOM_BASE_URL)
            .remove(KEY_CUSTOM_MODEL)
            .putString(KEY_PROVIDER_ID, UniversalAiProvider.AUTO.id)
            .putBoolean(KEY_USER_CLEARED, true)
            .apply()

        _aiConfig.value = UniversalAiConfig()
        _deepSeekApiKey.value = ""
    }

    fun clearDeepSeekKey() = clearUniversalConfig()

    companion object {
        private const val PREFS_NAME = "taut_hadis_api_keys"
        private const val KEY_LEGACY_DEEPSEEK_API = "deepseek_api_key"
        private const val KEY_UNIVERSAL_API = "universal_ai_api_key"
        private const val KEY_PROVIDER_ID = "universal_ai_provider_id"
        private const val KEY_CUSTOM_BASE_URL = "universal_ai_base_url"
        private const val KEY_CUSTOM_MODEL = "universal_ai_model"
        private const val KEY_USER_CLEARED = "deepseek_api_key_user_cleared"

        @Volatile
        private var INSTANCE: ApiKeyStore? = null

        fun getInstance(context: Context): ApiKeyStore {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ApiKeyStore(context).also { INSTANCE = it }
            }
        }
    }
}
