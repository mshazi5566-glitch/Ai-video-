package com.example

import com.example.data.ai.ExtractedVideo
import com.example.data.ai.VeoReferencePayload
import com.example.data.ai.VeoVideoService
import com.example.data.model.VeoModelOption
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoResolution
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoPipelineVerificationTest {

    @Test
    fun `detects retired veo preview models and accepts active gemini omni model`() {
        assertTrue(VeoVideoService.isRetiredVeoPreviewModel("veo-3.1-generate-preview"))
        assertTrue(VeoVideoService.isRetiredVeoPreviewModel("veo-3.1-fast-generate-preview"))
        assertTrue(VeoVideoService.isRetiredVeoPreviewModel("veo-3.1-lite-generate-preview"))
        assertFalse(VeoVideoService.isRetiredVeoPreviewModel("gemini-omni-1.2-flash"))

        assertTrue(VeoVideoService.isInteractionsModel("gemini-omni-1.2-flash"))
        assertFalse(VeoVideoService.isInteractionsModel("veo-3.1-generate-preview"))
        assertEquals(VeoModelOption.GEMINI_OMNI_FLASH, VeoModelOption.fromModelId("gemini-omni-1.2-flash"))
    }

    @Test
    fun `omni interaction payload matches REST spec with text and reference images`() {
        val body = VeoVideoService.buildOmniInteractionBody(
            modelId = "gemini-omni-1.2-flash",
            prompt = "One golden lion, one deer, one white rabbit, one brown monkey, four colourful birds running through a sunlit jungle.",
            aspectRatio = VideoAspectRatio.LANDSCAPE,
            resolution = VideoResolution.HD_720,
            durationSeconds = 8,
            referencePayloads = listOf(VeoReferencePayload("image/jpeg", "YWJj"))
        )

        assertEquals("gemini-omni-1.2-flash", body.getString("model"))
        val input = body.getJSONArray("input")
        assertEquals(2, input.length())
        assertEquals("text", input.getJSONObject(0).getString("type"))
        assertEquals("image", input.getJSONObject(1).getString("type"))
        assertEquals("image/jpeg", input.getJSONObject(1).getString("mime_type"))
        assertEquals("YWJj", input.getJSONObject(1).getString("data"))

        val format = body.getJSONObject("response_format")
        assertEquals("video", format.getString("type"))
        assertEquals("uri", format.getString("delivery"))
        assertEquals("16:9", format.getString("aspect_ratio"))
        assertEquals("720p", format.getString("resolution"))
        assertEquals(8, format.getInt("duration"))
    }

    @Test
    fun `legacy veo payload uses lowercase asset referenceType and integer duration`() {
        val body = VeoVideoService.buildVeoRequestBody(
            prompt = "Jungle chase scene",
            aspectRatio = VideoAspectRatio.PORTRAIT,
            resolution = VideoResolution.FULL_HD_1080,
            durationSeconds = 4,
            referencePayloads = listOf(VeoReferencePayload("image/jpeg", "ZGVm"))
        )

        val instance = body.getJSONArray("instances").getJSONObject(0)
        val ref = instance.getJSONArray("referenceImages").getJSONObject(0)
        assertEquals("asset", ref.getString("referenceType"))
        assertEquals("ZGVm", ref.getJSONObject("image").getString("bytesBase64Encoded"))

        val params = body.getJSONObject("parameters")
        assertEquals("9:16", params.getString("aspectRatio"))
        assertEquals("1080p", params.getString("resolution"))
        assertEquals(8, params.getInt("durationSeconds"))
        assertEquals(1, params.getInt("sampleCount"))
    }

    @Test
    fun `mapHttpError classifies fatal retired expired and transient errors accurately`() {
        val retired404 = VeoVideoService.mapHttpError(
            code = 404,
            rawBody = """{"error":{"status":"NOT_FOUND","message":"models/veo-3.1-generate-preview is not found"}}""",
            target = "veo-3.1-generate-preview"
        )
        assertTrue(retired404.isFatalBatchError)
        assertFalse(retired404.isOperationExpired)
        assertFalse(retired404.isTransient)
        assertTrue(retired404.message.contains("October 22, 2026"))
        assertTrue(retired404.message.contains("gemini-omni-1.2-flash"))

        val expiredOp = VeoVideoService.mapHttpError(
            code = 404,
            rawBody = """{"error":{"status":"NOT_FOUND","message":"Operation not found"}}""",
            target = "operation",
            isOperationLookup = true
        )
        assertTrue(expiredOp.isOperationExpired)
        assertFalse(expiredOp.isFatalBatchError)

        val billing403 = VeoVideoService.mapHttpError(
            code = 403,
            rawBody = """{"error":{"status":"PERMISSION_DENIED","message":"Billing not enabled"}}""",
            target = "gemini-omni-1.2-flash"
        )
        assertTrue(billing403.isBillingOrAuth)
        assertTrue(billing403.isFatalBatchError)
        assertTrue(billing403.message.contains("Billing not enabled"))

        val quota429 = VeoVideoService.mapHttpError(
            code = 429,
            rawBody = """{"error":{"status":"RESOURCE_EXHAUSTED","message":"Quota exceeded"}}""",
            target = "gemini-omni-1.2-flash"
        )
        assertTrue(quota429.isTransient)
        assertTrue(quota429.isRateLimit)
        assertFalse(quota429.isFatalBatchError)
    }

    @Test
    fun `extractInteractionVideo parses both steps uri and outputs base64 formats`() {
        val stepsUriJson = JSONObject().put(
            "steps",
            JSONArray().put(
                JSONObject()
                    .put("type", "model_output")
                    .put(
                        "content",
                        JSONArray().put(
                            JSONObject()
                                .put("type", "video")
                                .put("mime_type", "video/mp4")
                                .put("uri", "https://generativelanguage.googleapis.com/v1beta/files/abc:download?alt=media")
                        )
                    )
            )
        )
        val uriOut = VeoVideoService.extractInteractionVideo(stepsUriJson)
        assertTrue(uriOut is ExtractedVideo.UriRef)
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/files/abc:download?alt=media",
            (uriOut as ExtractedVideo.UriRef).uri
        )

        val outputsBase64Json = JSONObject().put(
            "outputs",
            JSONArray().put(
                JSONObject()
                    .put("type", "video")
                    .put("mime_type", "video/mp4")
                    .put("data", "AAAAIGZ0eXBpc29t")
            )
        )
        val inlineOut = VeoVideoService.extractInteractionVideo(outputsBase64Json)
        assertTrue(inlineOut is ExtractedVideo.InlineBase64)
        assertEquals("AAAAIGZ0eXBpc29t", (inlineOut as ExtractedVideo.InlineBase64).base64Data)
    }
}
