package com.pedro.surco.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.IOException

class FlacFileTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun buildStreamInfoPayload(
        sampleRate: Int = 96000,
        channels: Int = 2,
        bitsPerSample: Int = 24,
        totalSamples: Long = 960000L,
    ): ByteArray {
        val p = ByteArray(34)
        p[0] = 0x10; p[1] = 0x00 // minBlock = 4096
        p[2] = 0x10; p[3] = 0x00 // maxBlock = 4096
        val chMinus1 = channels - 1
        val bpsMinus1 = bitsPerSample - 1
        p[10] = ((sampleRate ushr 12) and 0xFF).toByte()
        p[11] = ((sampleRate ushr 4) and 0xFF).toByte()
        p[12] = (((sampleRate and 0x0F) shl 4) or ((chMinus1 and 0x07) shl 1) or ((bpsMinus1 ushr 4) and 0x01)).toByte()
        p[13] = (((bpsMinus1 and 0x0F) shl 4) or ((totalSamples ushr 32) and 0x0F).toInt()).toByte()
        p[14] = ((totalSamples ushr 24) and 0xFF).toByte()
        p[15] = ((totalSamples ushr 16) and 0xFF).toByte()
        p[16] = ((totalSamples ushr 8) and 0xFF).toByte()
        p[17] = (totalSamples and 0xFF).toByte()
        return p
    }

    private fun writeFlacFile(
        name: String,
        blocks: List<FlacFile.Block>,
        audioBytes: ByteArray = byteArrayOf(0xFF.toByte(), 0xF8.toByte(), 0x01, 0x02, 0x03, 0x04),
    ): java.io.File {
        val f = tempFolder.newFile(name)
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))
        blocks.forEachIndexed { idx, block ->
            val last = if (idx == blocks.lastIndex) 0x80 else 0x00
            val len = block.payload.size
            out.write(last or (block.type and 0x7F))
            out.write((len ushr 16) and 0xFF)
            out.write((len ushr 8) and 0xFF)
            out.write(len and 0xFF)
            out.write(block.payload)
        }
        out.write(audioBytes)
        f.writeBytes(out.toByteArray())
        return f
    }

    @Test
    fun parseStreamInfoAndDuration() {
        val payload = buildStreamInfoPayload(sampleRate = 96000, channels = 2, bitsPerSample = 24, totalSamples = 960000L)
        val info = FlacFile.parseStreamInfo(payload)
        assertNotNull(info)
        assertEquals(96000, info!!.sampleRate)
        assertEquals(2, info.channels)
        assertEquals(24, info.bitsPerSample)
        assertEquals(960000L, info.totalSamples)
        assertEquals(10_000L, info.durationMs)
    }

    @Test
    fun vorbisCommentRoundTripUtf8() {
        val comments = listOf(
            "TITLE" to "Óxido y miel",
            "ARTIST" to "Lucía Valdés",
            "REPLAYGAIN_TRACK_GAIN" to "-6.25 dB",
        )
        val encoded = FlacFile.encodeVorbis("Surco Test", comments)
        val decoded = FlacFile.parseVorbis(encoded)
        assertEquals("Surco Test", decoded.vendor)
        assertEquals("Óxido y miel", decoded.first("title"))
        assertEquals("Lucía Valdés", decoded.first("ARTIST"))
        assertEquals("-6.25 dB", decoded.first("REPLAYGAIN_TRACK_GAIN"))
    }

    @Test
    fun tagEditorPreservesAudioFramesAndUnmanagedComments() {
        val audio = ByteArray(1024) { (it * 31).toByte() }
        val streamInfo = FlacFile.Block(FlacFile.TYPE_STREAMINFO, buildStreamInfoPayload())
        val vorbis = FlacFile.Block(
            FlacFile.TYPE_VORBIS_COMMENT,
            FlacFile.encodeVorbis(
                "vendor",
                listOf(
                    "TITLE" to "Original",
                    "ARTIST" to "Artista",
                    "REPLAYGAIN_TRACK_GAIN" to "-4.50 dB",
                    "ENCODER" to "libFLAC 1.4.3",
                ),
            ),
        )
        val fakeCover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)
        val picture = FlacFile.Block(
            FlacFile.TYPE_PICTURE,
            FlacFile.encodePicture(3, "image/jpeg", "Front", 500, 500, 24, 0, fakeCover),
        )
        val file = writeFlacFile("sample.flac", listOf(streamInfo, vorbis, picture), audio)

        FlacTagEditor.save(
            file = file,
            edit = TagEdit(
                title = "Editado",
                artist = "Nuevo Artista",
                album = "Álbum Ñandú",
                trackNumber = 2,
                discNumber = 1,
                year = 2026,
                genre = "Jazz",
                comment = "Prueba",
                lyrics = "[00:01.00] Hola",
            ),
            newCoverJpeg = null,
            removeCover = false,
        )

        val reread = FlacFile.read(file)
        assertEquals("Editado", reread.vorbis?.first("TITLE"))
        assertEquals("Nuevo Artista", reread.vorbis?.first("ARTIST"))
        assertEquals("Álbum Ñandú", reread.vorbis?.first("ALBUM"))
        assertEquals("2026", reread.vorbis?.first("DATE"))
        assertEquals("-4.50 dB", reread.vorbis?.first("REPLAYGAIN_TRACK_GAIN"))
        assertEquals("libFLAC 1.4.3", reread.vorbis?.first("ENCODER"))
        assertEquals(1, reread.pictures.size)
        assertArrayEquals(fakeCover, reread.pictures.first().data)

        val allBytes = file.readBytes()
        val actualAudio = allBytes.copyOfRange(reread.audioOffset.toInt(), allBytes.size)
        assertArrayEquals(audio, actualAudio)
    }

    @Test
    fun tagEditorRemovesFrontCover() {
        val streamInfo = FlacFile.Block(FlacFile.TYPE_STREAMINFO, buildStreamInfoPayload())
        val front = FlacFile.Block(
            FlacFile.TYPE_PICTURE,
            FlacFile.encodePicture(3, "image/jpeg", "Front", 10, 10, 24, 0, byteArrayOf(1, 2, 3)),
        )
        val back = FlacFile.Block(
            FlacFile.TYPE_PICTURE,
            FlacFile.encodePicture(4, "image/jpeg", "Back", 10, 10, 24, 0, byteArrayOf(4, 5, 6)),
        )
        val file = writeFlacFile("covers.flac", listOf(streamInfo, front, back))

        FlacTagEditor.save(file, TagEdit(title = "Sin portada"), newCoverJpeg = null, removeCover = true)
        val reread = FlacFile.read(file)
        assertEquals(1, reread.pictures.size)
        assertEquals(4, reread.pictures.first().type)
    }

    @Test
    fun jpegDimensionsParsesSof0() {
        // Minimal JPEG with SOI + SOF0 (640x480) + EOI
        val jpeg = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(),
            0xFF.toByte(), 0xC0.toByte(), 0x00, 0x11, 0x08,
            0x01, 0xE0.toByte(), // height = 480
            0x02, 0x80.toByte(), // width = 640
            0x03, 0x01, 0x11, 0x00, 0x02, 0x11, 0x00, 0x03, 0x11, 0x00,
            0xFF.toByte(), 0xD9.toByte(),
        )
        assertEquals(640 to 480, FlacTagEditor.jpegDimensions(jpeg))
    }

    @Test(expected = IOException::class)
    fun readRejectsTruncatedLengthHeader() {
        val f = tempFolder.newFile("truncated.flac")
        f.writeBytes(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte(), 0x80.toByte(), 0x00))
        FlacFile.read(f)
    }

    @Test(expected = IOException::class)
    fun readRejectsNonFlacFile() {
        val f = tempFolder.newFile("notflac.flac")
        f.writeBytes("ID3\u0003\u0000".toByteArray())
        FlacFile.read(f)
    }

    @Test
    fun streamInfoRejectsShortPayload() {
        assertNull(FlacFile.parseStreamInfo(ByteArray(10)))
    }
}
