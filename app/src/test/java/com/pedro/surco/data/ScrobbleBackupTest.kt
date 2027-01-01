package com.pedro.surco.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrobbleBackupTest {

    private val current = ScrobbleSettings(
        service = ScrobbleService.LASTFM,
        lastFmUsername = "alice",
        lastFmApiKey = "LOCAL-KEY",
        lastFmApiSecret = "LOCAL-SECRET",
        lastFmSessionKey = "LOCAL-SESSION",
        listenBrainzToken = "LOCAL-TOKEN",
    )

    private val fullSettings = current.copy(
        lastFmPassword = "SECRET-PASSWORD",
        lastFmApiKey = "SECRET-API-KEY",
        lastFmApiSecret = "SECRET-API-SECRET",
        lastFmSessionKey = "SECRET-SESSION",
        listenBrainzToken = "SECRET-TOKEN",
    )

    private val pending = listOf(
        ScrobbleEntry(artist = "Oxido", track = "Luces", album = "Nocturno", durationSec = 215, timestampSec = 1_700_000_000L),
    )

    private val oldBackup = """
        {
          "settings": {
            "service": "LASTFM",
            "lastFmUsername": "alice",
            "lastFmPassword": "OLD-PASSWORD",
            "lastFmApiKey": "OLD-KEY",
            "lastFmApiSecret": "OLD-SECRET",
            "lastFmSessionKey": "OLD-SESSION",
            "listenBrainzToken": "OLD-TOKEN"
          },
          "pending": [
            {"artist": "Marea", "track": "Baja", "album": "", "durationSec": 180, "timestampSec": 1700000300}
          ]
        }
    """.trimIndent()

    @Test
    fun exportNeverWritesCredentials() {
        val json = ScrobbleBackupCodec.encode(fullSettings, pending)

        assertFalse(json.contains("SECRET-PASSWORD"))
        assertFalse(json.contains("SECRET-API-KEY"))
        assertFalse(json.contains("SECRET-API-SECRET"))
        assertFalse(json.contains("SECRET-SESSION"))
        assertFalse(json.contains("SECRET-TOKEN"))
        assertFalse(ScrobbleBackupCodec.containsCredentials(json))
        assertFalse(BackupManager.containsScrobbleCredentials(BackupPayload(scrobbleJson = json)))

        val decoded = ScrobbleBackupCodec.decode(json, includeCredentials = true, current = ScrobbleSettings())!!
        assertEquals(ScrobbleService.LASTFM, decoded.settings.service)
        assertEquals("alice", decoded.settings.lastFmUsername)
        assertEquals("", decoded.settings.lastFmPassword)
        assertEquals("", decoded.settings.lastFmApiKey)
        assertEquals("", decoded.settings.lastFmApiSecret)
        assertEquals("", decoded.settings.lastFmSessionKey)
        assertEquals("", decoded.settings.listenBrainzToken)
        assertEquals(pending, decoded.pending)
    }

    @Test
    fun oldBackupDetectedAndCredentialsOnlyImportedWhenConfirmed() {
        assertTrue(ScrobbleBackupCodec.containsCredentials(oldBackup))
        assertTrue(BackupManager.containsScrobbleCredentials(BackupPayload(scrobbleJson = oldBackup)))

        val rejected = ScrobbleBackupCodec.decode(oldBackup, includeCredentials = false, current = current)!!
        assertEquals(ScrobbleService.LASTFM, rejected.settings.service)
        assertEquals("alice", rejected.settings.lastFmUsername)
        assertEquals("", rejected.settings.lastFmPassword)
        // Mismo usuario: se conservan las credenciales locales y no se aplican las de la copia.
        assertEquals("LOCAL-KEY", rejected.settings.lastFmApiKey)
        assertEquals("LOCAL-SECRET", rejected.settings.lastFmApiSecret)
        assertEquals("LOCAL-SESSION", rejected.settings.lastFmSessionKey)
        assertEquals("LOCAL-TOKEN", rejected.settings.listenBrainzToken)
        assertEquals("Marea", rejected.pending.single().artist)
        assertEquals("Baja", rejected.pending.single().track)

        val imported = ScrobbleBackupCodec.decode(oldBackup, includeCredentials = true, current = current)!!
        assertEquals("OLD-KEY", imported.settings.lastFmApiKey)
        assertEquals("OLD-SECRET", imported.settings.lastFmApiSecret)
        assertEquals("OLD-SESSION", imported.settings.lastFmSessionKey)
        assertEquals("OLD-TOKEN", imported.settings.listenBrainzToken)
        // La contraseña de Last.fm no se restaura ni se guarda.
        assertEquals("", imported.settings.lastFmPassword)
    }

    @Test
    fun rejectedOldBackupDoesNotMixCredentialsFromAnotherUser() {
        val otherUser = oldBackup.replace("\"alice\"", "\"bob\"")
        val decoded = ScrobbleBackupCodec.decode(otherUser, includeCredentials = false, current = current)!!

        assertEquals("bob", decoded.settings.lastFmUsername)
        assertEquals("", decoded.settings.lastFmPassword)
        assertEquals("", decoded.settings.lastFmApiKey)
        assertEquals("", decoded.settings.lastFmApiSecret)
        assertEquals("", decoded.settings.lastFmSessionKey)
        assertEquals("LOCAL-TOKEN", decoded.settings.listenBrainzToken)
    }

    @Test
    fun invalidOrBlankBackupIsRejected() {
        assertFalse(ScrobbleBackupCodec.containsCredentials("no es json"))
        assertNull(ScrobbleBackupCodec.decode("no es json", includeCredentials = true, current = current))
        assertNull(ScrobbleBackupCodec.decode("{}", includeCredentials = true, current = current))
        assertFalse(BackupManager.containsScrobbleCredentials(BackupPayload(scrobbleJson = null)))
    }
}
