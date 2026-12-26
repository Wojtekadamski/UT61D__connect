package com.wadamski.ut61dconnect.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Imports a bounded raster image, normalizes rotation and encoding, strips metadata. */
object SessionPhoto {
    const val MAX_INPUT_BYTES = 15 * 1024 * 1024
    private const val MAX_EDGE = 1600
    private const val MAX_SOURCE_EDGE = 25_000

    fun normalize(input: InputStream): ByteArray {
        val bytes = ByteArrayOutputStream().use { out ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (out.size() + count > MAX_INPUT_BYTES) throw IOException("Zdjęcie przekracza 15 MB.")
                out.write(buffer,0,count)
            }
            out.toByteArray()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..MAX_SOURCE_EDGE || bounds.outHeight !in 1..MAX_SOURCE_EDGE ||
            bounds.outMimeType !in listOf("image/jpeg", "image/png", "image/webp", "image/heif", "image/heic", "image/avif")) {
            throw IOException("Nieobsługiwany format zdjęcia.")
        }
        var sample = 1
        val edge = maxOf(bounds.outWidth,bounds.outHeight)
        while (edge / sample > MAX_EDGE * 2) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply {
            inSampleSize = sample
        }) ?: throw IOException("Nie można odczytać zdjęcia.")
        var scaled: Bitmap? = null
        var oriented: Bitmap? = null
        try {
            val scale = minOf(1f, MAX_EDGE.toFloat() / maxOf(bitmap.width,bitmap.height))
            val image = if (scale < 1f) Bitmap.createScaledBitmap(bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1), true).also { scaled = it } else bitmap
            val orientation = runCatching { ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val matrix = Matrix().apply {
                when (orientation) {
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f,1f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f,-1f)
                    ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f,1f) }
                    ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                    ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(-90f); postScale(-1f,1f) }
                    ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
                    else -> Unit
                }
            }
            val result = if (matrix.isIdentity) image else Bitmap.createBitmap(image,0,0,image.width,image.height,matrix,true).also { oriented = it }
            return ByteArrayOutputStream().use { out ->
                if (!result.compress(Bitmap.CompressFormat.JPEG, 85, out)) throw IOException("Nie można zakodować zdjęcia.")
                out.toByteArray().also { if (it.size > MeasurementStore.MAX_PHOTO_BYTES) throw IOException("Zdjęcie jest za duże.") }
            }
        } finally {
            if (oriented != null && oriented !== scaled && oriented !== bitmap) oriented?.recycle()
            if (scaled != null && scaled !== bitmap) scaled?.recycle()
            bitmap.recycle()
        }
    }
}
