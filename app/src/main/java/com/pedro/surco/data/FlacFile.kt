package com.pedro.surco.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.Locale

/**
 * Lectura y escritura de metadatos FLAC (bloques STREAMINFO, VORBIS_COMMENT y PICTURE).
 * No toca los frames de audio: al editar, se copian tal cual después de reconstruir la cabecera.
 */
object FlacFile {
    const val TYPE_STREAMINFO = 0
    const val TYPE_PADDING = 1
    const val TYPE_APPLICATION = 2
    const val TYPE_SEEKTABLE = 3
    const val TYPE_VORBIS_COMMENT = 4
    const val TYPE_CUESHEET = 5
    const val TYPE_PICTURE = 6

    // Techos de memoria: el escáner procesa varios archivos a la vez y conserva cada bloque
    // en RAM, así que una cabecera de decenas de MB por archivo multiplicaba el consumo.
    private const val MAX_METADATA_BLOCK_BYTES = 32 * 1024 * 1024
    private const val MAX_TOTAL_METADATA_BYTES = 48 * 1024 * 1024

    data class StreamInfo(
        val minBlockSize: Int,
        val maxBlockSize: Int,
        val sampleRate: Int,
        val channels: Int,
        val bitsPerSample: Int,
        val totalSamples: Long,
    ) {
        val durationMs: Long
            get() = if (sampleRate > 0) (totalSamples * 1000L) / sampleRate else 0L
    }

