package com.assetboard.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.assetboard.data.newId
import com.assetboard.domain.AssistantAttachment
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Local privacy-safe image loader for Vision-capable models.
 * Downscales selected screenshots/receipts/meal photos to <= 1280px and re-encodes as fresh JPEG
 * (automatically stripping EXIF/GPS metadata) before encoding as an OpenAI `image_url` data URL.
 */
object AssistantImageHelper {
    private const val MAX_EDGE = 1280
    private const val JPEG_QUALITY = 82

    suspend fun loadAttachment(context: Context, uri: Uri, label: String = "图片"): AssistantAttachment =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                ?: throw IllegalArgumentException("无法读取所选图片")
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "所选文件不是有效的图片" }

            var sample = 1
            while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > MAX_EDGE * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: throw IllegalArgumentException("无法解码所选图片")

            val scaled = scaleDown(decoded, MAX_EDGE)
            if (scaled !== decoded) decoded.recycle()

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            val width = scaled.width
            val height = scaled.height
            scaled.recycle()

            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            AssistantAttachment(
                id = newId(),
                mimeType = "image/jpeg",
                dataUrl = "data:image/jpeg;base64,$b64",
                label = label.ifBlank { "图片" },
                width = width,
                height = height,
            )
        }

    private fun scaleDown(src: Bitmap, maxEdge: Int): Bitmap {
        val maxDim = maxOf(src.width, src.height)
        if (maxDim <= maxEdge) return src
        val ratio = maxEdge.toFloat() / maxDim.toFloat()
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }
}
