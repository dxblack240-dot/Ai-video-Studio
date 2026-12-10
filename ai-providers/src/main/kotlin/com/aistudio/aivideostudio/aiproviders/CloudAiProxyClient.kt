package com.aistudio.aivideostudio.aiproviders

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.aistudio.aivideostudio.domain.model.AspectRatioPreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

data class GeneratedVideoResult(
    val file: File,
    val uriString: String,
    val durationUs: Long,
    val providerId: String,
    val jobId: String
)

data class GeneratedMusicResult(
    val file: File,
    val uriString: String,
    val durationUs: Long,
    val waveformPeaks: List<Float>,
    val providerId: String
)

data class GeneratedSfxResult(
    val file: File,
    val uriString: String,
    val durationUs: Long,
    val waveformPeaks: List<Float>,
    val providerId: String
)

@Serializable
private data class VideoGenerateRequestPayload(
    val providerId: String,
    val model: String,
    val prompt: String,
    val aspectRatio: String,
    val durationSeconds: Int,
    val referenceImageBase64: String? = null,
    val referenceImageMimeType: String? = null
)

@Serializable
private data class MusicGenerateRequestPayload(
    val providerId: String,
    val model: String,
    val prompt: String,
    val genre: String,
    val mood: String,
    val instrumentalOnly: Boolean,
    val durationSeconds: Int
)

@Serializable
private data class SfxGenerateRequestPayload(
    val providerId: String,
    val model: String,
    val prompt: String,
    val category: String,
    val durationSeconds: Int
)

@Serializable
private data class ElevenLabsTtsRequestPayload(
    val model: String,
    val text: String,
    val languageCode: String,
    val voiceGender: String,
    val characterStyle: String,
    val speed: Float
)

@Serializable
private data class CloudJobResponse(
    val jobId: String = "",
    val status: String = "",
    val progressPercent: Int = 0,
    val stageMessage: String? = null,
    val outputUrl: String? = null,
    val mimeType: String? = null,
    val errorMessage: String? = null
)

/**
 * Authenticated HTTP client communicating with the user's configured backend proxy.
 * Never embeds third-party secret keys in the APK; uses Firebase Auth ID tokens when available.
 */