    data class VorbisComment(
        val vendor: String,
        val comments: List<Pair<String, String>>,
    ) {
        fun first(vararg keys: String): String? {
            for (key in keys) {
                val found = comments.firstOrNull {
                    it.first.equals(key, ignoreCase = true) && it.second.isNotBlank()
                }
                if (found != null) return found.second.trim()
            }
            return null
        }

        fun all(key: String): List<String> = comments
            .filter { it.first.equals(key, ignoreCase = true) }
            .flatMap { it.second.split('\u0000') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    data class Picture(
        val type: Int,
        val mime: String,
        val description: String,
        val width: Int,
        val height: Int,
        val depth: Int,
        val colors: Int,
        val data: ByteArray,
    ) {
        val isFrontCover: Boolean get() = type == 3
    }

    data class Block(val type: Int, val payload: ByteArray)

    data class FlacData(
        val blocks: List<Block>,
        val audioOffset: Long,
        val streamInfo: StreamInfo?,
        val vorbis: VorbisComment?,
        val pictures: List<Picture>,
    )

    @Throws(IOException::class)
    fun read(file: File): FlacData {
        if (!file.isFile) throw IOException("El archivo ya no existe")
        val fileLength = file.length()
        RandomAccessFile(file, "r").use { raf ->
            val magic = ByteArray(4)
            raf.readFully(magic)
            if (!magic.contentEquals(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))) {
                throw IOException("No es un archivo FLAC válido")
            }

            val blocks = mutableListOf<Block>()
            var isLast = false
            var totalMetadata = 4L
            while (!isLast) {
                val header = raf.read()
                if (header < 0) throw IOException("Cabecera FLAC incompleta")
                isLast = (header and 0x80) != 0
                val type = header and 0x7F
                if (type == 127) throw IOException("Bloque de metadatos FLAC desconocido")
                val lb0 = raf.read()
                val lb1 = raf.read()
                val lb2 = raf.read()
                if (lb0 < 0 || lb1 < 0 || lb2 < 0) throw IOException("Cabecera FLAC incompleta")
                val len = ((lb0 and 0xFF) shl 16) or
                    ((lb1 and 0xFF) shl 8) or
                    (lb2 and 0xFF)
                if (len < 0 || len > MAX_METADATA_BLOCK_BYTES) throw IOException("Bloque FLAC demasiado grande")
                totalMetadata += 4L + len
                if (totalMetadata > MAX_TOTAL_METADATA_BYTES || raf.filePointer + len > fileLength) {
                    throw IOException("Metadatos FLAC dañados o incompletos")
                }
                val payload = ByteArray(len)
                raf.readFully(payload)
                blocks.add(Block(type, payload))
            }

            val audioOffset = raf.filePointer
            val streamInfo = blocks.firstOrNull { it.type == TYPE_STREAMINFO }?.let {
                runCatching { parseStreamInfo(it.payload) }.getOrNull()
            }
            val vorbis = blocks.firstOrNull { it.type == TYPE_VORBIS_COMMENT }?.let {
                runCatching { parseVorbis(it.payload) }.getOrNull()
            }
            val pictures = blocks.filter { it.type == TYPE_PICTURE }.mapNotNull {
                runCatching { parsePicture(it.payload) }.getOrNull()
            }
            return FlacData(blocks, audioOffset, streamInfo, vorbis, pictures)
        }
    }

    fun parseStreamInfo(payload: ByteArray): StreamInfo? {
        if (payload.size < 34) return null
        val b0 = payload[10].toInt() and 0xFF
        val b1 = payload[11].toInt() and 0xFF
        val b2 = payload[12].toInt() and 0xFF
        val b3 = payload[13].toInt() and 0xFF
        val b4 = payload[14].toInt() and 0xFF
        val b5 = payload[15].toInt() and 0xFF
        val b6 = payload[16].toInt() and 0xFF
        val b7 = payload[17].toInt() and 0xFF

        val minBlock = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
        val maxBlock = ((payload[2].toInt() and 0xFF) shl 8) or (payload[3].toInt() and 0xFF)
        val sampleRate = (b0 shl 12) or (b1 shl 4) or (b2 ushr 4)
        val channels = ((b2 ushr 1) and 0x07) + 1
        val bitsPerSample = (((b2 and 0x01) shl 4) or (b3 ushr 4)) + 1
        val totalSamples = ((b3 and 0x0F).toLong() shl 32) or
            (b4.toLong() shl 24) or
            (b5.toLong() shl 16) or
            (b6.toLong() shl 8) or
            b7.toLong()
        if (sampleRate <= 0) return null
        return StreamInfo(minBlock, maxBlock, sampleRate, channels, bitsPerSample, totalSamples)
    }

    fun parseVorbis(payload: ByteArray): VorbisComment {
        var pos = 0
        fun requireBytes(count: Int) {
            if (count < 0 || pos + count > payload.size) throw IOException("Vorbis comment incompleto")
        }
        requireBytes(4)
        val vendorLen = leInt(payload, pos)
        pos += 4
        requireBytes(vendorLen)
        val vendor = String(payload, pos, vendorLen, Charsets.UTF_8)
        pos += vendorLen
        requireBytes(4)
        val count = leInt(payload, pos)
        pos += 4
        if (count < 0 || count > 1_000_000) throw IOException("Vorbis comment inválido")
        val comments = ArrayList<Pair<String, String>>(count)
        repeat(count) {
            requireBytes(4)
            val len = leInt(payload, pos)
            pos += 4
            requireBytes(len)
            val entry = String(payload, pos, len, Charsets.UTF_8)
            pos += len
            val eq = entry.indexOf('=')
            if (eq > 0) {
                comments.add(entry.substring(0, eq) to entry.substring(eq + 1))
            }
        }
        return VorbisComment(vendor, comments)
    }

    fun encodeVorbis(vendor: String, comments: List<Pair<String, String>>): ByteArray {
        val out = ByteArrayOutputStream()
        val vendorBytes = vendor.toByteArray(Charsets.UTF_8)
        writeLeInt(out, vendorBytes.size)
        out.write(vendorBytes)
        writeLeInt(out, comments.size)
        for ((key, value) in comments) {
            val entry = "${key}=${value}".toByteArray(Charsets.UTF_8)
            writeLeInt(out, entry.size)
            out.write(entry)
        }
        return out.toByteArray()
    }

    fun parsePicture(payload: ByteArray): Picture {
        var pos = 0
        fun require(count: Int) {
            if (count < 0 || pos + count > payload.size) throw IOException("Imagen FLAC incompleta")
        }
        require(4)
        val type = beInt(payload, pos); pos += 4
        require(4)
        val mimeLen = beInt(payload, pos); pos += 4
        require(mimeLen)
        val mime = String(payload, pos, mimeLen, Charsets.US_ASCII); pos += mimeLen
        require(4)
        val descLen = beInt(payload, pos); pos += 4
        require(descLen)
        val description = String(payload, pos, descLen, Charsets.UTF_8); pos += descLen
        require(20)
        val width = beInt(payload, pos); pos += 4
        val height = beInt(payload, pos); pos += 4
        val depth = beInt(payload, pos); pos += 4
        val colors = beInt(payload, pos); pos += 4
        val dataLen = beInt(payload, pos); pos += 4
        require(dataLen)
        val data = payload.copyOfRange(pos, pos + dataLen)
        return Picture(type, mime, description, width, height, depth, colors, data)
    }

    fun encodePicture(
        type: Int,
        mime: String,
        description: String,
        width: Int,
        height: Int,
        depth: Int,
        colors: Int,
        data: ByteArray,
    ): ByteArray {
        val out = ByteArrayOutputStream(data.size + 64)
        writeBeInt(out, type)
        val mimeBytes = mime.toByteArray(Charsets.US_ASCII)
        writeBeInt(out, mimeBytes.size); out.write(mimeBytes)
        val descBytes = description.toByteArray(Charsets.UTF_8)
        writeBeInt(out, descBytes.size); out.write(descBytes)
        writeBeInt(out, width); writeBeInt(out, height); writeBeInt(out, depth); writeBeInt(out, colors)
        writeBeInt(out, data.size); out.write(data)
        return out.toByteArray()
    }

    private fun leInt(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8) or
            ((data[offset + 2].toInt() and 0xFF) shl 16) or
            ((data[offset + 3].toInt() and 0xFF) shl 24)

    private fun beInt(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)

    private fun writeLeInt(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 24) and 0xFF)
    }

    private fun writeBeInt(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }
}

