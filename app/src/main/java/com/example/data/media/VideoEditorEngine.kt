package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.OverlaySettings
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.data.model.SceneClip
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class StitchResult(
    val outputFile: File,
    val measuredDurationMs: Long,
    val exportedWidth: Int,
    val exportedHeight: Int,
    val sourceResolutionLabel: String,
    val honestResolutionLabel: String
)

private data class VideoProbe(
    val durationMs: Long,
    val width: Int,
    val height: Int
)

@UnstableApi
class VideoEditorEngine(private val context: Context) {

    fun projectDirectory(projectId: String): File =
        File(context.filesDir, "projects/$projectId").apply { mkdirs() }

    /**
     * Stitches completed scene clips in playback order, applies smooth fade-in/out edge transitions,
     * trims to exact targetDurationSeconds, center-crops 1:1 square outputs, respects audio toggle,
     * and reports the ACTUAL source and exported resolution honestly (never falsely calling upscaled
     * 720p footage native 1080p).
     */
    suspend fun stitchAndExport(
        projectId: String,
        scenes: List<SceneClip>,
        targetDurationSeconds: Int,
        aspectRatio: VideoAspectRatio,
        requestedResolution: VideoResolution,
        audioEnabled: Boolean,
        onProgress: (Float) -> Unit
    ): Result<StitchResult> = withContext(Dispatchers.Main) {
        val readyScenes = scenes
            .sortedBy { it.sceneIndex }
            .filter { it.localVideoPath.isNotBlank() && File(it.localVideoPath).exists() }

        if (readyScenes.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("No completed MP4 clips are available to stitch."))
        }

        val outFile = File(projectDirectory(projectId), "final_${targetDurationSeconds}s.mp4")
        if (outFile.exists()) outFile.delete()

        val probes = readyScenes.map { inspectFile(File(it.localVideoPath)) }
        val minSourceShortEdge = probes
            .mapNotNull { p -> if (p.width > 0 && p.height > 0) minOf(p.width, p.height) else null }
            .minOrNull() ?: 0
        val sourceResLabel = probes.firstOrNull { it.width > 0 && it.height > 0 }
            ?.let { "${it.width}×${it.height}" } ?: "Unknown"

        // Preserve highest available native quality without falsely claiming native 1080p if clips are 720p.
        val effectiveTargetShortEdge = when (requestedResolution) {
            VideoResolution.FULL_HD_1080 -> if (minSourceShortEdge in 1..900) 720 else 1080
            VideoResolution.HD_720 -> 720
        }

        val baseVideoEffects = buildList<Effect> {
            when (aspectRatio) {
                VideoAspectRatio.SQUARE -> {
                    val halfWidth = 9f / 16f
                    add(Crop(-halfWidth, halfWidth, -1f, 1f))
                    add(Presentation.createForWidthAndHeight(effectiveTargetShortEdge, effectiveTargetShortEdge, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
                }
                VideoAspectRatio.PORTRAIT -> {
                    val h = if (effectiveTargetShortEdge >= 1080) 1920 else 1280
                    add(Presentation.createForWidthAndHeight(effectiveTargetShortEdge, h, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
                }
                VideoAspectRatio.LANDSCAPE -> {
                    val w = if (effectiveTargetShortEdge >= 1080) 1920 else 1280
                    add(Presentation.createForWidthAndHeight(w, effectiveTargetShortEdge, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
                }
            }
        }

        val targetTotalMs = targetDurationSeconds * 1000L
        var remainingBudgetMs = targetTotalMs
        val blackPixel = rememberFadeBitmap()

        val editedItems = readyScenes.mapIndexedNotNull { idx, scene ->
            if (remainingBudgetMs <= 0L) return@mapIndexedNotNull null
            val probe = probes[idx]
            val clipActualMs = probe.durationMs.takeIf { it > 0L } ?: (scene.clipDurationSeconds * 1000L)
            val plannedEnd = scene.trimEndMs.coerceIn(500L, clipActualMs)
            val clipEndMs = if (idx == readyScenes.lastIndex) {
                remainingBudgetMs.coerceIn(500L, clipActualMs)
            } else {
                plannedEnd.coerceAtMost(remainingBudgetMs)
            }
            remainingBudgetMs -= clipEndMs

            val transitionEnabled = !scene.transitionType.equals("cut", ignoreCase = true)
            val effectsList = buildList<Effect> {
                addAll(baseVideoEffects)
                if (transitionEnabled) {
                    val fadeOverlay = createEdgeFadeOverlay(
                        blackBitmap = blackPixel,
                        clipDurationUs = clipEndMs * 1000L,
                        fadeIn = idx > 0,
                        fadeOut = idx < readyScenes.lastIndex
                    )
                    add(OverlayEffect(listOf(fadeOverlay)))
                }
            }

            val mediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(File(scene.localVideoPath)))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(0L)
                        .setEndPositionMs(clipEndMs)
                        .build()
                )
                .build()

            EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(!audioEnabled)
                .setEffects(Effects(emptyList(), effectsList))
                .build()
        }

        if (editedItems.isEmpty()) {
            blackPixel.recycle()
            return@withContext Result.failure(IllegalStateException("Could not build timeline sequence from scene clips."))
        }

        val sequence = EditedMediaItemSequence.Builder(editedItems).build()
        val composition = Composition.Builder(listOf(sequence)).build()

        try {
            suspendCancellableCoroutine<Unit> { cont ->
                val progressHolder = ProgressHolder()
                val poller = android.os.Handler(android.os.Looper.getMainLooper())
                var tickRunnable: Runnable? = null

                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            tickRunnable?.let { poller.removeCallbacks(it) }
                            onProgress(1f)
                            if (cont.isActive) cont.resume(Unit)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            tickRunnable?.let { poller.removeCallbacks(it) }
                            if (cont.isActive) cont.resumeWithException(exportException)
                        }
                    })
                    .build()

                transformer.start(composition, outFile.absolutePath)

                val tick = object : Runnable {
                    override fun run() {
                        if (!cont.isActive) return
                        val state = transformer.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                        }
                        if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                            poller.postDelayed(this, 250L)
                        }
                    }
                }
                tickRunnable = tick
                poller.postDelayed(tick, 250L)

                cont.invokeOnCancellation {
                    tickRunnable?.let { poller.removeCallbacks(it) }
                    transformer.cancel()
                }
            }

