package com.pedro.surco.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

object ArtStore {

    /** Por encima de esto la imagen se descarta: nadie necesita una portada de 25 MB en RAM. */
    private const val MAX_IMAGE_BYTES = 25 * 1024 * 1024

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
        if (bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) return null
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
            // Escritura atómica: el JPEG se vuelca a un temporal del mismo directorio y se
            // renombra encima del destino, sin borrar antes el archivo que está en uso.
            val tmp = File(output.parentFile, "$safeKey.jpg.tmp-${UUID.randomUUID()}")
            try {
                FileOutputStream(tmp).use { stream ->
                    if (!scaled.compress(Bitmap.CompressFormat.JPEG, 88, stream)) return null
                }
                try {
                    Files.move(tmp.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } catch (e: AtomicMoveNotSupportedException) {
                    Files.move(tmp.toPath(), output.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
            } finally {
                tmp.delete()
                if (scaled !== decoded) scaled.recycle()
                decoded.recycle()
            }
            output.absolutePath
        }.getOrNull()
    }

    /**
     * Borra las portadas extraídas que ya no referencia ninguna pista. Las personalizadas
     * (`custom_…`) no vienen en las rutas de las pistas, así que se conservan aquí: su
     * ciclo de vida lo lleva LibraryRepository al quitarlas o al restaurar una copia.
     */
    fun cleanup(context: Context, referencedPaths: Set<String>) {
        runCatching {
            artDir(context).listFiles()?.forEach { file ->
                if (file.isFile && !file.name.startsWith("custom_") && file.absolutePath !in referencedPaths) {
                    file.delete()
                }
            }
        }
    }
}