data class TagEdit(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val year: Int? = null,
    val genre: String = "",
    val composer: String = "",
    val comment: String = "",
    val lyrics: String = "",
)

object FlacTagEditor {
    private val managedKeys = setOf(
        "TITLE", "ARTIST", "ALBUM", "ALBUMARTIST", "ALBUM ARTIST",
        "TRACKNUMBER", "DISCNUMBER", "DISC NUMBER",
        "DATE", "YEAR", "GENRE", "COMPOSER", "COMMENT", "DESCRIPTION",
        "LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS", "SYNCEDLYRICS", "SYNCED LYRICS",
    )

    /**
     * Reescribe los metadatos del FLAC y conserva intacta la corriente de audio.
     * [newCoverJpeg] debe ser un JPEG ya optimizado; si es null y [removeCover] es false, la portada no cambia.
     */
    @Throws(IOException::class)
    fun save(file: File, edit: TagEdit, newCoverJpeg: ByteArray? = null, removeCover: Boolean = false) {
        if (!file.isFile) throw IOException("El archivo ya no existe")
        if (!file.canWrite()) throw IOException("El archivo es de solo lectura")
        val data = FlacFile.read(file)
        if (data.blocks.firstOrNull()?.type != FlacFile.TYPE_STREAMINFO) {
            throw IOException("El archivo FLAC no tiene un bloque STREAMINFO válido")
        }

        val existing = data.vorbis ?: FlacFile.VorbisComment("Surco 1.0", emptyList())
        val comments = existing.comments
            .filter { it.first.uppercase(Locale.ROOT) !in managedKeys }
            .toMutableList()

        fun add(key: String, value: String?) {
            val clean = value?.trim().orEmpty()
            if (clean.isNotEmpty()) comments.add(key to clean)
        }

        add("TITLE", edit.title)
        add("ARTIST", edit.artist)
        add("ALBUM", edit.album)
        add("ALBUMARTIST", edit.albumArtist)
        edit.trackNumber?.let { add("TRACKNUMBER", it.toString()) }
        edit.discNumber?.let { add("DISCNUMBER", it.toString()) }
        edit.year?.let { add("DATE", it.toString()) }
        add("GENRE", edit.genre)
        add("COMPOSER", edit.composer)
        add("COMMENT", edit.comment)
        add("LYRICS", edit.lyrics)

        val vorbisPayload = FlacFile.encodeVorbis(existing.vendor.ifBlank { "Surco 1.0" }, comments)

        val outBlocks = mutableListOf<FlacFile.Block>()
        outBlocks.add(data.blocks.first())
        outBlocks.add(FlacFile.Block(FlacFile.TYPE_VORBIS_COMMENT, vorbisPayload))

        for (block in data.blocks.drop(1)) {
            when (block.type) {
                FlacFile.TYPE_VORBIS_COMMENT, FlacFile.TYPE_PADDING -> Unit
                FlacFile.TYPE_PICTURE -> {
                    val picture = runCatching { FlacFile.parsePicture(block.payload) }.getOrNull()
                    if (picture?.isFrontCover == true) {
                        // La portada frontal se reemplaza o se elimina según la edición.
                        if (newCoverJpeg == null && !removeCover) outBlocks.add(block)
                    } else {
                        outBlocks.add(block)
                    }
                }
                else -> outBlocks.add(block)
            }
        }

        if (newCoverJpeg != null) {
            if (newCoverJpeg.isEmpty()) throw IOException("La portada está vacía")
            val (width, height) = jpegDimensions(newCoverJpeg)
            outBlocks.add(
                FlacFile.Block(
                    FlacFile.TYPE_PICTURE,
                    FlacFile.encodePicture(3, "image/jpeg", "Cover", width, height, 24, 0, newCoverJpeg),
                )
            )
        }

        writeReplacedFile(file, data.audioOffset, outBlocks)
    }

