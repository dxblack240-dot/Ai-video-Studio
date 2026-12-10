package com.aistudio.aivideostudio.aiproviders

import android.content.Context
import com.aistudio.aivideostudio.domain.model.VoiceboxGenerationResult
import com.aistudio.aivideostudio.domain.model.VoiceboxHealthInfo
import com.aistudio.aivideostudio.domain.model.VoiceboxProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * REST client for Voicebox open-source AI voice studio server
 * (https://github.com/jamiepine/voicebox).
 *
 * Connects over HTTP/HTTPS to a user-configured Voicebox server for:
 * - Server health & model readiness (`GET /health`)
 * - Voice profile listing, creation & deletion (`GET/POST/DELETE /profiles`)
 * - Zero-shot voice cloning sample upload (`POST /profiles/{id}/samples`)
 * - Multi-engine TTS generation & audio download (`POST /generate`, `GET /audio/{id}`)
 */
class VoiceboxClient(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) {
            throw IllegalStateException("URL Server Voicebox belum dikonfigurasi di Settings.")
        }
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            throw IllegalStateException("URL Server Voicebox harus diawali http:// atau https://.")
        }
        return trimmed
    }

    private fun ensureOnline() {
        if (!OnlineAiUtils.isInternetAvailable(context)) {
            throw IOException("Tidak ada koneksi jaringan aktif untuk menghubungi server Voicebox.")
        }
    }

    suspend fun checkHealth(baseUrl: String): VoiceboxHealthInfo = withContext(Dispatchers.IO) {
        ensureOnline()
        val root = normalizeBaseUrl(baseUrl)
        val req = Request.Builder().url("$root/health").get().build()
        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return@withContext VoiceboxHealthInfo(
                    isReachable = false,
                    status = "HTTP ${resp.code}",
                    detail = bodyStr.take(160).ifBlank { "Server Voicebox mengembalikan error." }
                )
            }
            val obj = runCatching { json.parseToJsonElement(bodyStr).jsonObject }.getOrNull()
            VoiceboxHealthInfo(
                isReachable = true,
                status = obj?.get("status")?.jsonPrimitive?.contentOrNull ?: "ok",
                gpuAvailable = obj?.get("gpu_available")?.jsonPrimitive?.booleanOrNull ?: false,
                modelLoaded = obj?.get("model_loaded")?.jsonPrimitive?.booleanOrNull ?: false,
                detail = obj?.get("backend_type")?.jsonPrimitive?.contentOrNull
                    ?: obj?.get("model_size")?.jsonPrimitive?.contentOrNull
                    ?: "Connected"
            )
        }
    }

    suspend fun listProfiles(baseUrl: String): List<VoiceboxProfile> = withContext(Dispatchers.IO) {
        ensureOnline()
        val root = normalizeBaseUrl(baseUrl)
        val req = Request.Builder().url("$root/profiles").get().build()
        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("Gagal memuat profil Voicebox (HTTP ${resp.code}): ${bodyStr.take(160)}")
            }
            val arr: JsonArray = json.parseToJsonElement(bodyStr).jsonArray
            arr.mapNotNull { elem ->
                runCatching { parseProfile(elem.jsonObject) }.getOrNull()
            }
        }
    }

    suspend fun createProfile(
        baseUrl: String,
        name: String,
        description: String? = null,
        language: String = "en",
        voiceType: String = "cloned",
        designPrompt: String? = null,
        defaultEngine: String? = null
    ): VoiceboxProfile = withContext(Dispatchers.IO) {
        ensureOnline()
        val root = normalizeBaseUrl(baseUrl)
        val payload = buildJsonObject {
            put("name", JsonPrimitive(name.trim()))
            if (!description.isNullOrBlank()) put("description", JsonPrimitive(description.trim()))
            put("language", JsonPrimitive(language))
            put("voice_type", JsonPrimitive(voiceType))
            if (!designPrompt.isNullOrBlank()) put("design_prompt", JsonPrimitive(designPrompt.trim()))
            if (!defaultEngine.isNullOrBlank()) put("default_engine", JsonPrimitive(defaultEngine.trim()))
        }
        val req = Request.Builder()
            .url("$root/profiles")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("Gagal membuat profil Voicebox (HTTP ${resp.code}): ${bodyStr.take(200)}")
            }
            parseProfile(json.parseToJsonElement(bodyStr).jsonObject)
        }
    }

    suspend fun uploadProfileSample(
        baseUrl: String,
        profileId: String,
        audioFile: File,
        referenceText: String
    ) = withContext(Dispatchers.IO) {
        ensureOnline()
        val root = normalizeBaseUrl(baseUrl)
        val mediaType = when (audioFile.extension.lowercase()) {
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "ogg" -> "audio/ogg"
            else -> "audio/wav"
        }.toMediaType()

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", audioFile.name, audioFile.asRequestBody(mediaType))
            .addFormDataPart("reference_text", referenceText.trim())
            .build()

        val req = Request.Builder()
            .url("$root/profiles/$profileId/samples")
            .post(multipart)
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val err = resp.body?.string().orEmpty()
                throw IOException("Gagal mengunggah sampel suara (HTTP ${resp.code}): ${err.take(200)}")
            }
        }
    }

    suspend fun deleteProfile(baseUrl: String, profileId: String) = withContext(Dispatchers.IO) {
        ensureOnline()
        val root = normalizeBaseUrl(baseUrl)
        val req = Request.Builder().url("$root/profiles/$profileId").delete().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val err = resp.body?.string().orEmpty()
                throw IOException("Gagal menghapus profil Voicebox (HTTP ${resp.code}): ${err.take(160)}")
            }
        }
    }

    suspend fun generateSpeech(
        baseUrl: String,
        profileId: String,
        text: String,
        language: String = "en",
        engine: String? = "qwen",
        instruct: String? = null,
        outputDir: File
    ): VoiceboxGenerationResult = withContext(Dispatchers.IO) {
        ensureOnline()
        val root = normalizeBaseUrl(baseUrl)
        val payload = buildJsonObject {
            put("profile_id", JsonPrimitive(profileId))
            put("text", JsonPrimitive(text.trim()))
            put("language", JsonPrimitive(language))
            if (!engine.isNullOrBlank()) put("engine", JsonPrimitive(engine))
            if (!instruct.isNullOrBlank()) put("instruct", JsonPrimitive(instruct.trim()))
        }

        val genReq = Request.Builder()
            .url("$root/generate")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val genObj = httpClient.newCall(genReq).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("Voicebox TTS gagal (HTTP ${resp.code}): ${bodyStr.take(220)}")
            }
            json.parseToJsonElement(bodyStr).jsonObject
        }

        val generationId = genObj["id"]?.jsonPrimitive?.contentOrNull
            ?: throw IOException("Respons Voicebox tidak menyertakan generation ID.")
        val reportedDurationSec = genObj["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0

        outputDir.mkdirs()
        val outFile = File(outputDir, "voicebox_${generationId}.wav")
        val audioReq = Request.Builder().url("$root/audio/$generationId").get().build()
        httpClient.newCall(audioReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Gagal mengunduh audio Voicebox (HTTP ${resp.code}).")
            }
            val bytes = resp.body?.bytes() ?: throw IOException("Audio Voicebox kosong.")
            outFile.writeBytes(bytes)
        }

        val fallbackDurationSec = reportedDurationSec.toInt().coerceAtLeast(1)
        val (measuredDurationUs, peaks) = OnlineAiUtils.extractAudioDurationAndPeaks(outFile, fallbackDurationSec)
        val measuredDurationMs = (measuredDurationUs / 1_000L)
            .takeIf { it > 0L }
            ?: (reportedDurationSec * 1000.0).toLong().coerceAtLeast(1000L)

        VoiceboxGenerationResult(
            generationId = generationId,
            profileId = profileId,
            text = text,
            language = language,
            localAudioFilePath = outFile.absolutePath,
            durationMs = measuredDurationMs,
            waveformPeaks = peaks,
            engine = genObj["engine"]?.jsonPrimitive?.contentOrNull ?: engine
        )
    }

    private fun parseProfile(obj: JsonObject): VoiceboxProfile {
        return VoiceboxProfile(
            id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "",
            name = obj["name"]?.jsonPrimitive?.contentOrNull ?: "Unnamed Voice",
            description = obj["description"]?.jsonPrimitive?.contentOrNull,
            language = obj["language"]?.jsonPrimitive?.contentOrNull ?: "en",
            voiceType = obj["voice_type"]?.jsonPrimitive?.contentOrNull ?: "cloned",
            defaultEngine = obj["default_engine"]?.jsonPrimitive?.contentOrNull
        )
    }
}
