package com.example.data.ai

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.SceneStatus
import com.example.data.model.VeoModelOption
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoResolution
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "VeoVideoService"
private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
private const val INTERACTION_OP_PREFIX = "interaction:"
private const val POLL_INTERVAL_MS = 8_000L
private const val MAX_POLL_ATTEMPTS = 45 // ~6 minutes per clip max

class VeoNotConfiguredException(message: String) : IllegalStateException(message)

class VeoHttpException(
    val statusCode: Int,
    override val message: String,
    val rawDetail: String = "",
    val isOperationExpired: Boolean = false
) : IOException(message) {
    val isTransient: Boolean
        get() = statusCode in listOf(429, 500, 502, 503, 504)
    val isRateLimit: Boolean
        get() = statusCode == 429
    val isBillingOrAuth: Boolean
        get() = statusCode == 401 || statusCode == 403
    val isFatalBatchError: Boolean
        get() = statusCode in listOf(400, 401, 403, 404) && !isOperationExpired
}

data class VeoReferencePayload(
    val mimeType: String,
    val base64Jpeg: String
)

data class VeoClipResult(
    val operationName: String,
    val outputFile: File,
    val lastFrameFile: File?,
    val durationMs: Long,
    val width: Int,
    val height: Int
)

data class VeoConnectionTestResult(
    val ok: Boolean,
    val modelId: String,
    val httpCode: Int?,
    val latencyMs: Long,
    val message: String,
    val displayName: String = "",
    val isRetiredModel: Boolean = false
)

data class VeoTestClipResult(
    val ok: Boolean,
    val modelId: String,
    val operationName: String = "",
    val httpCode: Int? = null,
    val latencyMs: Long = 0L,
    val filePath: String = "",
    val fileSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val message: String = ""
)

internal sealed interface ExtractedVideo {
    data class UriRef(val uri: String) : ExtractedVideo
    data class InlineBase64(val base64Data: String, val mimeType: String) : ExtractedVideo
}

