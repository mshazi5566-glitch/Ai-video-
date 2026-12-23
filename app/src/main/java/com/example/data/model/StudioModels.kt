package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProjectStatus {
    DRAFT,
    PLANNING,
    GENERATING,
    STITCHING,
    COMPLETED,
    PARTIAL_FAILED,
    FAILED;

    companion object {
        fun fromRaw(raw: String): ProjectStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class SceneStatus {
    PLANNED,
    QUEUED,
    GENERATING,
    DOWNLOADING,
    COMPLETED,
    FAILED;

    companion object {
        fun fromRaw(raw: String): SceneStatus =
            entries.firstOrNull { it.name == raw } ?: PLANNED
    }
}

enum class VideoAspectRatio(val label: String, val apiValue: String) {
    LANDSCAPE("16:9", "16:9"),
    PORTRAIT("9:16", "9:16"),
    SQUARE("1:1", "16:9"); // Generated at 16:9 then center-cropped to 1:1 during Media3 MP4 export

    companion object {
        fun fromLabel(raw: String): VideoAspectRatio =
            entries.firstOrNull { it.label == raw } ?: LANDSCAPE
    }
}

enum class VideoResolution(val label: String, val fullLabel: String) {
    FULL_HD_1080("1080p", "1080p Full HD"),
    HD_720("720p", "720p HD");

    companion object {
        fun fromLabel(raw: String): VideoResolution =
            entries.firstOrNull { it.label == raw } ?: FULL_HD_1080
    }
}

enum class VideoStyle(val label: String, val promptDirective: String) {
    CINEMATIC("Cinematic", "Cinematic live-action film aesthetic, anamorphic lens, rich film grain, volumetric lighting"),
    REALISTIC("Realistic", "Photorealistic natural cinematography, lifelike textures, grounded physics and authentic camera optics"),
    ANIMATION_3D("3D Animation", "High-end stylized 3D animated feature film look, expressive characters, global illumination, subsurface scattering"),
    CARTOON("Cartoon", "Vibrant 2D/3D hybrid cartoon animation, bold silhouettes, lively squash-and-stretch motion, crisp cel shading"),
    COMEDY("Comedy", "Bright upbeat comedy cinematography, crisp expressive timing, warm lighting, energetic dynamic framing");

    companion object {
        fun fromLabel(raw: String): VideoStyle =
            entries.firstOrNull { it.label == raw } ?: CINEMATIC
    }
}

enum class TargetDuration(val seconds: Int, val label: String, val subtitle: String, val isPrimary: Boolean) {
    SIXTY(60, "60s", "1 min", true),
    NINETY(90, "90s", "1 min 30s", true),
    TEN(10, "10s", "Preview", false),
    THIRTY(30, "30s", "Short", false),
    ONE_TWENTY(120, "120s", "2 min", false)
}

enum class VeoModelOption(
    val modelId: String,
    val displayName: String,
    val hint: String,
    val isInteractionsApi: Boolean = false
) {
    GEMINI_OMNI_FLASH(
        modelId = "gemini-omni-1.2-flash",
        displayName = "Omni 1.2 Flash",
        hint = "Active · Gemini API · native audio · 3–15s",
        isInteractionsApi = true
    ),
    VEO_3_1(
        modelId = "veo-3.1-generate-preview",
        displayName = "Veo 3.1 (Legacy)",
        hint = "Retired Oct 2026 on Gemini API",
        isInteractionsApi = false
    ),
    VEO_3_1_FAST(
        modelId = "veo-3.1-fast-generate-preview",
        displayName = "Veo 3.1 Fast (Legacy)",
        hint = "Retired Oct 2026 on Gemini API",
        isInteractionsApi = false
    );

    companion object {
        fun fromModelId(raw: String): VeoModelOption =
            entries.firstOrNull { it.modelId == raw } ?: GEMINI_OMNI_FLASH
    }
}

enum class VoicePreset(val label: String, val directive: String) {
    NATURAL("Natural", "Natural expressive voice acting with authentic cadence"),
    CINEMATIC_WARM("Warm Cinematic", "Warm rich cinematic narration with emotional clarity"),
    DRAMATIC_DEEP("Deep Dramatic", "Deep grounded baritone voice with theatrical pacing"),
    BRIGHT_ENERGETIC("Bright & Energetic", "Upbeat energetic youthful voice with crisp articulation"),
    DOCUMENTARY("Documentary", "Calm authoritative documentary storyteller voice")
}

enum class MusicStyle(val label: String, val directive: String) {
    CINEMATIC_SCORE("Cinematic Score", "Sweeping subtle cinematic score evolving naturally with story tension"),
    ORCHESTRAL_EPIC("Epic Orchestral", "Dynamic orchestral strings and warm brass underscoring hero moments"),
    LOFI_CHILL("Lo-Fi Warm", "Gentle warm lo-fi instrumental bed with soft percussion"),
    UPBEAT_ACOUSTIC("Upbeat Acoustic", "Cheerful acoustic guitar and light rhythm bed"),
    AMBIENT_SYNTH("Ambient Synth", "Atmospheric analog synth pads and soft rhythmic pulse"),
    NONE("No Music", "No background music; keep focus on dialogue and natural sound")
}

data class ReferenceImageItem(
    val id: String,
    val localPath: String,
    val mimeType: String,
    val label: String,
    val isCharacter: Boolean
)

/**
 * Character Consistency Profile combining optional reference photo with locked visual traits & voice.
 */
data class CharacterProfile(
    val id: String,
    val name: String,
    val visualTraits: String,
    val voiceProfile: String = VoicePreset.NATURAL.label,
    val referenceImage: ReferenceImageItem? = null
) {
    fun toPromptSummary(): String = buildString {
        append(name.trim().ifBlank { "Unnamed Character" })
        if (visualTraits.isNotBlank()) append(": ${visualTraits.trim()}")
        if (voiceProfile.isNotBlank()) append(" [Voice: ${voiceProfile.trim()}]")
    }
}

data class ClipSlot(
    val sceneIndex: Int,
    val clipDurationSeconds: Int,
    val trimEndMs: Long
)

data class ApiSessionStats(
    val clipsAttempted: Int = 0,
    val clipsSucceeded: Int = 0,
    val clipsFailed: Int = 0,
    val autoRetriesUsed: Int = 0,
    val rateLimitHits: Int = 0,
    val billingOrAuthErrors: Int = 0,
    val geminiPlansRun: Int = 0
)

/**
 * Calculates the exact Veo 3.1 clip breakdown (4s, 6s, or 8s clips) so that after
 * trimming excess footage on the final clip(s), the stitched MP4 equals targetDurationSeconds exactly.
 *
 * Veo 3.1 rule: when referenceImages are provided OR resolution is 1080p, clips MUST be 8 seconds.
 */
object DurationPlanner {
    fun planSlots(
        targetDurationSeconds: Int,
        requiresEightSecondClips: Boolean
    ): List<ClipSlot> {
        val targetMs = targetDurationSeconds * 1000L
        val durations = mutableListOf<Int>()

        if (requiresEightSecondClips) {
            val count = ((targetDurationSeconds + 7) / 8).coerceAtLeast(1)
            repeat(count) { durations.add(8) }
        } else {
            var remaining = targetDurationSeconds
            while (remaining > 0) {
                val chosen = when {
                    remaining >= 8 -> 8
                    remaining == 7 -> 8
                    remaining >= 6 -> 6
                    remaining == 5 -> 6
                    else -> 4
                }
                durations.add(chosen)
                remaining -= chosen
            }
        }

        var accumulated = 0L
        return durations.mapIndexed { idx, durSec ->
            val rawMs = durSec * 1000L
            val remainingTarget = (targetMs - accumulated).coerceAtLeast(500L)
            val trimMs = if (idx == durations.lastIndex) {
                remainingTarget.coerceIn(500L, rawMs)
            } else {
                rawMs.coerceAtMost(remainingTarget)
            }
            accumulated += trimMs
            ClipSlot(
                sceneIndex = idx,
                clipDurationSeconds = durSec,
                trimEndMs = trimMs
            )
        }
    }

    fun summaryText(targetDurationSeconds: Int, requiresEightSecondClips: Boolean): String {
        val slots = planSlots(targetDurationSeconds, requiresEightSecondClips)
        val rawTotal = slots.sumOf { it.clipDurationSeconds }
        val trimNote = if (rawTotal > targetDurationSeconds) {
            " → trimmed to ${targetDurationSeconds}.0s"
        } else {
            " → exact ${targetDurationSeconds}.0s"
        }
        val counts = slots.groupBy { it.clipDurationSeconds }
            .entries
            .sortedByDescending { it.key }
            .joinToString(" + ") { "${it.value.size}×${it.key}s" }
        return "$counts (${slots.size} scenes)$trimNote"
    }
}

@Keep
@IgnoreExtraProperties
data class VideoProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val prompt: String = "",
    val storyArcSummary: String = "",
    val targetDurationSeconds: Long = 60L,
    val aspectRatio: String = "16:9",
    val resolution: String = "1080p",
    val videoStyle: String = "Cinematic",
    val audioEnabled: Boolean = true,
    val dialogueEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val sfxEnabled: Boolean = true,
    val musicStyle: String = MusicStyle.CINEMATIC_SCORE.label,
    val voiceSetting: String = VoicePreset.NATURAL.label,
    val veoModel: String = VeoModelOption.GEMINI_OMNI_FLASH.modelId,
    val characterBible: String = "",
    val characterProfilesSummary: String = "",
    val sceneContinuityBible: String = "",
    val status: String = ProjectStatus.DRAFT.name,
    val sceneCount: Long = 0L,
    val completedSceneCount: Long = 0L,
    val referenceCount: Long = 0L,
    val characterRefCount: Long = 0L,
    val exportedVideoPath: String = "",
    val exportedDurationMs: Long = 0L,
    val exportedWidth: Long = 0L,
    val exportedHeight: Long = 0L,
    val sourceResolution: String = "",
    val exportedResolutionLabel: String = "",
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SceneClip(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val sceneIndex: Long = 0L,
    val title: String = "",
    val visualPrompt: String = "",
    val cameraMotion: String = "",
    val lightingNote: String = "",
    val dialogueScript: String = "",
    val voiceProfile: String = "",
    val audioCue: String = "",
    val clipDurationSeconds: Long = 8L,
    val trimEndMs: Long = 8000L,
    val transitionType: String = "crossfade",
    val status: String = SceneStatus.PLANNED.name,
    val operationName: String = "",
    val localVideoPath: String = "",
    val lastFramePath: String = "",
    val actualDurationMs: Long = 0L,
    val attemptCount: Long = 0L,
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class PlannedSceneDraft(
    val sceneIndex: Int,
    val title: String,
    val visualPrompt: String,
    val cameraMotion: String,
    val lightingNote: String,
    val dialogueScript: String,
    val voiceProfile: String,
    val audioCue: String,
    val clipDurationSeconds: Int,
    val trimEndMs: Long,
    val transitionType: String
)

data class StoryPlanResult(
    val title: String,
    val storyArcSummary: String,
    val characterBible: String,
    val sceneContinuityBible: String,
    val scenes: List<PlannedSceneDraft>
)
