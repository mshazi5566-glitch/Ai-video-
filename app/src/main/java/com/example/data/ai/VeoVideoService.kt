package com.example.data.ai

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Log
import com.example.BuildConfig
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
private const val POLL_INTERVAL_MS = 8_000L
private const val MAX_POLL_ATTEMPTS = 45 // ~6 minutes per clip max

class VeoNotConfiguredException(message: String) : IllegalStateException(message)

class VeoHttpException(
    val statusCode: Int,
    override val message: String
) : IOException(message) {
    val isTransient: Boolean
        get() = statusCode in listOf(429, 500, 502, 503, 504)
    val isRateLimit: Boolean
        get() = statusCode == 429
    val isBillingOrAuth: Boolean
        get() = statusCode == 401 || statusCode == 403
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
    val displayName: String = ""
)

class VeoVideoService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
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
        "Veo 3.1 requires VEO_API_KEY in AI Studio Secrets with a billed Google Cloud / Gemini API project enabled for Veo access. Gemini story planning already works without an API key."

    /**
     * Real authenticated probe to verify VEO_API_KEY validity, model visibility, and access status.
     * Never exposes or logs the API key value.
     */
    suspend fun testConnection(modelId: String): VeoConnectionTestResult = withContext(Dispatchers.IO) {
        val key = apiKey()
        if (key.isBlank() || key == "MY_VEO_API_KEY") {
            return@withContext VeoConnectionTestResult(
                ok = false,
                modelId = modelId,
                httpCode = null,
                latencyMs = 0L,
                message = "VEO_API_KEY is not configured in AI Studio Secrets yet."
            )
        }
        val started = System.currentTimeMillis()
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
                        message = mapped.message
                    )
                }
                val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
                val displayName = json.optString("displayName", modelId)
                val desc = json.optString("description").take(120)
                VeoConnectionTestResult(
                    ok = true,
                    modelId = modelId,
                    httpCode = response.code,
                    latencyMs = elapsed,
                    displayName = displayName,
                    message = "Model reachable ($displayName, HTTP ${response.code}, ${elapsed}ms). ${if (desc.isNotBlank()) desc else "Ready for video generation if billing quota is active."}"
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
                message = "Network error testing Veo endpoint: ${e.localizedMessage ?: "Unknown error"}"
            )
        }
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
        onStatusUpdate: suspend (status: String, operationName: String?) -> Unit
    ): Result<VeoClipResult> = withContext(Dispatchers.IO) {
        val key = apiKey()
        if (key.isBlank() || key == "MY_VEO_API_KEY") {
            return@withContext Result.failure(VeoNotConfiguredException(configurationGuidance()))
        }

        try {
            val operationName = if (!existingOperationName.isNullOrBlank()) {
                existingOperationName
            } else {
                onStatusUpdate("Submitting to $modelId…", null)
                startPrediction(
                    key = key,
                    modelId = modelId,
                    prompt = prompt,
                    aspectRatio = aspectRatio,
                    resolution = resolution,
                    durationSeconds = durationSeconds,
                    referencePayloads = referencePayloads.take(3)
                )
            }

            onStatusUpdate("Rendering clip on Veo…", operationName)

            val videoUri = pollOperation(
                key = key,
                operationName = operationName,
                onTick = { attempt ->
                    onStatusUpdate("Rendering (${attempt * (POLL_INTERVAL_MS / 1000)}s elapsed)…", operationName)
                }
            )

            onStatusUpdate("Downloading MP4 clip…", operationName)
            outputFile.parentFile?.mkdirs()
            downloadVideo(key, videoUri, outputFile)

            val meta = inspectVideo(outputFile)
            val savedLastFrame = extractLastFrame(outputFile, meta.durationMs, lastFrameOutputFile)

            Result.success(
                VeoClipResult(
                    operationName = operationName,
                    outputFile = outputFile,
                    lastFrameFile = savedLastFrame,
                    durationMs = meta.durationMs,
                    width = meta.width,
                    height = meta.height
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Veo clip generation failed", e)
            Result.failure(e)
        }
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
                referencePayloads.forEach { ref ->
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

        val bodyJson = JSONObject().apply {
            put("instances", JSONArray().put(instance))
            put("parameters", parameters)
        }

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
                        throw mapHttpError(response.code, body, "operation")
                    }
                    val json = JSONObject(body)
                    if (json.has("error")) {
                        val errMsg = json.optJSONObject("error")?.optString("message")
                            ?: "Veo operation failed."
                        throw IOException(errMsg)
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
        throw IOException("Timed out waiting for Veo video generation to finish.")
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
            throw IOException("Downloaded MP4 file is empty or corrupted.")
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

    private fun mapHttpError(code: Int, rawBody: String, target: String): VeoHttpException {
        val apiMessage = try {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        } catch (_: Exception) {
            rawBody.take(240)
        }
        val friendly = when (code) {
            400 -> "Invalid Veo request for $target: ${apiMessage.ifBlank { "check parameters or model support." }}"
            401, 403 -> "Veo API access denied (HTTP $code). Verify VEO_API_KEY, billing setup, and Veo 3.1 access. $apiMessage"
            404 -> "Model or operation not found ($target). Verify Veo 3.1 availability on your API key. $apiMessage"
            429 -> "Veo quota or rate limit reached (HTTP 429). Wait or check your billing tier. $apiMessage"
            503, 504 -> "Veo service is temporarily busy (HTTP $code). Retrying automatically when possible."
            else -> "Veo API error (HTTP $code): ${apiMessage.ifBlank { "Unexpected failure" }}"
        }
        return VeoHttpException(code, friendly)
    }
}
