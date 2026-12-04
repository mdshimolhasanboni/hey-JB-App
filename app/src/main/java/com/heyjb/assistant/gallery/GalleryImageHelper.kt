package com.heyjb.assistant.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class EncodedImagePayload(
    val base64: String,
    val mimeType: String
)

object GalleryImageHelper {

    suspend fun encodeUriToBase64(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1024
    ): Result<EncodedImagePayload> = withContext(Dispatchers.IO) {
        runCatching {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not read selected image.")
            val original = inputStream.use { BitmapFactory.decodeStream(it) }
                ?: throw IllegalStateException("Unsupported image format.")

            val scaled = scaleDown(original, maxDimension)
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
            if (scaled !== original) {
                scaled.recycle()
            }
            original.recycle()

            val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            EncodedImagePayload(base64 = encoded, mimeType = "image/jpeg")
        }
    }

    private fun scaleDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
