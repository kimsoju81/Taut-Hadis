package com.example.data.remote

import android.util.Log
import com.example.BuildConfig
import com.example.data.local.ApiKeyStore
import com.example.data.local.UniversalAiProvider
import com.example.ui.model.AiMode
import com.example.ui.model.ChatMessageUi
import com.example.ui.model.MessageRole
import com.example.ui.model.TopicMode
import com.example.ui.model.TurathCitation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class UniversalChatOptions(
    val provider: String? = null,
    val apiKey: String? = null,
    val baseUrl: String? = null,
    val model: String? = null,
    val systemPrompt: String = "Anda ialah pembantu AI TautHadisAi.",
    val temperature: Double = 0.3,
    val maxTokens: Int = 1200,
    val timeoutMs: Long = 25_000L
)

class GroqStreamingClient(
    private val client: OkHttpClient = NetworkClient.okHttpClient,
    private val apiKeyStore: ApiKeyStore? = null
) {
    data class ResolvedProviderConfig(
        val provider: UniversalAiProvider,
        val providerName: String,
        val baseUrl: String,
        val endpointUrl: String,
        val model: String,
        val apiKey: String
    )

    private val clientCache = ConcurrentHashMap<String, OkHttpClient>()

    private fun getOrCreateProviderClient(
        baseUrl: String,
        apiKey: String,
        timeoutMs: Long = 35_000L
    ): OkHttpClient {
        val cacheKey = "$baseUrl::$apiKey::$timeoutMs"
        return clientCache.getOrPut(cacheKey) {
            client.newBuilder()
                .connectTimeout(timeoutMs.coerceAtMost(20_000L), TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .callTimeout(timeoutMs + 15_000L, TimeUnit.MILLISECONDS)
                .addInterceptor { chain ->
                    val original = chain.request()
                    val enriched = original.newBuilder()
                        .header("Authorization", "Bearer $apiKey")
                        .header("HTTP-Referer", APP_REFERER_URL)
                        .header("X-Title", APP_TITLE_HEADER)
                        .build()
                    chain.proceed(enriched)
                }
                .build()
        }
    }

    private fun buildChatCompletionsUrl(rawBaseUrl: String): String {
        val clean = rawBaseUrl.trim().trimEnd('/')
        if (clean.isEmpty()) return ""
        return if (clean.endsWith("/chat/completions", ignoreCase = true)) {
            clean
        } else {
            "$clean/chat/completions"
        }
    }

    private fun usableConfigOrBlank(candidate: String): String =
        candidate.trim().takeIf { isUsableKey(it) }.orEmpty()

    private fun presetBaseUrl(provider: UniversalAiProvider): String = when (provider) {
        UniversalAiProvider.UNIVERSAL -> usableConfigOrBlank(BuildConfig.UNIVERSAL_BASE_URL)
        else -> provider.defaultBaseUrl
    }

    private fun presetModel(provider: UniversalAiProvider): String = when (provider) {
        UniversalAiProvider.ILMU -> usableConfigOrBlank(BuildConfig.ILMU_MODEL).ifBlank { provider.defaultModel }
        UniversalAiProvider.OPENAI -> usableConfigOrBlank(BuildConfig.OPENAI_MODEL).ifBlank { provider.defaultModel }
        UniversalAiProvider.GEMINI -> provider.defaultModel
        UniversalAiProvider.DEEPSEEK -> usableConfigOrBlank(BuildConfig.DEEPSEEK_MODEL).ifBlank { provider.defaultModel }
        UniversalAiProvider.GROQ -> usableConfigOrBlank(BuildConfig.GROQ_MODEL).ifBlank { provider.defaultModel }
        UniversalAiProvider.OPENROUTER -> usableConfigOrBlank(BuildConfig.OPENROUTER_MODEL).ifBlank { provider.defaultModel }
        UniversalAiProvider.ROUTER370 -> usableConfigOrBlank(BuildConfig.ROUTER370_MODEL).ifBlank { provider.defaultModel }
        UniversalAiProvider.TOGETHER -> usableConfigOrBlank(BuildConfig.TOGETHER_MODEL).ifBlank { provider.defaultModel }
        UniversalAiProvider.UNIVERSAL -> usableConfigOrBlank(BuildConfig.UNIVERSAL_MODEL)
        UniversalAiProvider.AUTO -> usableConfigOrBlank(BuildConfig.DEEPSEEK_MODEL).ifBlank { UniversalAiProvider.DEEPSEEK.defaultModel }
    }

    private fun presetBuildConfigKey(provider: UniversalAiProvider): String = when (provider) {
        UniversalAiProvider.ILMU -> BuildConfig.ILMU_API_KEY.trim()
        UniversalAiProvider.OPENAI -> BuildConfig.OPENAI_API_KEY.trim()
        UniversalAiProvider.GEMINI -> ""
        UniversalAiProvider.DEEPSEEK -> BuildConfig.DEEPSEEK_API_KEY.trim()
        UniversalAiProvider.GROQ -> BuildConfig.GROQ_API_KEY.trim()
        UniversalAiProvider.OPENROUTER -> BuildConfig.OPENROUTER_API_KEY.trim()
        UniversalAiProvider.ROUTER370 -> BuildConfig.ROUTER370_API_KEY.trim()
        UniversalAiProvider.TOGETHER -> BuildConfig.TOGETHER_API_KEY.trim()
        UniversalAiProvider.UNIVERSAL -> BuildConfig.UNIVERSAL_API_KEY.trim()
        UniversalAiProvider.AUTO -> ""
    }

    private fun isUsableKey(candidate: String): Boolean {
        val trimmed = candidate.trim()
        if (trimmed.isBlank()) return false
        val upper = trimmed.uppercase()
        val lower = trimmed.lowercase()
        return !upper.startsWith("MY_") &&
            !lower.startsWith("your_") &&
            !lower.contains("placeholder") &&
            !lower.contains("_default_value")
    }

    fun resolveProvider(options: UniversalChatOptions? = null): ResolvedProviderConfig? {
        // 1. Dynamic override options (if caller passes explicit apiKey/provider/baseUrl/model)
        if (options != null && (!options.apiKey.isNullOrBlank() || !options.provider.isNullOrBlank())) {
            val explicitProvider = options.provider?.takeIf { it.isNotBlank() }?.let {
                UniversalAiProvider.fromId(it)
            }
            val candidateKey = options.apiKey?.trim().orEmpty()
            val detected = when {
                explicitProvider != null && explicitProvider != UniversalAiProvider.AUTO -> explicitProvider
                candidateKey.isNotBlank() -> UniversalAiProvider.detectFromKey(candidateKey)
                    ?: if (!options.baseUrl.isNullOrBlank()) UniversalAiProvider.UNIVERSAL else UniversalAiProvider.DEEPSEEK
                isUsableKey(BuildConfig.UNIVERSAL_API_KEY) -> UniversalAiProvider.UNIVERSAL
                else -> UniversalAiProvider.DEEPSEEK
            }
            val finalKey = candidateKey.ifBlank { presetBuildConfigKey(detected) }
            val finalBaseUrl = options.baseUrl?.trim().orEmpty().ifBlank { presetBaseUrl(detected) }
            val finalModel = options.model?.trim().orEmpty().ifBlank { presetModel(detected) }
            if (isUsableKey(finalKey) && finalBaseUrl.isNotBlank() && finalModel.isNotBlank()) {
                return ResolvedProviderConfig(
                    provider = detected,
                    providerName = detected.displayName,
                    baseUrl = finalBaseUrl,
                    endpointUrl = buildChatCompletionsUrl(finalBaseUrl),
                    model = finalModel,
                    apiKey = finalKey
                )
            }
        }

        // 2. Stored user configuration in ApiKeyStore
        val stored = apiKeyStore?.getConfig()
        if (stored != null && stored.apiKey.isNotBlank()) {
            val effectiveProvider = stored.resolveEffectiveProvider()
            val baseUrl = stored.customBaseUrl.ifBlank { presetBaseUrl(effectiveProvider) }
            val model = stored.customModel.ifBlank { presetModel(effectiveProvider) }
            if (baseUrl.isNotBlank() && model.isNotBlank()) {
                return ResolvedProviderConfig(
                    provider = effectiveProvider,
                    providerName = effectiveProvider.displayName,
                    baseUrl = baseUrl,
                    endpointUrl = buildChatCompletionsUrl(baseUrl),
                    model = model,
                    apiKey = stored.apiKey.trim()
                )
            }
        }

        // 3. Fallback to BuildConfig secrets configured via AI Studio Secrets panel
        val envOrder = listOf(
            UniversalAiProvider.UNIVERSAL,
            UniversalAiProvider.ILMU,
            UniversalAiProvider.DEEPSEEK,
            UniversalAiProvider.GROQ,
            UniversalAiProvider.OPENAI,
            UniversalAiProvider.OPENROUTER,
            UniversalAiProvider.ROUTER370,
            UniversalAiProvider.TOGETHER
        )
        for (provider in envOrder) {
            val key = presetBuildConfigKey(provider)
            val baseUrl = presetBaseUrl(provider)
            val model = presetModel(provider)
            if (isUsableKey(key) && baseUrl.isNotBlank() && model.isNotBlank()) {
                return ResolvedProviderConfig(
                    provider = provider,
                    providerName = provider.displayName,
                    baseUrl = baseUrl,
                    endpointUrl = buildChatCompletionsUrl(baseUrl),
                    model = model,
                    apiKey = key
                )
            }
        }

        return null
    }

    fun hasConfiguredApiKey(): Boolean = resolveProvider() != null

    /**
     * Universal OpenAI-compatible chat helper supporting ILMU, OpenAI, Gemini, DeepSeek, Groq,
     * OpenRouter, Router370, Together, and any custom Universal endpoint.
     */
    suspend fun universalChat(
        question: String,
        options: UniversalChatOptions = UniversalChatOptions()
    ): String = withContext(Dispatchers.IO) {
        val provider = resolveProvider(options)
            ?: throw MissingGroqApiKeyException(
                "Konfigurasi AI tidak lengkap. Sila tetapkan Kunci API AI (serta Base URL & Model bagi mod Universal) di Sejarah Perbualan > Kunci API AI."
            )

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", options.systemPrompt))
            put(JSONObject().put("role", "user").put("content", question))
        }

        val payload = JSONObject().apply {
            put("model", provider.model)
            put("messages", messages)
            put("temperature", options.temperature)
            put("max_tokens", options.maxTokens)
            put("stream", false)
        }

        val httpClient = getOrCreateProviderClient(
            baseUrl = provider.baseUrl,
            apiKey = provider.apiKey,
            timeoutMs = options.timeoutMs
        )

        val request = Request.Builder()
            .url(provider.endpointUrl)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errorBody = response.body?.string().orEmpty()
                throw IllegalStateException(parseProviderHttpError(provider.providerName, response.code, errorBody))
            }
            val raw = response.body?.string().orEmpty()
            val content = JSONObject(raw)
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
                .trim()
            if (content.isBlank()) {
                throw IllegalStateException("Respons kosong daripada ${provider.providerName}.")
            }
            content
        }
    }

    suspend fun extractArabicSearchQueries(
        userQuestion: String,
        topicMode: TopicMode
    ): List<String> = withContext(Dispatchers.IO) {
        val provider = resolveProvider()
            ?: return@withContext fallbackArabicKeywords(userQuestion, topicMode)

        val systemPrompt = """
            Anda adalah asisten peneliti literatur kitab Arab klasik (tauthadis.ai.studio) untuk TautHadis.
            Tugas Anda HANYA mengekstrak 2 sampai 3 frasa kata kunci pencarian dalam bahasa Arab klasik (tanpa harakat/tashkil) yang paling efektif untuk mencari dalil di database tauthadis.ai.studio (kitab hadis, tafsir, fikih 4 mazhab, tauhid, sirah).
            Fokus topik: ${topicMode.hintArabicFocus}.
            Kembalikan HANYA JSON valid dengan format:
            {"queries": ["frasa arab 1", "frasa arab 2"]}
        """.trimIndent()

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            put(JSONObject().put("role", "user").put("content", userQuestion))
        }

        val payload = JSONObject().apply {
            put("model", provider.model)
            put("messages", messages)
            put("temperature", 0.2)
            put("max_tokens", 192)
            put("top_p", 1)
            put("stream", false)
        }

        val httpClient = getOrCreateProviderClient(provider.baseUrl, provider.apiKey, timeoutMs = 20_000L)
        val request = Request.Builder()
            .url(provider.endpointUrl)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Query extraction HTTP ${response.code} (${provider.providerName})")
                    return@use fallbackArabicKeywords(userQuestion, topicMode)
                }
                val raw = response.body?.string().orEmpty()
                val content = JSONObject(raw)
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
                parseQueriesFromText(content).ifEmpty {
                    fallbackArabicKeywords(userQuestion, topicMode)
                }
            }
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(TAG, "Failed extracting Arabic queries via ${provider.providerName}, using fallback", it)
        }.getOrElse {
            fallbackArabicKeywords(userQuestion, topicMode)
        }
    }

    fun streamScholarlyAnswer(
        userQuestion: String,
        topicMode: TopicMode,
        aiMode: AiMode,
        history: List<ChatMessageUi>,
        citations: List<TurathCitation>
    ): Flow<String> = flow {
        val provider = resolveProvider() ?: throw MissingGroqApiKeyException(
            "Kunci API AI belum ditetapkan. Tambah kunci (ILMU, OpenAI, Gemini, DeepSeek, Groq, OpenRouter, Together atau Universal) di Sejarah Perbualan > Kunci API AI."
        )

        val systemInstruction = buildScholarlySystemPrompt(topicMode, aiMode)
        val groundedUserPrompt = buildGroundedUserPrompt(userQuestion, aiMode, citations)

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemInstruction))
            history
                .filter { !it.isError && it.content.isNotBlank() }
                .takeLast(6)
                .forEach { msg ->
                    val role = if (msg.role == MessageRole.USER) "user" else "assistant"
                    put(JSONObject().put("role", role).put("content", msg.content))
                }
            put(JSONObject().put("role", "user").put("content", groundedUserPrompt))
        }

        val payload = JSONObject().apply {
            put("model", provider.model)
            put("messages", messages)
            put("temperature", 0.5)
            put("max_tokens", 2048)
            put("top_p", 1)
            put("stream", true)
        }

        val httpClient = getOrCreateProviderClient(provider.baseUrl, provider.apiKey, timeoutMs = 45_000L)
        val request = Request.Builder()
            .url(provider.endpointUrl)
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errorBody = response.body?.string().orEmpty()
                val friendlyError = parseProviderHttpError(provider.providerName, response.code, errorBody)
                throw IllegalStateException(friendlyError)
            }

            val contentType = response.header("Content-Type").orEmpty().lowercase()
            if (contentType.contains("application/json")) {
                // Graceful handling for providers that ignore stream=true and return JSON directly
                val raw = response.body?.string().orEmpty()
                val text = JSONObject(raw)
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
                if (text.isNotEmpty()) emit(text)
                return@use
            }

            val source = response.body?.source()
                ?: throw IllegalStateException("Respons stream daripada ${provider.providerName} kosong.")

            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data == "[DONE]" || data.isBlank()) continue

                val chunkJson = runCatching { JSONObject(data) }.getOrNull() ?: continue
                val delta = chunkJson
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("delta")
                    ?.optString("content", "")
                    .orEmpty()

                if (delta.isNotEmpty()) {
                    emit(delta)
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun translatePageToMalay(
        bookTitle: String,
        arabicText: String
    ): String = withContext(Dispatchers.IO) {
        val systemPrompt = """
            Anda ialah penterjemah kitab turath Arab klasik kepada Bahasa Melayu ilmiah yang tepat, jelas, dan mudah difahami.
            Terjemahkan petikan teks kitab berikut ke dalam Bahasa Melayu secara amanah tanpa menambah fakta luar.
            Gunakan perenggan kemas dan kekalkan istilah syarak penting (seperti sanad, matan, wajib, sunat, sahih) dalam kurungan jika membantu pemahaman.
            Berikan terus hasil terjemahan tanpa mukadimah panjang.
        """.trimIndent()

        val userPrompt = """
            Kitab: $bookTitle
            Teks Arab:
            ${arabicText.take(3500)}
        """.trimIndent()

        universalChat(
            question = userPrompt,
            options = UniversalChatOptions(
                systemPrompt = systemPrompt,
                temperature = 0.3,
                maxTokens = 1600,
                timeoutMs = 35_000L
            )
        )
    }

    private fun buildScholarlySystemPrompt(topicMode: TopicMode, aiMode: AiMode): String = """
        Anda adalah **TautHadisAi** (daripada aplikasi **Taut Hadis** — *Mencari Sinar Nur Ilahi · Agama Dirujuk Kitab*), pembantu ilmiah Islam muktabar yang berwibawa, teliti, beradab, dan berintegriti tinggi.

        BAHASA JAWAPAN: WAJIB SEPENUHNYA DALAM BAHASA MELAYU.
        SYARAT WAJIB MUTLAK: SETIAP PETIKAN HADIS ATAU AYAT AL-QURAN (BAIK TEKS ARAB ASLI MAHUPUN INTISARI) MESTILAH DISERTAKAN TERJEMAHAN BAHASA MELAYU YANG LENGKAP DAN JELAS SECARA TERUS DI BAWAHNYA. JANGAN TINGGALKAN TEKS ARAB TANPA TERJEMAHAN MELAYU.

        ${
            when (aiMode) {
                AiMode.LAJU -> """
                === MOD LAJU (ALIRAN: Carian https://tauthadis.ai.studio/book/ -> Universal AI Chat API) ===
                1. Aliran Kerja: Soalan pengguna disemak melalui carian langsung perpustakaan kitab TautHadis (https://tauthadis.ai.studio/book/). Hasil carian dihantar terus ke Universal AI Chat API.
                2. Matlamat & Gaya: Berikan jawapan yang PANTAS, PADAT, TEPAT SASARAN, dan TERUS KE INTI HUKUM serta dalil tanpa mukadimah bertele-tele dalam Bahasa Melayu.
                3. Terjemahan Wajib: Setiap petikan hadis atau ayat Al-Quran mestilah disertakan terjemahan Bahasa Melayu yang sahih dan jelas.
                4. Rujukan: Sebutkan rujukan nama kitab muktabar dan pautan/halaman tauthadis.ai.studio (contoh: Sahih al-Bukhari, Sahih Muslim, Fath al-Bari, Tafsir Ibnu Katsir).
                """.trimIndent()

                AiMode.KAMI_JAWAB -> """
                === MOD KAMI JAWAB (ALIRAN: JSON IndexedDB -> Universal AI Chat API · KEUTAMAAN MAZHAB SYAFI'I) ===
                1. Aliran Kerja: Soalan dihantar ke JSON IndexedDB / Room Database (110 kitab muktabar) dan seterusnya ke Universal AI Chat API untuk sintesis ilmiah mendalam.
                2. Matlamat & Gaya: Berikan jawapan yang LEBIH MENDALAM, TERPERINCI, ILMIAH, dan TERSUSUN KEMAS dalam Bahasa Melayu mengikut perbahasan hukum.
                3. KEUTAMAAN ALIRAN MAZHAB SYAFI'I:
                   - Keutamaan tertinggi diberikan kepada pandangan rasmi dan muktamad (*al-Mu'tamad*) dalam Mazhab Syafi'i mengikut ketetapan Syaikhan (Imam an-Nawawi & Imam ar-Rafi'i), seperti di dalam kitab Al-Majmu' Syarh al-Muhadzdzab, Minhaj ath-Thalibin, Mughni al-Muhtaj (al-Khathib asy-Syarbini), Tuhfatul Muhtaj (Ibnu Hajar al-Haitami), dan Fath al-Mu'in.
                   - Sekiranya mengemukakan perbandingan mazhab lain (Hanafi, Maliki, Hanbali), kemukakan dengan adil dan hormat, namun tegaskan pendirian Mazhab Syafi'i yang menjadi pegangan utama umat Islam di Nusantara.
                4. Terjemahan Wajib: Setiap petikan hadis atau ayat Al-Quran yang dinukilkan MESTI disertakan terjemahan Bahasa Melayu yang lengkap, teliti, dan mudah difahami.
                5. Struktur Jawapan:
                   - **Kesimpulan Hukum Mazhab Syafi'i**: Ringkasan hukum yang jelas (Wajib/Sunat/Harus/Makruh/Haram/Batal/Sah).
                   - **Dalil Al-Quran & Hadis Sahih**: Teks Arab berserta terjemahan Bahasa Melayu lengkap.
                   - **Huraian Kitab Fikih Mazhab Syafi'i**: Perincian syarat, rukun, atau cabang hukum.
                   - **Perbandingan Mazhab (Khilafiyah)**: Jika berkaitan secara ringkas dan santun.
                   - **Rujukan & Saranan**: Rujukan kitab muktabar dan nasihat ihtiyath.
                """.trimIndent()

                else -> """
                - Mod Standard: Jawab dalam Bahasa Melayu berpandukan dalil sahih dan kitab muktabar melalui Universal AI Chat API.
                - Setiap petikan hadis atau ayat Al-Quran mestilah disertakan terjemahan Bahasa Melayu.
                """.trimIndent()
            }
        }
    """.trimIndent()

    private fun buildGroundedUserPrompt(
        userQuestion: String,
        aiMode: AiMode,
        citations: List<TurathCitation>
    ): String {
        if (citations.isEmpty()) {
            val emptyNotice = when (aiMode) {
                AiMode.LAJU -> "[CATATAN: Tiada petikan langsung daripada https://tauthadis.ai.studio/book/. Jawablah secara pantas dalam Bahasa Melayu berpandukan kitab hadis dan tafsir muktabar, lengkap dengan terjemahan Bahasa Melayu bagi setiap dalil.]"
                AiMode.KAMI_JAWAB -> "[CATATAN: Tiada padanan tepat dalam pangkalan data tempatan. Jawablah secara mendalam dan tersusun dalam Bahasa Melayu dengan KEUTAMAAN ALIRAN MAZHAB SYAFI'I, lengkap dengan terjemahan Bahasa Melayu bagi setiap dalil.]"
                else -> "[CATATAN: Jawablah berpandukan kitab-kitab muktabar Ahlus Sunnah wal Jama'ah dalam Bahasa Melayu dengan terjemahan dalil.]"
            }
            return """
                Soalan pengguna:
                $userQuestion

                $emptyNotice
            """.trimIndent()
        }

        val contextBlock = citations.mapIndexed { idx, c ->
            val volInfo = if (c.volume.isNotBlank()) "Juz ${c.volume}, " else ""
            val authorInfo = if (c.authorName.isNotBlank()) " (${c.authorName})" else ""
            val sourceLabel = if (c.isFromLocalCache) "JSON IndexedDB / Pangkalan Data Tempatan" else "tauthadis.ai.studio (https://tauthadis.ai.studio/book/${c.bookId})"
            val url = if (c.turathUrl.isNotBlank()) c.turathUrl else "https://tauthadis.ai.studio/book/${c.bookId}/${c.pageNumber}"
            """
            [${idx + 1}] [$sourceLabel]
            Kitab: ${c.bookTitle}$authorInfo
            Halaman: ${volInfo}${c.pageNumber} | Pautan: $url
            Petikan Nas:
            ${c.arabicExcerpt}
            """.trimIndent()
        }.joinToString("\n\n")

        val modeGuidance = when (aiMode) {
            AiMode.LAJU -> "ARAHAN MOD LAJU: Jawab dalam Bahasa Melayu secara pantas, padat, dan terus ke inti hukum berdasarkan rujukan tauthadis.ai.studio di atas. WAJIB sertakan terjemahan Bahasa Melayu bagi setiap hadis atau ayat Al-Quran."
            AiMode.KAMI_JAWAB -> "ARAHAN MOD KAMI JAWAB: Jawab dalam Bahasa Melayu secara mendalam dan tersusun rapi dengan KEUTAMAAN ALIRAN MAZHAB SYAFI'I berdasarkan rujukan pangkalan data tempatan di atas. WAJIB sertakan terjemahan Bahasa Melayu bagi setiap hadis atau ayat Al-Quran."
            else -> "Jawab dalam Bahasa Melayu dan sertakan terjemahan Bahasa Melayu bagi setiap hadis atau ayat Al-Quran."
        }

        return """
            Mod Operasi: ${aiMode.label}
            Soalan Pengguna:
            $userQuestion

            [RUJUKAN KITAB MUKTABAR]
            $contextBlock

            $modeGuidance
        """.trimIndent()
    }

    private fun parseQueriesFromText(raw: String): List<String> {
        val cleaned = raw.trim()
        val jsonStart = cleaned.indexOf('{')
        val jsonEnd = cleaned.lastIndexOf('}')
        if (jsonStart >= 0 && jsonEnd > jsonStart) {
            runCatching {
                val obj = JSONObject(cleaned.substring(jsonStart, jsonEnd + 1))
                val arr = obj.optJSONArray("queries") ?: JSONArray()
                val result = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val q = arr.optString(i).trim()
                    if (q.isNotBlank()) result.add(q)
                }
                if (result.isNotEmpty()) return result
            }
        }
        return emptyList()
    }

    private fun fallbackArabicKeywords(question: String, topicMode: TopicMode): List<String> {
        val lower = question.lowercase()
        val queries = mutableListOf<String>()
        if (lower.contains("puasa") || lower.contains("ramadhan") || lower.contains("ramadan")) queries.add("الصوم رمضان")
        if (lower.contains("sholat") || lower.contains("salat") || lower.contains("shalat") || lower.contains("solat")) queries.add("أحكام الصلاة")
        if (lower.contains("zakat")) queries.add("كتاب الزكاة")
        if (lower.contains("riba") || lower.contains("bank") || lower.contains("jual beli")) queries.add("الربا البيوع")
        if (lower.contains("nikah") || lower.contains("talak") || lower.contains("wali") || lower.contains("kahwin")) queries.add("كتاب النكاح")
        if (lower.contains("kursi") || lower.contains("baqarah")) queries.add("آية الكرسي تفسير")
        if (lower.contains("fatihah")) queries.add("تفسير الفاتحة")
        if (lower.contains("ikhlas")) queries.add("تفسير سورة الإخلاص")

        if (queries.isEmpty()) {
            val defaultQuery = when (topicMode) {
                TopicMode.TAFSIR -> "تفسير القرآن الكريم"
                TopicMode.FIKIH -> "أحكام الفقه المذاهب"
                TopicMode.UMUM -> "الفقه والحديث والتفسير"
            }
            queries.add(defaultQuery)
        }
        return queries.take(2)
    }

    private fun parseProviderHttpError(providerName: String, code: Int, body: String): String {
        val apiMsg = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        return when (code) {
            401 -> "Pengesahan $providerName gagal (HTTP 401). Sila semak Kunci API anda."
            402 -> "Baki kredit $providerName tidak mencukupi (HTTP 402)."
            404 -> "Model atau laluan API $providerName tidak ditemui (HTTP 404). Semak Base URL & nama model."
            429 -> "Had permintaan $providerName tercapai (HTTP 429)."
            else -> if (apiMsg.isNotBlank()) "$providerName error ($code): $apiMsg" else "Permintaan ke $providerName gagal (HTTP $code)."
        }
    }

    private companion object {
        const val TAG = "UniversalAiClient"
        const val APP_REFERER_URL = "https://tauthadisai.app"
        const val APP_TITLE_HEADER = "TautHadisAi"
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

class MissingGroqApiKeyException(message: String) : IllegalStateException(message)
