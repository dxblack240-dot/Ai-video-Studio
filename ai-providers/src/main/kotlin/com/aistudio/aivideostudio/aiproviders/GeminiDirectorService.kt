package com.aistudio.aivideostudio.aiproviders

import com.aistudio.aivideostudio.domain.model.CameraMotionType
import com.aistudio.aivideostudio.domain.model.ProceduralBackgroundMode
import com.aistudio.aivideostudio.domain.model.ProductionMode
import com.aistudio.aivideostudio.domain.model.StoryboardProject
import com.aistudio.aivideostudio.domain.model.StoryboardScene
import com.aistudio.aivideostudio.domain.model.TextAnimationType
import com.aistudio.aivideostudio.domain.model.VisualMotif
import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
private data class DirectorStoryboardDto(
    val filmTitle: String,
    val logline: String,
    val scenes: List<DirectorSceneDto>
)

@Serializable
private data class DirectorSceneDto(
    val title: String,
    val narrationText: String,
    val visualPrompt: String,
    val cameraMovement: String,
    val durationSec: Int,
    val sfxCue: String = "",
    val backgroundMode: String = ProceduralBackgroundMode.GRADIENT_ORBS.id,
    val textAnimation: String = TextAnimationType.FADE_UP.name,
    val visualMotif: String = VisualMotif.CINEMATIC_BARS.id
)

/**
 * Gemini 4 Hydrogen AI Film Director backed by Firebase AI Logic with structured JSON streaming
 * and automatic transient failover to Gemini 3.5 Flash-Lite.
 */
class GeminiDirectorService(private val context: Context? = null) {

    private val json = Json { ignoreUnknownKeys = true }