class CloudAiProxyClient(
    private val context: Context,
    private val idTokenProvider: suspend () -> String? = { null }
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        require(trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            "Backend Proxy URL belum dikonfigurasi. Atur URL backend (https://...) di Settings terlebih dahulu."
        }
        return trimmed
    }

    suspend fun pingHealth(proxyBaseUrl: String): Pair<Boolean, String> {
        OnlineAiUtils.requireOnline(context)
        val baseUrl = normalizeBaseUrl(proxyBaseUrl)
        val token = runCatching { idTokenProvider() }.getOrNull()
        return withContext(Dispatchers.IO) {
            try {
                val reqBuilder = Request.Builder().url("$baseUrl/health").get()
                if (!token.isNullOrBlank()) {
                    reqBuilder.header("Authorization", "Bearer $token")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        true to "Backend proxy online (HTTP ${resp.code})."
                    } else {
                        false to "Backend proxy merespons HTTP ${resp.code}."
                    }
                }
            } catch (e: Exception) {
                false to "Gagal terhubung ke backend proxy: ${e.localizedMessage ?: "timeout"}"
            }
        }
    }

    suspend fun generateVideoAsync(
        proxyBaseUrl: String,
        providerId: String,
        prompt: String,
        aspectRatio: AspectRatioPreset,
        durationSeconds: Int,
        referenceImageFile: File? = null,
        outputDir: File,
        onProgress: (percent: Int, stage: String) -> Unit
    ): GeneratedVideoResult {
        OnlineAiUtils.requireOnline(context)
        val baseUrl = normalizeBaseUrl(proxyBaseUrl)
        val modelId = when (providerId) {
            "gemini_omni_video_proxy" -> "gemini-omni-1.2-flash"
            "runway_gen45_proxy" -> "gen4_turbo"
            "kling_fal_proxy" -> "kling-v3"
            else -> providerId
        }

        val (refB64, refMime) = withContext(Dispatchers.IO) {
            if (referenceImageFile != null && referenceImageFile.exists()) {
                val bytes = referenceImageFile.readBytes()
                Base64.encodeToString(bytes, Base64.NO_WRAP) to "image/png"
            } else {
                null to null
            }
        }

        val payload = VideoGenerateRequestPayload(
            providerId = providerId,
            model = modelId,
            prompt = prompt,
            aspectRatio = when (aspectRatio) {
                AspectRatioPreset.LANDSCAPE_16_9 -> "16:9"
                AspectRatioPreset.PORTRAIT_9_16 -> "9:16"
                AspectRatioPreset.SQUARE_1_1 -> "1:1"
            },
            durationSeconds = durationSeconds.coerceIn(3, 15),
            referenceImageBase64 = refB64,
            referenceImageMimeType = refMime
        )

        onProgress(5, "Mengirim job ke $modelId...")
        val job = postJsonForJob(
            url = "$baseUrl/v1/video/generate",
            bodyJson = json.encodeToString(VideoGenerateRequestPayload.serializer(), payload)
        )

        val completedJob = if (job.status.equals("SUCCEEDED", ignoreCase = true) && !job.outputUrl.isNullOrBlank()) {
            job
        } else {
            pollJobUntilDone(
                baseUrl = baseUrl,
                jobId = job.jobId,
                onProgress = onProgress
            )
        }

        val downloadUrl = completedJob.outputUrl
            ?: throw IllegalStateException("Server tidak mengembalikan URL video hasil generasi.")

        onProgress(92, "Mengunduh MP4 hasil generasi...")
        val outFile = downloadFile(
            url = resolveUrl(baseUrl, downloadUrl),
            outputDir = outputDir,
            prefix = "ai_video",
            extension = "mp4"
        )
        val durationUs = probeVideoDurationUs(outFile, durationSeconds)
        onProgress(100, "Selesai")

        return GeneratedVideoResult(
            file = outFile,
            uriString = Uri.fromFile(outFile).toString(),
            durationUs = durationUs,
            providerId = providerId,
            jobId = completedJob.jobId
        )
    }

    suspend fun generateMusic(
        proxyBaseUrl: String,
        providerId: String,
        prompt: String,
        genre: String,
        mood: String,
        instrumentalOnly: Boolean,
        durationSeconds: Int,
        outputDir: File,
        onProgress: (percent: Int, stage: String) -> Unit
    ): GeneratedMusicResult {
        OnlineAiUtils.requireOnline(context)
        val baseUrl = normalizeBaseUrl(proxyBaseUrl)
        val modelId = if (durationSeconds <= 30) "lyria-3-clip-preview" else "lyria-3.5"
        val payload = MusicGenerateRequestPayload(
            providerId = providerId,
            model = modelId,
            prompt = prompt,
            genre = genre,
            mood = mood,
            instrumentalOnly = instrumentalOnly,
            durationSeconds = durationSeconds.coerceIn(10, 90)
        )

        onProgress(15, "Membuat musik via $modelId...")
        val outFile = postJsonForAudioOrJob(
            baseUrl = baseUrl,
            endpoint = "$baseUrl/v1/music/generate",
            bodyJson = json.encodeToString(MusicGenerateRequestPayload.serializer(), payload),
            outputDir = outputDir,
            filePrefix = "lyria_music",
            onProgress = onProgress
        )
        val (durUs, peaks) = withContext(Dispatchers.IO) {
            OnlineAiUtils.extractAudioDurationAndPeaks(outFile, durationSeconds)
        }
        return GeneratedMusicResult(
            file = outFile,
            uriString = Uri.fromFile(outFile).toString(),
            durationUs = durUs,
            waveformPeaks = peaks,
            providerId = providerId
        )
    }

    suspend fun generateSoundEffect(
        proxyBaseUrl: String,
        providerId: String,
        prompt: String,
        category: String,
        durationSeconds: Int,
        outputDir: File,
        onProgress: (percent: Int, stage: String) -> Unit
    ): GeneratedSfxResult {
        OnlineAiUtils.requireOnline(context)
        val baseUrl = normalizeBaseUrl(proxyBaseUrl)
        val payload = SfxGenerateRequestPayload(
            providerId = providerId,
            model = "eleven_text_to_sound_v3",
            prompt = prompt,
            category = category,
            durationSeconds = durationSeconds.coerceIn(1, 30)
        )

        onProgress(20, "Menghasilkan SFX via ElevenLabs SFX v3...")
        val outFile = postJsonForAudioOrJob(
            baseUrl = baseUrl,
            endpoint = "$baseUrl/v1/sfx/generate",
            bodyJson = json.encodeToString(SfxGenerateRequestPayload.serializer(), payload),
            outputDir = outputDir,
            filePrefix = "eleven_sfx",
            onProgress = onProgress
        )
        val (durUs, peaks) = withContext(Dispatchers.IO) {
            OnlineAiUtils.extractAudioDurationAndPeaks(outFile, durationSeconds)
        }
        return GeneratedSfxResult(
            file = outFile,
            uriString = Uri.fromFile(outFile).toString(),
            durationUs = durUs,
            waveformPeaks = peaks,
            providerId = providerId
        )
    }

    suspend fun generateElevenLabsTts(
        proxyBaseUrl: String,
        scriptText: String,
        languageCode: String,
        voiceGender: String,
        characterStyle: String,
        speed: Float,
        outputDir: File
    ): GeneratedSpeechResult {
        OnlineAiUtils.requireOnline(context)
        val baseUrl = normalizeBaseUrl(proxyBaseUrl)
        val payload = ElevenLabsTtsRequestPayload(
            model = "eleven_v4",
            text = scriptText,
            languageCode = languageCode,
            voiceGender = voiceGender,
            characterStyle = characterStyle,
            speed = speed.coerceIn(0.7f, 1.3f)
        )
        val outFile = postJsonForAudioOrJob(
            baseUrl = baseUrl,
            endpoint = "$baseUrl/v1/tts/elevenlabs",
            bodyJson = json.encodeToString(ElevenLabsTtsRequestPayload.serializer(), payload),
            outputDir = outputDir,
            filePrefix = "eleven_vo",
            onProgress = { _, _ -> }
        )
        val (durUs, peaks) = withContext(Dispatchers.IO) {
            OnlineAiUtils.extractAudioDurationAndPeaks(outFile, 5)
        }
        return GeneratedSpeechResult(
            file = outFile,
            uriString = Uri.fromFile(outFile).toString(),
            durationUs = durUs,
            waveformPeaks = peaks,
            engineUsed = "ElevenLabs v4"
        )
    }

    private suspend fun postJsonForJob(url: String, bodyJson: String): CloudJobResponse {
        val token = runCatching { idTokenProvider() }.getOrNull()
        return withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(url)
                .post(bodyJson.toRequestBody(jsonMediaType))
                .apply {
                    if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
                }
                .build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw mapHttpError(resp.code, raw)
                }
                json.decodeFromString(CloudJobResponse.serializer(), raw)
            }
        }
    }

    private suspend fun postJsonForAudioOrJob(
        baseUrl: String,
        endpoint: String,
        bodyJson: String,
        outputDir: File,
        filePrefix: String,
        onProgress: (percent: Int, stage: String) -> Unit
    ): File {
        val token = runCatching { idTokenProvider() }.getOrNull()
        val directOrJob: Any = withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(endpoint)
                .post(bodyJson.toRequestBody(jsonMediaType))
                .apply {
                    if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
                }
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    throw mapHttpError(resp.code, err)
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("audio/") || contentType.contains("octet-stream")) {
                    outputDir.mkdirs()
                    val ext = if (contentType.contains("wav")) "wav" else "mp3"
                    val target = File(outputDir, "${filePrefix}_${UUID.randomUUID().toString().take(8)}.$ext")
                    resp.body?.byteStream()?.use { input ->
                        FileOutputStream(target).use { output -> input.copyTo(output) }
                    } ?: error("Server mengembalikan stream audio kosong.")
                    target
                } else {
                    val raw = resp.body?.string().orEmpty()
                    json.decodeFromString(CloudJobResponse.serializer(), raw)
                }
            }
        }

        if (directOrJob is File) return directOrJob

        val job = directOrJob as CloudJobResponse
        val completed = if (job.status.equals("SUCCEEDED", ignoreCase = true) && !job.outputUrl.isNullOrBlank()) {
            job
        } else {
            pollJobUntilDone(baseUrl, job.jobId, onProgress)
        }
        val audioUrl = completed.outputUrl
            ?: throw IllegalStateException("Server tidak mengembalikan URL audio.")
        val ext = if (completed.mimeType?.contains("wav", ignoreCase = true) == true) "wav" else "mp3"
        return downloadFile(resolveUrl(baseUrl, audioUrl), outputDir, filePrefix, ext)
    }

    private suspend fun pollJobUntilDone(
        baseUrl: String,
        jobId: String,
        onProgress: (percent: Int, stage: String) -> Unit
    ): CloudJobResponse {
        require(jobId.isNotBlank()) { "Job ID tidak valid dari server." }
        val maxAttempts = 120 // ~5 menit dengan interval 2.5 detik
        try {
            for (attempt in 0 until maxAttempts) {
                currentCoroutineContext().ensureActive()
                val token = runCatching { idTokenProvider() }.getOrNull()
                val statusResp = withContext(Dispatchers.IO) {
                    val req = Request.Builder()
                        .url("$baseUrl/v1/jobs/$jobId")
                        .get()
                        .apply {
                            if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
                        }
                        .build()
                    client.newCall(req).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) throw mapHttpError(resp.code, raw)
                        json.decodeFromString(CloudJobResponse.serializer(), raw)
                    }
                }
                val pct = statusResp.progressPercent.coerceIn(10, 90)
                val msg = statusResp.stageMessage ?: "Memproses di cloud ($pct%)..."
                onProgress(pct, msg)

                when (statusResp.status.uppercase()) {
                    "SUCCEEDED", "COMPLETED" -> return statusResp
                    "FAILED", "ERROR" -> throw IllegalStateException(
                        statusResp.errorMessage ?: "Generasi cloud gagal di server."
                    )
                    "CANCELLED" -> throw CancellationException("Generasi dibatalkan oleh server.")
                }
                delay(2_500L)
            }
            throw IllegalStateException("Timeout menunggu hasil generasi cloud (job $jobId).")
        } catch (e: CancellationException) {
            // Best-effort cancel notification on backend
            runCatching {
                withContext(Dispatchers.IO) {
                    val token = idTokenProvider()
                    val cancelReq = Request.Builder()
                        .url("$baseUrl/v1/jobs/$jobId/cancel")
                        .post("{}".toRequestBody(jsonMediaType))
                        .apply {
                            if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
                        }
                        .build()
                    client.newCall(cancelReq).execute().close()
                }
            }
            throw e
        }
    }

    private suspend fun downloadFile(
        url: String,
        outputDir: File,
        prefix: String,
        extension: String
    ): File = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val outFile = File(outputDir, "${prefix}_${UUID.randomUUID().toString().take(8)}.$extension")
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw mapHttpError(resp.code, "Gagal mengunduh media hasil AI (HTTP ${resp.code}).")
            }
            resp.body?.byteStream()?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            } ?: error("File media kosong saat diunduh.")
        }
        if (!outFile.exists() || outFile.length() == 0L) {
            error("File unduhan tidak valid atau kosong.")
        }
        outFile
    }

    private fun resolveUrl(baseUrl: String, maybeRelative: String): String =
        if (maybeRelative.startsWith("http://") || maybeRelative.startsWith("https://")) {
            maybeRelative
        } else {
            "$baseUrl/${maybeRelative.trimStart('/')}"
        }

    private fun probeVideoDurationUs(file: File, fallbackSec: Int): Long {
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            if (ms != null && ms > 0L) ms * 1_000L else fallbackSec * 1_000_000L
        } catch (_: Exception) {
            fallbackSec * 1_000_000L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun mapHttpError(code: Int, rawBody: String): IllegalStateException {
        val detail = rawBody.take(180).ifBlank { "HTTP $code" }
        val userMsg = when (code) {
            401, 403 -> "Autentikasi backend ditolak (HTTP $code). Pastikan Anda sudah login dan token valid."
            402, 429 -> "Kuota atau rate limit API tercapai (HTTP $code). Coba lagi nanti atau periksa billing API."
            in 500..599 -> "Server AI mengalami gangguan sementara (HTTP $code). Silakan coba lagi."
            else -> "Permintaan API gagal (HTTP $code): $detail"
        }
        return IllegalStateException(userMsg)
    }
}
