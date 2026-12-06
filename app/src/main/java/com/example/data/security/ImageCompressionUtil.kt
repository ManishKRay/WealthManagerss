package com.example.data.security

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object ImageCompressionUtil {
    /**
     * Copies a Photo Picker URI into internal storage with smart downscaling (max 1280px edge)
     * and JPEG compression (75% quality — ~75-85% size reduction) without requiring storage permissions.
     */
    suspend fun compressAndSaveUri(context: Context, uri: Uri, prefix: String = "att"): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOptions) }

                val maxEdge = 1280
                var sampleSize = 1
                val rawWidth = boundsOptions.outWidth
                val rawHeight = boundsOptions.outHeight
                if (rawWidth > maxEdge || rawHeight > maxEdge) {
                    val halfW = rawWidth / 2
                    val halfH = rawHeight / 2
                    while ((halfW / sampleSize) >= maxEdge && (halfH / sampleSize) >= maxEdge) {
                        sampleSize *= 2
                    }
                }

                val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOptions)
                } ?: return@runCatching null

                val scale = minOf(1f, maxEdge.toFloat() / maxOf(decoded.width, decoded.height).toFloat())
                val finalBitmap = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * scale).toInt().coerceAtLeast(1),
                        (decoded.height * scale).toInt().coerceAtLeast(1),
                        true
                    ).also { if (it !== decoded) decoded.recycle() }
                } else {
                    decoded
                }

                val dir = File(context.filesDir, "attachments").apply { if (!exists()) mkdirs() }
                val outFile = File(dir, "${prefix}_${UUID.randomUUID().toString().take(8)}.jpg")
                FileOutputStream(outFile).use { fos ->
                    finalBitmap.compress(Bitmap.CompressFormat.JPEG, 74, fos)
                }
                finalBitmap.recycle()
                outFile.absolutePath
            }.getOrNull()
        }
}
