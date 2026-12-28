package com.pedro.surco.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrobbleSignTest {

    @Test
    fun signFollowsLastFmRuleAndIgnoresFormatAndCallback() {
        val params = linkedMapOf(
            "method" to "auth.getMobileSession",
            "username" to "u",
            "password" to "p",
            "api_key" to "k",
        )
        val expected = "565ccacc6848e070cfab016185e1a82d"
        assertEquals(expected, LastFm.sign(params, "secreto"))

        // El orden de inserción no altera la firma.
        val reversed = linkedMapOf(
            "api_key" to "k",
            "password" to "p",
            "username" to "u",
            "method" to "auth.getMobileSession",
        )
        assertEquals(expected, LastFm.sign(reversed, "secreto"))

        // format y callback quedan fuera de la firma.
        assertEquals(expected, LastFm.sign(params + mapOf("format" to "json", "callback" to "cb"), "secreto"))

        // Un secreto distinto cambia la firma.
        assertTrue(LastFm.sign(params, "otro") != expected)
    }

    @Test
    fun authParamsSignsBeforeAddingFormat() {
        val params = LastFm.authParams(username = "u", password = "p", apiKey = "k", secret = "secreto")
        assertEquals("auth.getMobileSession", params["method"])
        assertEquals("u", params["username"])
        assertEquals("p", params["password"])
        assertEquals("k", params["api_key"])
        assertEquals("json", params["format"])
        assertEquals("565ccacc6848e070cfab016185e1a82d", params["api_sig"])
    }

    @Test
    fun scrobbleParamsSignsMultiEntryBatch() {
        val entries = listOf(
            ScrobbleEntry(artist = "Oxido", track = "Luces", album = "Nocturno", durationSec = 215, timestampSec = 1_700_000_000L),
            ScrobbleEntry(artist = "Marea", track = "Baja", album = "", durationSec = 0, timestampSec = 1_700_000_300L),
        )
        val params = LastFm.scrobbleParams(entries, sessionKey = "sess", apiKey = "k", secret = "sec")
        assertEquals("track.scrobble", params["method"])
        assertEquals("k", params["api_key"])
        assertEquals("sess", params["sk"])
        assertEquals("json", params["format"])
        assertEquals("7f71e5684a96bbe9ad51cf023339a22f", params["api_sig"])

        assertEquals("Oxido", params["artist[0]"])
        assertEquals("Luces", params["track[0]"])
        assertEquals("Nocturno", params["album[0]"])
        assertEquals("215", params["duration[0]"])
        assertEquals("1700000000", params["timestamp[0]"])
        assertEquals("Marea", params["artist[1]"])
        assertEquals("Baja", params["track[1]"])
        assertEquals("1700000300", params["timestamp[1]"])
        // Álbum vacío y duración cero no se envían.
        assertFalse(params.containsKey("album[1]"))
        assertFalse(params.containsKey("duration[1]"))
    }

    @Test
    fun settingsReadyDependsOnChosenService() {
        assertFalse(ScrobbleSettings().ready)
        assertFalse(
            ScrobbleSettings(
                service = ScrobbleService.NONE,
                lastFmUsername = "u",
                lastFmPassword = "p",
                lastFmApiKey = "k",
                lastFmApiSecret = "s",
                lastFmSessionKey = "sess",
                listenBrainzToken = "tok",
            ).ready
        )

        val lastFm = ScrobbleSettings(
            service = ScrobbleService.LASTFM,
            lastFmSessionKey = "sess",
            lastFmApiKey = "k",
            lastFmApiSecret = "s",
        )
        assertTrue(lastFm.ready)
        assertFalse(lastFm.copy(lastFmSessionKey = "").ready)
        assertFalse(lastFm.copy(lastFmApiKey = " ").ready)
        assertFalse(lastFm.copy(lastFmApiSecret = "").ready)

        val listenBrainz = ScrobbleSettings(service = ScrobbleService.LISTENBRAINZ, listenBrainzToken = "tok")
        assertTrue(listenBrainz.ready)
        assertFalse(listenBrainz.copy(listenBrainzToken = "   ").ready)
        assertFalse(listenBrainz.copy(listenBrainzToken = "").ready)
    }
}