class VeoVideoService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private fun apiKey(): String = try {
        BuildConfig.VEO_API_KEY.trim()
    } catch (_: Throwable) {
        ""
    }

    fun isConfigured(): Boolean {
        val key = apiKey()
        return key.isNotBlank() && key != "MY_VEO_API_KEY"
    }

    fun configurationGuidance(): String =
        "Video rendering requires VEO_API_KEY in AI Studio Secrets with a billed Gemini API project. Gemini story planning works independently without an API key."

    /**
     * Real authenticated probe verifying API key validity and model visibility.
     * Note: Metadata reachability alone does not prove video billing/quota; use testRealClipGeneration() for an end-to-end check.
     */
    suspend fun testConnection(modelId: String): VeoConnectionTestResult = withContext(Dispatchers.IO) {
        val key = apiKey()
        if (key.isBlank() || key == "MY_VEO_API_KEY") {
            return@withContext VeoConnectionTestResult(
                ok = false,
                modelId = modelId,
                httpCode = null,
                latencyMs = 0L,
                message = "VEO_API_KEY is missing or still placeholder (MY_VEO_API_KEY). Add a billed Gemini API key in AI Studio Secrets and rebuild."
            )
        }
        val started = System.currentTimeMillis()
        val retired = isRetiredVeoPreviewModel(modelId)
        try {
            val request = Request.Builder()
                .url("$BASE_URL/models/$modelId")
                .addHeader("x-goog-api-key", key)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val elapsed = System.currentTimeMillis() - started
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val mapped = mapHttpError(response.code, body, modelId)
                    return@withContext VeoConnectionTestResult(
                        ok = false,
                        modelId = modelId,
                        httpCode = response.code,
                        latencyMs = elapsed,
                        message = mapped.message,
                        isRetiredModel = retired
                    )
                }
                val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
                val displayName = json.optString("displayName", modelId)
                val desc = json.optString("description").take(120)
                val note = if (retired) {
                    " WARNING: Google announced shutdown of $modelId on Oct 22, 2026 — switch to ${VeoModelOption.GEMINI_OMNI_FLASH.modelId}."
                } else {
                    " Run 'Test Real Video Clip' below to verify billing, quota, and MP4 output."
                }
                VeoConnectionTestResult(
                    ok = true,
                    modelId = modelId,
                    httpCode = response.code,
                    latencyMs = elapsed,
                    displayName = displayName,
                    isRetiredModel = retired,
                    message = "Model reachable ($displayName, HTTP ${response.code}, ${elapsed}ms). ${if (desc.isNotBlank()) desc else ""}$note"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - started
            VeoConnectionTestResult(
                ok = false,
                modelId = modelId,
                httpCode = null,
                latencyMs = elapsed,
                message = "Network error testing video API endpoint: ${e.localizedMessage ?: "Unknown error"}",
                isRetiredModel = retired
            )
        }
    }

    /**
     * Generates ONE minimal real test clip (4s / 720p / 16:9), polls until complete, saves MP4,
     * and probes real file size, duration, and video dimensions before running multi-scene films.
     */
    suspend fun testRealClipGeneration(
        modelId: String,
        outputDir: File
    ): VeoTestClipResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        if (!isConfigured()) {
            return@withContext VeoTestClipResult(
                ok = false,
                modelId = modelId,
                latencyMs = 0L,
                message = "VEO_API_KEY is missing or still placeholder (MY_VEO_API_KEY). Add a real billed Gemini API key in AI Studio Secrets and rebuild first."
            )
        }

        val testOut = File(outputDir, "diagnostic_test_clip.mp4")
        val testFrame = File(outputDir, "diagnostic_test_clip_frame.jpg")
        var lastOp = ""

        val result = generateClip(
            modelId = modelId,
            prompt = "A calm golden sunlit jungle river gently flowing past mossy rocks and ferns, soft breeze, natural water ambient audio.",
            aspectRatio = VideoAspectRatio.LANDSCAPE,
            resolution = VideoResolution.HD_720,
            durationSeconds = 4,
            referencePayloads = emptyList(),
            outputFile = testOut,
            lastFrameOutputFile = testFrame,
            existingOperationName = null,
            onStatusUpdate = { _, _, opName ->
                if (!opName.isNullOrBlank()) lastOp = opName
            }
        )

        val elapsed = System.currentTimeMillis() - started
        result.fold(
            onSuccess = { clip ->
                val size = clip.outputFile.length()
                val playable = clip.outputFile.exists() && size >= 1024L && clip.durationMs > 0L
                VeoTestClipResult(
                    ok = playable,
                    modelId = modelId,
                    operationName = clip.operationName,
                    httpCode = 200,
                    latencyMs = elapsed,
                    filePath = clip.outputFile.absolutePath,
                    fileSizeBytes = size,
                    durationMs = clip.durationMs,
                    width = clip.width,
                    height = clip.height,
                    message = if (playable) {
                        "Verified playable MP4: ${clip.width}x${clip.height}, ${String.format("%.1f", clip.durationMs / 1000.0)}s, ${size / 1024} KB (${elapsed / 1000}s total)."
                    } else {
                        "API responded, but downloaded file failed playability check (${size} bytes, ${clip.durationMs}ms)."
                    }
                )
            },
            onFailure = { err ->
                val httpErr = err as? VeoHttpException
                VeoTestClipResult(
                    ok = false,
                    modelId = modelId,
                    operationName = lastOp,
                    httpCode = httpErr?.statusCode,
                    latencyMs = elapsed,
                    message = buildString {
                        append(err.localizedMessage ?: err.message ?: "Real video test clip failed.")
                        if (httpErr != null && httpErr.rawDetail.isNotBlank() && !err.message.orEmpty().contains(httpErr.rawDetail)) {
                            append(" Details: ${httpErr.rawDetail}")
                        }
                    }
                )
            }
        )
    }

    suspend fun generateClip(
        modelId: String,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        resolution: VideoResolution,
        durationSeconds: Int,
        referencePayloads: List<VeoReferencePayload>,
        outputFile: File,
        lastFrameOutputFile: File,
        existingOperationName: String? = null,
        onStatusUpdate: suspend (stage: SceneStatus, status: String, operationName: String?) -> Unit
    ): Result<VeoClipResult> = withContext(Dispatchers.IO) {
        val key = apiKey()
        if (key.isBlank() || key == "MY_VEO_API_KEY") {
            return@withContext Result.failure(VeoNotConfiguredException(configurationGuidance()))
        }

        try {
            val useInteractions = if (!existingOperationName.isNullOrBlank()) {
                existingOperationName.startsWith(INTERACTION_OP_PREFIX)
            } else {
                isInteractionsModel(modelId)
            }

            if (useInteractions) {
                generateClipViaInteractions(
                    key = key,
                    modelId = modelId,
                    prompt = prompt,
                    aspectRatio = aspectRatio,
                    resolution = resolution,
                    durationSeconds = durationSeconds,
                    referencePayloads = referencePayloads.take(3),
                    outputFile = outputFile,
                    lastFrameOutputFile = lastFrameOutputFile,
                    existingOperationName = existingOperationName,
                    onStatusUpdate = onStatusUpdate
                )
            } else {
                generateClipViaVeoPredict(
                    key = key,
                    modelId = modelId,
                    prompt = prompt,
                    aspectRatio = aspectRatio,
                    resolution = resolution,
                    durationSeconds = durationSeconds,
                    referencePayloads = referencePayloads.take(3),
                    outputFile = outputFile,
                    lastFrameOutputFile = lastFrameOutputFile,
                    existingOperationName = existingOperationName,
                    onStatusUpdate = onStatusUpdate
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Video clip generation failed (model=$modelId)", e)
            Result.failure(e)
        }
    }

    private suspend fun generateClipViaInteractions(
        key: String,
        modelId: String,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        resolution: VideoResolution,
        durationSeconds: Int,
        referencePayloads: List<VeoReferencePayload>,
        outputFile: File,
        lastFrameOutputFile: File,
        existingOperationName: String?,
        onStatusUpdate: suspend (stage: SceneStatus, status: String, operationName: String?) -> Unit
    ): Result<VeoClipResult> {
        var operationName: String
        val videoAsset: ExtractedVideo

        if (!existingOperationName.isNullOrBlank()) {
            operationName = existingOperationName
            val interactionId = existingOperationName.removePrefix(INTERACTION_OP_PREFIX).trim()
            onStatusUpdate(SceneStatus.GENERATING, "Resuming saved Omni job…", operationName)
            videoAsset = pollInteraction(
                key = key,
                interactionId = interactionId,
                operationName = operationName,
                onTick = { attempt ->
                    onStatusUpdate(
                        SceneStatus.GENERATING,
                        "Processing on $modelId (${attempt * (POLL_INTERVAL_MS / 1000)}s)…",
                        operationName
                    )
                }
            )
        } else {
            onStatusUpdate(SceneStatus.GENERATING, "Submitting to $modelId…", null)
            val bodyJson = buildOmniInteractionBody(
                modelId = modelId,
                prompt = prompt,
                aspectRatio = aspectRatio,
                resolution = resolution,
                durationSeconds = durationSeconds,
                referencePayloads = referencePayloads
            )
            val request = Request.Builder()
                .url("$BASE_URL/interactions")
                .addHeader("x-goog-api-key", key)
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val startJson = client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw mapHttpError(response.code, rawBody, modelId)
                }
                JSONObject(rawBody)
            }

            val interactionId = startJson.optString("id").trim()
            operationName = if (interactionId.isNotBlank()) "$INTERACTION_OP_PREFIX$interactionId" else ""
            if (operationName.isNotBlank()) {
                onStatusUpdate(SceneStatus.GENERATING, "Generating clip on $modelId…", operationName)
            }

            val status = startJson.optString("status").lowercase()
            if (status == "failed" || status == "cancelled") {
                val errObj = startJson.optJSONObject("error")
                val code = errObj?.optInt("code", 400) ?: 400
                val msg = errObj?.optString("message").orEmpty().ifBlank { "Interaction ended with status: $status" }
                throw VeoHttpException(code, "Gemini Omni failed ($status): $msg", rawDetail = msg)
            }

            val immediateVideo = extractInteractionVideo(startJson)
            videoAsset = when {
                immediateVideo != null -> immediateVideo
                interactionId.isNotBlank() -> pollInteraction(
                    key = key,
                    interactionId = interactionId,
                    operationName = operationName,
                    onTick = { attempt ->
                        onStatusUpdate(
                            SceneStatus.GENERATING,
                            "Generating clip (${attempt * (POLL_INTERVAL_MS / 1000)}s elapsed)…",
                            operationName
                        )
                    }
                )
                else -> throw IOException("Gemini Omni returned neither video output nor an interaction ID to poll.")
            }
        }

        onStatusUpdate(SceneStatus.DOWNLOADING, "Saving & verifying MP4 clip…", operationName.ifBlank { null })
        outputFile.parentFile?.mkdirs()
        when (videoAsset) {
            is ExtractedVideo.InlineBase64 -> writeBase64Video(videoAsset.base64Data, outputFile)
            is ExtractedVideo.UriRef -> downloadVideo(key, videoAsset.uri, outputFile)
        }

        val meta = inspectVideo(outputFile)
        val savedLastFrame = extractLastFrame(outputFile, meta.durationMs, lastFrameOutputFile)

        return Result.success(
            VeoClipResult(
                operationName = operationName,
                outputFile = outputFile,
                lastFrameFile = savedLastFrame,
                durationMs = meta.durationMs,
                width = meta.width,
                height = meta.height
            )
        )
    }

    private suspend fun pollInteraction(
        key: String,
        interactionId: String,
        operationName: String,
        onTick: suspend (Int) -> Unit
    ): ExtractedVideo {
        for (attempt in 1..MAX_POLL_ATTEMPTS) {
            delay(POLL_INTERVAL_MS)
            onTick(attempt)

            val request = Request.Builder()
                .url("$BASE_URL/interactions/$interactionId")
                .addHeader("x-goog-api-key", key)
                .get()
                .build()

            val extracted = withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw mapHttpError(
                            code = response.code,
                            rawBody = body,
                            target = "interaction/$interactionId",
                            isOperationLookup = true
                        )
                    }
                    val json = JSONObject(body)
                    val status = json.optString("status").lowercase()
                    if (status == "failed" || status == "cancelled") {
                        val errObj = json.optJSONObject("error")
                        val code = errObj?.optInt("code", 400) ?: 400
                        val errMsg = errObj?.optString("message").orEmpty()
                            .ifBlank { "Interaction ended with status: $status" }
                        throw VeoHttpException(code, "Gemini Omni failed ($status): $errMsg", rawDetail = errMsg)
                    }
                    val video = extractInteractionVideo(json)
                    if (video != null) return@use video
                    if (status == "completed" || status == "incomplete") {
                        throw IOException("Gemini Omni finished ($status) without returning an MP4 video payload.")
                    }
                    null
                }
            }
            if (extracted != null) return extracted
        }
        throw IOException("Timed out waiting for Gemini Omni video generation. Saved job ID $operationName can be resumed via Render Missing.")
    }

    private suspend fun generateClipViaVeoPredict(
        key: String,
        modelId: String,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        resolution: VideoResolution,
        durationSeconds: Int,
        referencePayloads: List<VeoReferencePayload>,
        outputFile: File,
        lastFrameOutputFile: File,
        existingOperationName: String?,
        onStatusUpdate: suspend (stage: SceneStatus, status: String, operationName: String?) -> Unit
    ): Result<VeoClipResult> {
        val operationName = if (!existingOperationName.isNullOrBlank()) {
            onStatusUpdate(SceneStatus.GENERATING, "Resuming saved Veo operation…", existingOperationName)
            existingOperationName
        } else {
            onStatusUpdate(SceneStatus.GENERATING, "Submitting to $modelId…", null)
            startPrediction(
                key = key,
                modelId = modelId,
                prompt = prompt,
                aspectRatio = aspectRatio,
                resolution = resolution,
                durationSeconds = durationSeconds,
                referencePayloads = referencePayloads
            )
        }

        onStatusUpdate(SceneStatus.GENERATING, "Rendering clip on $modelId…", operationName)

        val videoUri = pollOperation(
            key = key,
            operationName = operationName,
            onTick = { attempt ->
                onStatusUpdate(
                    SceneStatus.GENERATING,
                    "Rendering (${attempt * (POLL_INTERVAL_MS / 1000)}s elapsed)…",
                    operationName
                )
            }
        )

        onStatusUpdate(SceneStatus.DOWNLOADING, "Downloading & verifying MP4 clip…", operationName)
        outputFile.parentFile?.mkdirs()
        downloadVideo(key, videoUri, outputFile)

        val meta = inspectVideo(outputFile)
        val savedLastFrame = extractLastFrame(outputFile, meta.durationMs, lastFrameOutputFile)

        return Result.success(
            VeoClipResult(
                operationName = operationName,
                outputFile = outputFile,
                lastFrameFile = savedLastFrame,
                durationMs = meta.durationMs,
                width = meta.width,
                height = meta.height
            )
        )
    }

    private fun startPrediction(
        key: String,
        modelId: String,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        resolution: VideoResolution,
        durationSeconds: Int,
        referencePayloads: List<VeoReferencePayload>
    ): String {
        val bodyJson = buildVeoRequestBody(
            prompt = prompt,
            aspectRatio = aspectRatio,
            resolution = resolution,
            durationSeconds = durationSeconds,
            referencePayloads = referencePayloads
        )

        val request = Request.Builder()
            .url("$BASE_URL/models/$modelId:predictLongRunning")
            .addHeader("x-goog-api-key", key)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw mapHttpError(response.code, responseBody, modelId)
            }
            val json = JSONObject(responseBody)
            val opName = json.optString("name")
            if (opName.isBlank()) {
                throw IOException("Veo API did not return an operation name.")
            }
            return opName
        }
    }

    private suspend fun pollOperation(
        key: String,
        operationName: String,
        onTick: suspend (Int) -> Unit
    ): String {
        val cleanName = operationName.trimStart('/')
        for (attempt in 1..MAX_POLL_ATTEMPTS) {
            delay(POLL_INTERVAL_MS)
            onTick(attempt)

            val request = Request.Builder()
                .url("$BASE_URL/$cleanName")
                .addHeader("x-goog-api-key", key)
                .get()
                .build()

            val resultUri = withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw mapHttpError(
                            code = response.code,
                            rawBody = body,
                            target = "operation",
                            isOperationLookup = true
                        )
                    }
                    val json = JSONObject(body)
                    if (json.has("error")) {
                        val errObj = json.optJSONObject("error")
                        val errCode = errObj?.optInt("code", 500) ?: 500
                        val errMsg = errObj?.optString("message").orEmpty().ifBlank { "Veo operation failed." }
                        throw VeoHttpException(errCode, "Veo operation failed (code $errCode): $errMsg", rawDetail = errMsg)
                    }
                    if (!json.optBoolean("done", false)) {
                        return@use null
                    }
                    val generatedSamples = json
                        .optJSONObject("response")
                        ?.optJSONObject("generateVideoResponse")
                        ?.optJSONArray("generatedSamples")

                    val uri = generatedSamples
                        ?.optJSONObject(0)
                        ?.optJSONObject("video")
                        ?.optString("uri")

                    if (uri.isNullOrBlank()) {
                        val reasons = json
                            .optJSONObject("response")
                            ?.optJSONObject("generateVideoResponse")
                            ?.optJSONArray("raiMediaFilteredReasons")
                        if (reasons != null && reasons.length() > 0) {
                            throw IOException("Clip filtered by safety policy: ${reasons.optString(0)}")
                        }
                        throw IOException("Veo completed without returning a downloadable video URI.")
                    }
                    uri
                }
            }

            if (resultUri != null) {
                return resultUri
            }
        }
        throw IOException("Timed out waiting for Veo operation. Saved ID ($operationName) can be resumed via Render Missing.")
    }

    private fun writeBase64Video(base64Data: String, destination: File) {
        val bytes = Base64.decode(base64Data, Base64.DEFAULT)
        destination.outputStream().use { out ->
            out.write(bytes)
        }
        if (!destination.exists() || destination.length() < 1024L) {
            throw IOException("Decoded MP4 video is empty or corrupted (${destination.length()} bytes).")
        }
    }

    private fun downloadVideo(key: String, videoUri: String, destination: File) {
        val requestBuilder = Request.Builder().url(videoUri).get()
        if (videoUri.contains("generativelanguage.googleapis.com")) {
            requestBuilder.addHeader("x-goog-api-key", key)
        }
        client.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw mapHttpError(response.code, response.body?.string().orEmpty(), "download")
            }
            val body = response.body ?: throw IOException("Empty video response body.")
            destination.outputStream().use { out ->
                body.byteStream().copyTo(out)
            }
        }
        if (!destination.exists() || destination.length() < 1024L) {
            throw IOException("Downloaded MP4 file is empty or corrupted (${destination.length()} bytes).")
        }
    }

    private fun extractLastFrame(videoFile: File, durationMs: Long, outputFrame: File): File? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val targetUs = ((durationMs - 200L).coerceAtLeast(0L)) * 1000L
            val frame = retriever.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null
            outputFrame.parentFile?.mkdirs()
            outputFrame.outputStream().use { out ->
                frame.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
            frame.recycle()
            outputFrame.takeIf { it.exists() && it.length() > 0L }
        } catch (e: Exception) {
            Log.w(TAG, "Could not extract last frame from ${videoFile.name}: ${e.message}")
            null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private data class VideoMeta(val durationMs: Long, val width: Int, val height: Int)

    private fun inspectVideo(file: File): VideoMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            VideoMeta(dur, w, h)
        } catch (_: Exception) {
            VideoMeta(0L, 0, 0)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    companion object {
        fun isInteractionsModel(modelId: String): Boolean =
            modelId.startsWith("gemini-omni", ignoreCase = true)

        fun isRetiredVeoPreviewModel(modelId: String): Boolean =
            modelId in setOf(
                "veo-3.1-generate-preview",
                "veo-3.1-fast-generate-preview",
                "veo-3.1-lite-generate-preview"
            )

        fun buildVeoRequestBody(
            prompt: String,
            aspectRatio: VideoAspectRatio,
            resolution: VideoResolution,
            durationSeconds: Int,
            referencePayloads: List<VeoReferencePayload>
        ): JSONObject {
            val effectiveDuration = if (referencePayloads.isNotEmpty() || resolution == VideoResolution.FULL_HD_1080) {
                8
            } else {
                when (durationSeconds) {
                    4, 6, 8 -> durationSeconds
                    else -> 8
                }
            }

            val instance = JSONObject().apply {
                put("prompt", prompt)
                if (referencePayloads.isNotEmpty()) {
                    val refs = JSONArray()
                    referencePayloads.take(3).forEach { ref ->
                        refs.put(
                            JSONObject().apply {
                                put("referenceType", "asset")
                                put(
                                    "image",
                                    JSONObject().apply {
                                        put("mimeType", ref.mimeType)
                                        put("bytesBase64Encoded", ref.base64Jpeg)
                                    }
                                )
                            }
                        )
                    }
                    put("referenceImages", refs)
                }
            }

            val parameters = JSONObject().apply {
                put("aspectRatio", aspectRatio.apiValue)
                put("resolution", resolution.label)
                put("durationSeconds", effectiveDuration)
                put("sampleCount", 1)
            }

            return JSONObject().apply {
                put("instances", JSONArray().put(instance))
                put("parameters", parameters)
            }
        }

        fun buildOmniInteractionBody(
            modelId: String,
            prompt: String,
            aspectRatio: VideoAspectRatio,
            resolution: VideoResolution,
            durationSeconds: Int,
            referencePayloads: List<VeoReferencePayload>
        ): JSONObject {
            val clampedDuration = durationSeconds.coerceIn(3, 15)
            val inputArray = JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("type", "text")
                        put("text", prompt)
                    }
                )
                referencePayloads.take(3).forEach { ref ->
                    put(
                        JSONObject().apply {
                            put("type", "image")
                            put("mime_type", ref.mimeType)
                            put("data", ref.base64Jpeg)
                        }
                    )
                }
            }

            val responseFormat = JSONObject().apply {
                put("type", "video")
                put("delivery", "uri")
                put("aspect_ratio", aspectRatio.apiValue)
                put("resolution", resolution.label)
                put("duration", clampedDuration)
            }

            return JSONObject().apply {
                put("model", modelId)
                put("input", inputArray)
                put("response_format", responseFormat)
            }
        }

        internal fun extractInteractionVideo(json: JSONObject): ExtractedVideo? {
            // Check modern steps[].content[] structure first
            val steps = json.optJSONArray("steps")
            if (steps != null) {
                for (i in steps.length() - 1 downTo 0) {
                    val step = steps.optJSONObject(i) ?: continue
                    val content = step.optJSONArray("content") ?: continue
                    for (j in 0 until content.length()) {
                        val part = content.optJSONObject(j) ?: continue
                        parseVideoPart(part)?.let { return it }
                    }
                }
            }
            // Fallback: check outputs[] structure
            val outputs = json.optJSONArray("outputs")
            if (outputs != null) {
                for (i in 0 until outputs.length()) {
                    val part = outputs.optJSONObject(i) ?: continue
                    parseVideoPart(part)?.let { return it }
                }
            }
            return null
        }

        private fun parseVideoPart(part: JSONObject): ExtractedVideo? {
            val type = part.optString("type").lowercase()
            val mime = part.optString("mime_type", part.optString("mimeType", "video/mp4"))
            if (type != "video" && !mime.startsWith("video/")) return null
            val uri = part.optString("uri").trim()
            if (uri.isNotBlank()) return ExtractedVideo.UriRef(uri)
            val data = part.optString("data").trim()
            if (data.isNotBlank()) return ExtractedVideo.InlineBase64(data, mime)
            return null
        }

        fun mapHttpError(
            code: Int,
            rawBody: String,
            target: String,
            isOperationLookup: Boolean = false
        ): VeoHttpException {
            val errorObj = try { JSONObject(rawBody).optJSONObject("error") } catch (_: Exception) { null }
            val apiStatus = errorObj?.optString("status").orEmpty()
            val apiMessage = errorObj?.optString("message").orEmpty().ifBlank { rawBody.trim().take(280) }
            val statusDetail = listOfNotNull(
                apiStatus.takeIf { it.isNotBlank() },
                apiMessage.takeIf { it.isNotBlank() }
            ).joinToString(": ")

            val isRetired = isRetiredVeoPreviewModel(target)
            val friendly = when (code) {
                400 -> "HTTP 400 Invalid request for $target. ${statusDetail.ifBlank { "Check model parameters or prompt." }}"
                401, 403 -> "HTTP $code Access denied ($target). Verify VEO_API_KEY, billing, and API permissions. $statusDetail"
                404 -> when {
                    isOperationLookup -> "HTTP 404 Saved job expired or not found ($target). Press Render Missing to resubmit this scene cleanly. $statusDetail"
                    isRetired -> "HTTP 404 Model retired: Google shut down $target on October 22, 2026 on the Gemini API. Switch to Omni 1.2 Flash (${VeoModelOption.GEMINI_OMNI_FLASH.modelId}) in API Settings or on the project card. $statusDetail"
                    else -> "HTTP 404 Model or endpoint not found ($target). Switch to Omni 1.2 Flash or verify model access on your API key. $statusDetail"
                }
                429 -> "HTTP 429 Quota or rate limit reached. Wait briefly or check your Gemini API billing tier. $statusDetail"
                500, 502, 503, 504 -> "HTTP $code Video service temporarily unavailable ($target). Will auto-retry transient failures. $statusDetail"
                else -> "HTTP $code Video API error ($target). ${statusDetail.ifBlank { "Unexpected failure" }}"
            }
            return VeoHttpException(
                statusCode = code,
                message = friendly.trim(),
                rawDetail = statusDetail,
                isOperationExpired = (code == 404 && isOperationLookup)
            )
        }
    }
}
