package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.firebase.AppCheckStatus
import com.example.data.model.CharacterProfile
import com.example.data.model.ClipSlot
import com.example.data.model.MusicStyle
import com.example.data.model.PlannedSceneDraft
import com.example.data.model.StoryPlanResult
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiStoryPlanner"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class GeminiPingResult(
    val ok: Boolean,
    val modelName: String,
    val latencyMs: Long,
    val message: String
)

class GeminiStoryPlanner {

    private val storySchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short punchy cinematic title (2-6 words)"),
            "storyArcSummary" to Schema.string(description = "Concise 2-3 sentence summary of beginning, escalation, climax, and ending"),
            "characterBible" to Schema.string(
                description = "Exact persistent character sheet covering face, hair, age, body build, outfit colors, accessories, and voice identity for EVERY recurring character so they stay identical in every clip."
            ),
            "sceneContinuityBible" to Schema.string(
                description = "Persistent environment design, lighting palette, color grading, atmosphere, camera optics, and rendering style guide across all clips."
            ),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sceneIndex" to Schema.integer(description = "Zero-based scene number"),
                        "title" to Schema.string(description = "Concise 2-5 word scene title"),
                        "visualPrompt" to Schema.string(
                            description = "Self-contained Veo 3.1 video prompt that explicitly repeats key character appearance, clothing, colors, environment, and style details from the bibles so every clip stays visually consistent and seamlessly continues the previous shot."
                        ),
                        "cameraMotion" to Schema.string(description = "Framing and camera movement (e.g. Slow dolly push-in, medium wide)"),
                        "lightingNote" to Schema.string(description = "Lighting mood and color continuity"),
                        "dialogueScript" to Schema.string(description = "Natural dialogue or voiceover spoken during this clip, or empty string if silent"),
                        "voiceProfile" to Schema.string(description = "Consistent speaker voice description matching the character bible"),
                        "audioCue" to Schema.string(description = "Ambient SFX and music direction cue for this scene"),
                        "transitionType" to Schema.string(description = "Transition into next scene: cut, crossfade, match-cut, or fade")
                    )
                ),
                description = "Ordered list matching the exact requested number of clip slots"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = storySchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildPingConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 64
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val pingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildPingConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    /**
     * Real live connectivity check against Firebase AI Logic (Gemini).
     */
    suspend fun testConnection(): GeminiPingResult {
        val started = System.currentTimeMillis()
        return try {
            val reply = withTimeout(15_000L) {
                pingModel.generateContent("Reply with OK").text.orEmpty().trim()
            }
            val elapsed = System.currentTimeMillis() - started
            GeminiPingResult(
                ok = reply.isNotBlank(),
                modelName = "gemini-4-hydrogen (fallback: gemini-3.5-flash-lite)",
                latencyMs = elapsed,
                message = if (reply.isNotBlank()) "Connected via Firebase AI Logic App Check ($elapsed ms)."
                else "Connected, but received an empty ping response."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - started
            GeminiPingResult(
                ok = false,
                modelName = "gemini-4-hydrogen",
                latencyMs = elapsed,
                message = formatActionableError(e)
            )
        }
    }

    private fun formatActionableError(e: Exception): String {
        val raw = e.localizedMessage ?: e.message ?: "Gemini request failed."
        return if (raw.contains("app check", ignoreCase = true) || raw.contains("attestation", ignoreCase = true)) {
            buildString {
                append(raw)
                append("\nProvider: ${AppCheckStatus.activeProviderLabel}")
                append("\nPackage: ${AppCheckStatus.packageId.ifBlank { "com.aistudio.videocreator.kqzpmw" }}")
                if (AppCheckStatus.projectId.isNotBlank()) append(" · Project: ${AppCheckStatus.projectId}")
                append("\nFix: Open the API tab → Test App Check Token. If a stale saved debug token is active, tap Clear Saved Debug Token and restart the app so reCAPTCHA App Check activates (or register the logcat DebugAppCheckProvider token in Firebase Console → App Check).")
            }
        } else {
            raw
        }
    }

    suspend fun planStory(
        userPrompt: String,
        targetDurationSeconds: Int,
        aspectRatio: VideoAspectRatio,
        videoStyle: VideoStyle,
        audioEnabled: Boolean,
        dialogueEnabled: Boolean,
        musicEnabled: Boolean,
        sfxEnabled: Boolean,
        musicStyle: MusicStyle,
        voiceSetting: String,
        characterProfiles: List<CharacterProfile>,
        slots: List<ClipSlot>,
        characterBitmaps: List<Bitmap>,
        sceneBitmaps: List<Bitmap>,
        onProgressText: (String) -> Unit = {}
    ): Result<StoryPlanResult> {
        return try {
            val slotSpec = slots.joinToString("\n") { slot ->
                "- Scene ${slot.sceneIndex} (clip ${slot.sceneIndex + 1}/${slots.size}): ${slot.clipDurationSeconds}s generated, trimmed to ${slot.trimEndMs / 1000.0}s"
            }

            val profileBlock = if (characterProfiles.isNotEmpty()) {
                characterProfiles.joinToString("\n") { "- ${it.toPromptSummary()}" }
            } else {
                ""
            }

            val instructionText = buildString {
                appendLine("You are an elite AI film director and continuity supervisor designing a continuous ${targetDurationSeconds}-second video from a single prompt.")
                appendLine("USER PROMPT: $userPrompt")
                appendLine("TARGET STYLE: ${videoStyle.label} — ${videoStyle.promptDirective}")
                appendLine("ASPECT RATIO: ${aspectRatio.label}")
                appendLine("MASTER AUDIO: ${if (audioEnabled) "ENABLED" else "DISABLED"}")
                appendLine("DIALOGUE: ${if (audioEnabled && dialogueEnabled) "ENABLED" else "DISABLED"}")
                appendLine("BACKGROUND MUSIC: ${if (audioEnabled && musicEnabled && musicStyle != MusicStyle.NONE) "${musicStyle.label} (${musicStyle.directive})" else "DISABLED"}")
                appendLine("SOUND EFFECTS (SFX): ${if (audioEnabled && sfxEnabled) "ENABLED" else "DISABLED"}")
                appendLine("VOICE & DIALOGUE DIRECTION: ${voiceSetting.ifBlank { "Natural cinematic delivery" }}")
                if (profileBlock.isNotBlank()) {
                    appendLine()
                    appendLine("LOCKED USER CHARACTER PROFILES (${characterProfiles.size} defined — MUST NEVER CHANGE BETWEEN SCENES):")
                    appendLine(profileBlock)
                } else {
                    appendLine()
                    appendLine("NO CHARACTER REFERENCES PROVIDED — AUTOMATIC AI CHARACTER CREATION:")
                    appendLine("Identify every character needed to tell the user's story naturally. Invent vivid, distinct, memorable character designs (face, age, hair, body build, exact outfit & colors, accessories, voice) and lock them permanently in characterBible so they remain identical in every single scene.")
                }
                appendLine()
                appendLine("CRITICAL CONTINUITY RULES:")
                appendLine("1. Create an exact characterBible detailing face, species/age, hair/fur/feathers, body shape, clothing or coat colors, props, EXACT QUANTITY/COUNT (e.g., if the prompt says 'one golden lion, one deer, one white rabbit, one brown monkey, four colourful birds', list EVERY single one with its exact count), and consistent voice profile.")
                appendLine("   NEVER omit, replace, merge, or change the count of any character, animal, or key object mentioned in USER PROMPT.")
                if (characterBitmaps.isNotEmpty()) {
                    appendLine("   Inspect the attached CHARACTER REFERENCE IMAGES carefully and lock their exact appearance, clothes, and colors into characterBible. Prioritize these uploaded appearances over invented details.")
                }
                if (sceneBitmaps.isNotEmpty()) {
                    appendLine("   Inspect the attached SCENE/STYLE REFERENCE IMAGES carefully and lock their exact architecture, palette, and lighting mood into sceneContinuityBible.")
                }
                appendLine("2. Generate EXACTLY ${slots.size} scenes matching these clip slots in order:")
                appendLine(slotSpec)
                appendLine("3. Each scene's visualPrompt is sent independently to the video model, so EVERY visualPrompt MUST explicitly re-state the exact participating characters/animals, their EXACT count, physical appearance, clothing/colors, environment, lighting, and ${videoStyle.label} style so characters never morph, duplicate, or disappear between clips.")
                appendLine("4. Build a complete beginning, rising action, climax, and satisfying resolution across the ${slots.size} scenes with seamless spatial and motion continuity from the end of scene N into the start of scene N+1.")
                appendLine("5. Keep each scene's dialogueScript short enough to speak naturally inside its clip duration, and set voiceProfile consistently per speaker.")
            }

            val requestContent = content {
                text(instructionText)
                characterBitmaps.take(6).forEachIndexed { idx, bmp ->
                    text("CHARACTER REFERENCE IMAGE ${idx + 1}:")
                    image(bmp)
                }
                sceneBitmaps.take(3).forEachIndexed { idx, bmp ->
                    text("SCENE / STYLE REFERENCE IMAGE ${idx + 1}:")
                    image(bmp)
                }
            }

            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(requestContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onProgressText("Planning script & continuity (${buffer.length} chars)…")
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty story plan."))
            }

            val json = JSONObject(jsonString)
            val title = json.optString("title", "Untitled Story").trim().ifBlank { "Untitled Story" }.take(120)
            val storyArcSummary = json.optString("storyArcSummary", "").trim().take(2000)
            val characterBible = json.optString("characterBible", "").trim().take(6000)
            val sceneContinuityBible = json.optString("sceneContinuityBible", "").trim().take(4000)
            val scenesArray = json.optJSONArray("scenes")
                ?: return Result.failure(IllegalStateException("Story plan did not include a scenes list."))

            val plannedScenes = slots.mapIndexed { idx, slot ->
                val obj = if (idx < scenesArray.length()) scenesArray.optJSONObject(idx) else null
                val rawVisual = obj?.optString("visualPrompt").orEmpty().trim()
                val enrichedVisual = buildString {
                    append(rawVisual.ifBlank { "$userPrompt — scene ${idx + 1} continuation." })
                    if (characterBible.isNotBlank() && !rawVisual.contains(characterBible.take(24), ignoreCase = true)) {
                        append(" Character lock: ")
                        append(characterBible.take(450))
                    }
                    if (sceneContinuityBible.isNotBlank()) {
                        append(" Continuity & style: ")
                        append(sceneContinuityBible.take(300))
                    }
                    append(" Style: ${videoStyle.promptDirective}.")
                }.take(3900)

                val cueText = buildString {
                    val aiCue = obj?.optString("audioCue")?.trim().orEmpty()
                    if (audioEnabled && sfxEnabled && aiCue.isNotBlank()) append(aiCue)
                    if (audioEnabled && musicEnabled && musicStyle != MusicStyle.NONE) {
                        if (isNotBlank()) append(" | ")
                        append("Music: ${musicStyle.label}")
                    }
                }.take(600)

                PlannedSceneDraft(
                    sceneIndex = slot.sceneIndex,
                    title = obj?.optString("title")?.trim().orEmpty()
                        .ifBlank { "Scene ${idx + 1}" }.take(160),
                    visualPrompt = enrichedVisual,
                    cameraMotion = obj?.optString("cameraMotion")?.trim().orEmpty().take(400),
                    lightingNote = obj?.optString("lightingNote")?.trim().orEmpty().take(400),
                    dialogueScript = if (audioEnabled && dialogueEnabled) {
                        obj?.optString("dialogueScript")?.trim().orEmpty().take(1000)
                    } else "",
                    voiceProfile = obj?.optString("voiceProfile")?.trim().orEmpty()
                        .ifBlank { voiceSetting }.take(120),
                    audioCue = cueText,
                    clipDurationSeconds = slot.clipDurationSeconds,
                    trimEndMs = slot.trimEndMs,
                    transitionType = obj?.optString("transitionType")?.trim().orEmpty()
                        .ifBlank { "crossfade" }.take(60)
                )
            }

            Result.success(
                StoryPlanResult(
                    title = title,
                    storyArcSummary = storyArcSummary,
                    characterBible = characterBible,
                    sceneContinuityBible = sceneContinuityBible,
                    scenes = plannedScenes
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Story planning timed out", e)
            Result.failure(Exception("Story planning timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Story planning failed", e)
            Result.failure(Exception(formatActionableError(e), e))
        }
    }
}