    private val cameraEnum = CameraMotionType.entries.map { it.name }
    private val backgroundEnum = ProceduralBackgroundMode.entries.map { it.id }
    private val textAnimEnum = TextAnimationType.entries.map { it.name }
    private val motifEnum = VisualMotif.entries.map { it.id }

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "filmTitle" to Schema.string(description = "Cinematic short film title"),
            "logline" to Schema.string(description = "Concise 1-sentence director summary"),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short scene title"),
                        "narrationText" to Schema.string(description = "Spoken voice-over narration in requested language"),
                        "visualPrompt" to Schema.string(description = "Detailed cinematic frame & lighting description"),
                        "cameraMovement" to Schema.enumeration(cameraEnum, description = "Camera motion preset"),
                        "durationSec" to Schema.integer(description = "Scene duration in seconds (3 to 20)"),
                        "sfxCue" to Schema.string(description = "Sound effect cue such as Deep Sub Boom or Whoosh"),
                        "backgroundMode" to Schema.enumeration(backgroundEnum, description = "Procedural background shader/visual generator"),
                        "textAnimation" to Schema.enumeration(textAnimEnum, description = "Kinetic typography animation preset"),
                        "visualMotif" to Schema.enumeration(motifEnum, description = "Frame overlay motif such as 2.39:1 bars or HUD reticle")
                    ),
                    optionalProperties = listOf("sfxCue", "backgroundMode", "textAnimation", "visualMotif")
                ),
                description = "Ordered list of 3 to 6 scenes"
            )
        )
    )

    private val singleSceneSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Refined short scene title"),
            "narrationText" to Schema.string(description = "Refined spoken narration"),
            "visualPrompt" to Schema.string(description = "Refined visual frame and lighting prompt"),
            "cameraMovement" to Schema.enumeration(cameraEnum, description = "Camera motion preset"),
            "durationSec" to Schema.integer(description = "Scene duration in seconds (3 to 20)"),
            "sfxCue" to Schema.string(description = "Sound effect cue"),
            "backgroundMode" to Schema.enumeration(backgroundEnum, description = "Procedural background visual generator"),
            "textAnimation" to Schema.enumeration(textAnimEnum, description = "Kinetic typography preset"),
            "visualMotif" to Schema.enumeration(motifEnum, description = "Frame overlay motif")
        ),
        optionalProperties = listOf("sfxCue", "backgroundMode", "textAnimation", "visualMotif")
    )

    private val systemPrompt = content {
        text(
            "You are an expert Film Director & Screenwriter for AI Video Studio. " +
                "Create tightly paced, visually rich multi-scene film storyboards tailored to the user's requested language, " +
                "duration, narrator voice, and music mood. Choose expressive cameraMovement, procedural backgroundMode, " +
                "textAnimation, and visualMotif per scene. Keep narration natural for voice-over and subtitles."
        )
    }

    private fun buildStoryboardModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = storyboardSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun buildSingleSceneModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = singleSceneSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryStoryboardModel by lazy {
        buildStoryboardModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackStoryboardModel by lazy {
        buildStoryboardModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val primarySceneModel by lazy {
        buildSingleSceneModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackSceneModel by lazy {
        buildSingleSceneModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun ensureOnlineAndConfigured() {
        context?.let { ctx ->
            OnlineAiUtils.requireOnline(ctx)
            check(FirebaseApp.getApps(ctx).isNotEmpty()) {
                "Firebase AI Logic belum terkonfigurasi (google-services.json belum dipasang)."
            }
        }
    }

    suspend fun generateStoryboard(
        userPrompt: String,
        durationSeconds: Int,
        languageCode: String,
        narratorGender: String,
        musicMood: String,
        activeStyleId: String,
        onStreamingProgress: (charsReceived: Int) -> Unit = {}
    ): StoryboardProject {
        val langLabel = if (languageCode == "id") "Bahasa Indonesia" else "English"
        val prompt = buildString {
            append("Brief: ").append(userPrompt).append('\n')
            append("Total target duration: ").append(durationSeconds).append(" seconds across 4-6 scenes.\n")
            append("Narration & subtitle language: ").append(langLabel).append('\n')
            append("Narrator voice: ").append(narratorGender).append('\n')
            append("Music mood: ").append(musicMood)
        }

        val rawJson = GeminiAiExecutor.runWithFallback(primaryStoryboardModel, fallbackStoryboardModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamingProgress(buffer.length)
                }
            }
            buffer.toString()
        }

        return parseStoryboardJson(
            rawJson = rawJson,
            userPrompt = userPrompt,
            languageCode = languageCode,
            narratorGender = narratorGender,
            musicMood = musicMood,
            activeStyleId = activeStyleId
        )
    }

    fun parseStoryboardJson(
        rawJson: String,
        userPrompt: String,
        languageCode: String,
        narratorGender: String,
        musicMood: String,
        activeStyleId: String
    ): StoryboardProject {
        require(rawJson.isNotBlank()) { "Gemini returned an empty storyboard response." }
        val dto = json.decodeFromString<DirectorStoryboardDto>(rawJson)
        require(dto.scenes.isNotEmpty()) { "Gemini returned 0 scenes." }

        val scenes = dto.scenes.mapIndexed { idx, s ->
            val motion = CameraMotionType.entries.firstOrNull {
                it.name.equals(s.cameraMovement, ignoreCase = true)
            } ?: CameraMotionType.SLOW_PUSH_IN
            val bgMode = ProceduralBackgroundMode.fromId(s.backgroundMode).id
            val textAnim = TextAnimationType.entries.firstOrNull {
                it.name.equals(s.textAnimation, ignoreCase = true)
            } ?: TextAnimationType.FADE_UP
            val motif = VisualMotif.fromId(s.visualMotif).id

            StoryboardScene(
                id = "scene_${idx + 1}",
                sceneIndex = idx + 1,
                title = s.title,
                narrationText = s.narrationText,
                visualPrompt = s.visualPrompt,
                cameraMovement = motion,
                styleSlug = activeStyleId,
                durationUs = s.durationSec.coerceIn(3, 25) * 1_000_000L,
                mode = ProductionMode.CODE_BASED_FILM,
                sfxCue = s.sfxCue,
                isGenerated = true,
                backgroundMode = bgMode,
                textAnimation = textAnim,
                visualMotif = motif
            )
        }

        return StoryboardProject(
            id = "sb_${UUID.randomUUID().toString().take(8)}",
            userPrompt = userPrompt,
            filmTitle = dto.filmTitle,
            logline = dto.logline,
            languageCode = languageCode,
            narratorGender = narratorGender,
            musicMood = musicMood,
            scenes = scenes
        )
    }

    suspend fun regenerateSingleScene(
        storyboard: StoryboardProject,
        sceneId: String
    ): StoryboardScene {
        val target = storyboard.scenes.firstOrNull { it.id == sceneId }
            ?: error("Scene $sceneId not found")
        val langLabel = if (storyboard.languageCode == "id") "Bahasa Indonesia" else "English"
        val prompt = buildString {
            append("Film Title: ").append(storyboard.filmTitle).append('\n')
            append("Original Brief: ").append(storyboard.userPrompt).append('\n')
            append("Refine ONLY Scene #").append(target.sceneIndex).append(" (").append(target.title).append(").\n")
            append("Keep language in ").append(langLabel).append(", duration ~").append((target.durationUs / 1_000_000L).toInt()).append(" seconds, ")
            append("and make the visual composition, lighting, and narration even stronger.")
        }

        val rawJson = GeminiAiExecutor.runWithFallback(primarySceneModel, fallbackSceneModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }

        require(rawJson.isNotBlank()) { "Gemini returned an empty scene refinement." }
        val dto = json.decodeFromString<DirectorSceneDto>(rawJson)
        val motion = CameraMotionType.entries.firstOrNull {
            it.name.equals(dto.cameraMovement, ignoreCase = true)
        } ?: target.cameraMovement
        val bgMode = ProceduralBackgroundMode.fromId(dto.backgroundMode).id
        val textAnim = TextAnimationType.entries.firstOrNull {
            it.name.equals(dto.textAnimation, ignoreCase = true)
        } ?: target.textAnimation
        val motif = VisualMotif.fromId(dto.visualMotif).id

        return target.copy(
            title = dto.title,
            narrationText = dto.narrationText,
            visualPrompt = dto.visualPrompt,
            cameraMovement = motion,
            durationUs = dto.durationSec.coerceIn(3, 25) * 1_000_000L,
            sfxCue = dto.sfxCue.ifBlank { target.sfxCue },
            isGenerated = true,
            backgroundMode = bgMode,
            textAnimation = textAnim,
            visualMotif = motif
        )
    }
}
