package com.pedro.surco.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

object ArtStore {

    fun artDir(context: Context): File = File(context.filesDir, "art").apply { mkdirs() }

    fun md5Hex(text: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun stableId(path: String): String = md5Hex(path).take(20)

    /**
     * Decodifica una imagen incrustada, la reduce a [maxSize] píxeles y la guarda como JPEG.
     * Devuelve la ruta absoluta del archivo o null si la imagen no se puede leer.
     */
    fun saveArtwork(context: Context, key: String, bytes: ByteArray, maxSize: Int = 720): String? {
        if (bytes.isEmpty()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSize) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
            val largest = max(decoded.width, decoded.height)
            val scaled = if (largest > maxSize) {
                val ratio = maxSize.toFloat() / largest
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * ratio).roundToInt().coerceAtLeast(1),
                    (decoded.height * ratio).roundToInt().coerceAtLeast(1),
                    true,
                )
            } else {
                decoded
            }
            val safeKey = key.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val output = File(artDir(context), "$safeKey.jpg")
            FileOutputStream(output).use { stream ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, stream)
            }
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            output.absolutePath
        }.getOrNull()
    }

    fun cleanup(context: Context, referencedPaths: Set<String>) {
        runCatching {
            artDir(context).listFiles()?.forEach { file ->
                if (file.isFile && file.absolutePath !in referencedPaths) file.delete()
            }
        }
    }
}