    private fun writeReplacedFile(file: File, audioOffset: Long, blocks: List<FlacFile.Block>) {
        val dir = file.parentFile ?: throw IOException("No se encontró la carpeta del archivo")
        val tmp = File(dir, ".${file.name}.surco.tmp")
        val backup = File(dir, ".${file.name}.surco.bak")
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))
                blocks.forEachIndexed { index, block ->
                    val last = if (index == blocks.lastIndex) 0x80 else 0x00
                    val len = block.payload.size
                    if (len > 0xFFFFFF) throw IOException("Bloque de metadatos demasiado grande")
                    fos.write(last or (block.type and 0x7F))
                    fos.write((len ushr 16) and 0xFF)
                    fos.write((len ushr 8) and 0xFF)
                    fos.write(len and 0xFF)
                    fos.write(block.payload)
                }
                RandomAccessFile(file, "r").use { raf ->
                    raf.seek(audioOffset)
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val read = raf.read(buffer)
                        if (read <= 0) break
                        fos.write(buffer, 0, read)
                    }
                }
                fos.flush()
                fos.fd.sync()
            }
        } catch (e: IOException) {
            tmp.delete()
            throw IOException("No se pudo escribir el archivo editado: ${e.message ?: "error de almacenamiento"}", e)
        }

        if (backup.exists()) backup.delete()
        if (!file.renameTo(backup)) {
            tmp.delete()
            throw IOException("No se pudo reemplazar el archivo original")
        }
        if (!tmp.renameTo(file)) {
            backup.renameTo(file)
            tmp.delete()
            throw IOException("No se pudo guardar el archivo editado")
        }
        backup.delete()
    }

    /** Lee ancho y alto de un JPEG sin depender de Android. */
    fun jpegDimensions(data: ByteArray): Pair<Int, Int> {
        if (data.size < 4 || (data[0].toInt() and 0xFF) != 0xFF || (data[1].toInt() and 0xFF) != 0xD8) return 0 to 0
        var i = 2
        while (i + 3 < data.size) {
            if ((data[i].toInt() and 0xFF) != 0xFF) {
                i++
                continue
            }
            var marker = data[i + 1].toInt() and 0xFF
            while (marker == 0xFF && i + 2 < data.size) {
                i++
                marker = data[i + 1].toInt() and 0xFF
            }
            if (marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7) {
                i += 2
                continue
            }
            if (marker == 0xD9 || marker == 0xDA) break
            if (i + 3 >= data.size) break
            val len = ((data[i + 2].toInt() and 0xFF) shl 8) or (data[i + 3].toInt() and 0xFF)
            if (len < 2) break
            val isSof = marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC
            if (isSof && i + 8 < data.size) {
                val height = ((data[i + 5].toInt() and 0xFF) shl 8) or (data[i + 6].toInt() and 0xFF)
                val width = ((data[i + 7].toInt() and 0xFF) shl 8) or (data[i + 8].toInt() and 0xFF)
                return width to height
            }
            i += 2 + len
        }
        return 0 to 0
    }
}