            delay(50L)
            if (!outFile.exists() || outFile.length() < 1024L) {
                return@withContext Result.failure(
                    IllegalStateException("Export produced an empty or incomplete MP4 file.")
                )
            }
            val exportedProbe = inspectFile(outFile)
            val honestLabel = buildHonestResolutionLabel(
                requested = requestedResolution,
                minSourceShortEdge = minSourceShortEdge,
                exportedW = exportedProbe.width,
                exportedH = exportedProbe.height
            )
            Result.success(
                StitchResult(
                    outputFile = outFile,
                    measuredDurationMs = exportedProbe.durationMs,
                    exportedWidth = exportedProbe.width,
                    exportedHeight = exportedProbe.height,
                    sourceResolutionLabel = sourceResLabel,
                    honestResolutionLabel = honestLabel
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try { if (!blackPixel.isRecycled) blackPixel.recycle() } catch (_: Exception) {}
        }
    }

    private fun buildHonestResolutionLabel(
        requested: VideoResolution,
        minSourceShortEdge: Int,
        exportedW: Int,
        exportedH: Int
    ): String {
        val dims = if (exportedW > 0 && exportedH > 0) "${exportedW}×${exportedH}" else "unknown size"
        val shortExported = minOf(exportedW, exportedH)
        return when {
            shortExported >= 1080 && minSourceShortEdge >= 1080 -> "Native 1080p Full HD ($dims)"
            shortExported >= 1080 && minSourceShortEdge in 1..1079 -> "Upscaled to 1080p from ${minSourceShortEdge}p ($dims)"
            requested == VideoResolution.FULL_HD_1080 && minSourceShortEdge in 1..900 ->
                "Native ${minSourceShortEdge}p preserved ($dims · source not 1080p)"
            shortExported >= 720 -> "Native 720p HD ($dims)"
            else -> "Exported ($dims)"
        }
    }

    private fun rememberFadeBitmap(): Bitmap =
        Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLACK)
        }

    private fun createEdgeFadeOverlay(
        blackBitmap: Bitmap,
        clipDurationUs: Long,
        fadeIn: Boolean,
        fadeOut: Boolean
    ): BitmapOverlay {
        val fadeDurationUs = 320_000L.coerceAtMost(clipDurationUs / 4L)
        return object : BitmapOverlay() {
            override fun getBitmap(presentationTimeUs: Long): Bitmap = blackBitmap

            override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
                val fadeInAlpha = if (fadeIn && presentationTimeUs < fadeDurationUs) {
                    1f - (presentationTimeUs.toFloat() / fadeDurationUs.toFloat()).coerceIn(0f, 1f)
                } else 0f

                val remainingUs = (clipDurationUs - presentationTimeUs).coerceAtLeast(0L)
                val fadeOutAlpha = if (fadeOut && remainingUs < fadeDurationUs) {
                    1f - (remainingUs.toFloat() / fadeDurationUs.toFloat()).coerceIn(0f, 1f)
                } else 0f

                val alpha = maxOf(fadeInAlpha, fadeOutAlpha).coerceIn(0f, 1f)
                return StaticOverlaySettings.Builder()
                    .setAlphaScale(alpha)
                    .setScale(200f, 200f)
                    .build()
            }
        }
    }

    suspend fun saveToGallery(sourceFile: File, title: String): Result<Uri> =
        withContext(Dispatchers.IO) {
            try {
                if (!sourceFile.exists()) {
                    return@withContext Result.failure(IllegalStateException("Exported MP4 file not found."))
                }
                val safeName = title
                    .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    .take(40)
                    .ifBlank { "ai_video" } + "_${System.currentTimeMillis()}.mp4"

                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/VideoCreator")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }

                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create MediaStore entry."))

                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                } ?: return@withContext Result.failure(IllegalStateException("Could not write to gallery output stream."))

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val finalize = ContentValues().apply {
                        put(MediaStore.Video.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, finalize, null, null)
                }
                Result.success(uri)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun buildShareIntent(file: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun deleteProjectFiles(projectId: String) {
        try {
            projectDirectory(projectId).deleteRecursively()
        } catch (_: Exception) {
        }
    }

    private fun inspectFile(file: File): VideoProbe {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            VideoProbe(dur, w, h)
        } catch (_: Exception) {
            VideoProbe(0L, 0, 0)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }
}
