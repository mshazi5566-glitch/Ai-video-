package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.data.model.ReferenceImageItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

class ReferenceImageManager(private val context: Context) {

    private val refDir: File
        get() = File(context.filesDir, "references").apply { mkdirs() }

    suspend fun importUri(uri: Uri, isCharacter: Boolean, indexLabel: Int): Result<ReferenceImageItem> =
        withContext(Dispatchers.IO) {
            try {
                val id = UUID.randomUUID().toString().replace("-", "").take(12)
                val dest = File(refDir, "${if (isCharacter) "char" else "ref"}_$id.jpg")

                val bitmap = decodeScaledBitmap(uri, maxEdge = 1280)
                    ?: return@withContext Result.failure(IllegalArgumentException("Could not decode selected image."))

                dest.outputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }
                bitmap.recycle()

                val label = if (isCharacter) "Character $indexLabel" else "Reference $indexLabel"
                Result.success(
                    ReferenceImageItem(
                        id = id,
                        localPath = dest.absolutePath,
                        mimeType = "image/jpeg",
                        label = label,
                        isCharacter = isCharacter
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun loadBitmapForGemini(item: ReferenceImageItem, maxEdge: Int = 768): Bitmap? =
        withContext(Dispatchers.IO) {
            val file = File(item.localPath)
            if (!file.exists()) return@withContext null
            decodeScaledBitmapFromFile(file, maxEdge)
        }

    suspend fun encodeBase64ForVeo(item: ReferenceImageItem, maxEdge: Int = 1024): String? =
        encodeBase64FromFile(item.localPath, maxEdge)

    suspend fun encodeBase64FromFile(localPath: String, maxEdge: Int = 1024): String? =
        withContext(Dispatchers.IO) {
            val file = File(localPath)
            if (!file.exists()) return@withContext null
            val bitmap = decodeScaledBitmapFromFile(file, maxEdge) ?: return@withContext null
            val bytes = ByteArrayOutputStream().use { bos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, bos)
                bos.toByteArray()
            }
            bitmap.recycle()
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        }

    fun deleteLocalCopy(item: ReferenceImageItem) {
        try {
            File(item.localPath).delete()
        } catch (_: Exception) {
        }
    }

    private fun decodeScaledBitmap(uri: Uri, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null
        return scaleDownIfNeeded(decoded, maxEdge)
    }

    private fun decodeScaledBitmapFromFile(file: File, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
        return scaleDownIfNeeded(decoded, maxEdge)
    }

    private fun computeInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var inSample = 1
        val largest = maxOf(width, height)
        while (largest / inSample > maxEdge * 2) {
            inSample *= 2
        }
        return inSample.coerceAtLeast(1)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }
}
