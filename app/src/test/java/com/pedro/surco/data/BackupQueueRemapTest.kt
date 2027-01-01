package com.pedro.surco.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupQueueRemapTest {

    private val remap = mapOf("a" to "n1", "b" to "n2", "d" to "n4")

    @Test
    fun savedQueueRemapsIdsAndKeepsCurrentTrack() {
        // «c» no tiene equivalente en el otro dispositivo: desaparece de la cola.
        val queue = SavedQueue(
            id = "q1",
            name = "Cola",
            trackIds = listOf("a", "b", "c", "d"),
            index = 3,
            positionMs = 12_000L,
        )
        val restored = BackupManager.remapSavedQueue(queue, remap)
        assertEquals(listOf("n1", "n2", "n4"), restored.trackIds)
        // La pista actual era «d», ahora en la posición 2.
        assertEquals(2, restored.index)
        assertEquals(12_000L, restored.positionMs)
    }

    @Test
    fun savedQueueIndexFallsBackWhenCurrentTrackWasLost() {
        val queue = SavedQueue(
            id = "q2",
            name = "Cola",
            trackIds = listOf("a", "c", "d"),
            index = 1,
            positionMs = -5L,
        )
        val restored = BackupManager.remapSavedQueue(queue, remap)
        assertEquals(listOf("n1", "n4"), restored.trackIds)
        assertEquals(0, restored.index)
        assertEquals(0L, restored.positionMs)
    }

    @Test
    fun savedPlaybackRemapsPendingQueueAndInvalidIndex() {
        val saved = SavedPlayback(
            queueIds = listOf("b", "c", "a"),
            index = 99,
            positionMs = 3_000L,
            shuffle = true,
            repeatMode = 2,
        )
        val restored = BackupManager.remapSavedPlayback(saved, remap)
        assertEquals(listOf("n2", "n1"), restored.queueIds)
        assertEquals(0, restored.index)
        assertEquals(3_000L, restored.positionMs)
        assertEquals(true, restored.shuffle)
        assertEquals(2, restored.repeatMode)

        // Sin remapeo (copia del mismo dispositivo) la cola queda tal cual.
        val same = BackupManager.remapSavedPlayback(saved, null)
        assertEquals(listOf("b", "c", "a"), same.queueIds)
    }

    @Test
    fun payloadRoundTripsPlaybackQueue() {
        val payload = BackupManager.buildPayload(
            appVersion = "1.2.1",
            tracks = emptyList(),
            collectionsJson = "{}",
            equalizerJson = null,
            audioFxJson = null,
            settingsJson = null,
            scrobbleJson = null,
            playbackQueue = SavedPlayback(queueIds = listOf("a", "b"), index = 1, positionMs = 500L),
        )
        val out = ByteArrayOutputStream()
        BackupManager.writeZip(payload, out)
        val parsed = BackupManager.readZip(ByteArrayInputStream(out.toByteArray()))
        assertEquals(listOf("a", "b"), parsed?.playbackQueue?.queueIds)
        assertEquals(1, parsed?.playbackQueue?.index)
        // Las copias antiguas no traen el campo: queda null y la app conserva su cola local.
        val old = BackupManager.buildPayload("1.2.0", emptyList(), "{}", null, null, null, null)
        assertNull(old.playbackQueue)
    }

    @Test
    fun readZipRejectsTooManyTrackRefs() {
        val refs = (1..(BackupManager.MAX_TRACK_REFS + 1)).joinToString(",") { "{}" }
        val json = """{"version":1,"tracks":[$refs],"collectionsJson":"{}"}"""
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BackupManager.ENTRY_NAME))
            zip.write(json.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        assertNull(BackupManager.readZip(ByteArrayInputStream(out.toByteArray())))
    }
}
