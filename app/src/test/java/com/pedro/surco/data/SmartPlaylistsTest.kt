package com.pedro.surco.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartPlaylistsTest {

    private val t1 = Track(
        id = "t1",
        title = "Óxido",
        artist = "Marea Baja",
        album = "Óxido y Miel",
        genre = "Jazz",
        format = "FLAC",
        folderName = "Óxido y Miel",
        year = 2021,
        durationMs = 210_000L,
        bitsPerSample = 24,
        sampleRateHz = 192_000,
    )

    private val t2 = Track(
        id = "t2",
        title = "Marea baja",
        artist = "Marea Baja",
        album = "Cartografía",
        genre = "Folk",
        format = "FLAC",
        folderName = "Cartografía",
        year = 2018,
        durationMs = 240_000L,
        bitsPerSample = 16,
        sampleRateHz = 44_100,
    )

    private val t3 = Track(
        id = "t3",
        title = "Luces de neón",
        artist = "Nocturno en Cobre",
        album = "Nocturno en Cobre",
        genre = "Electrónica",
        format = "MP3",
        folderName = "Nocturno en Cobre",
        year = null,
        durationMs = 200_000L,
        bitsPerSample = 16,
        sampleRateHz = 44_100,
    )

    private val t4 = Track(
        id = "t4",
        title = "Suite breve",
        artist = "Marea Baja",
        album = "Suite breve",
        genre = null,
        format = "FLAC",
        folderName = "Suite breve",
        year = null,
        durationMs = 61_000L,
        bitsPerSample = 16,
        sampleRateHz = 44_100,
    )

    private val tracks = listOf(t1, t2, t3)

    private val context = SmartContext(
        favorites = setOf("t1"),
        ratings = mapOf("t1" to 5, "t2" to 3),
        playCounts = mapOf("t1" to 4, "t2" to 0),
        lastPlayedMs = mapOf("t1" to 1_000L),
    )

    private fun ids(
        rules: List<SmartRule>,
        matchAll: Boolean = true,
        limit: Int = 0,
        source: List<Track> = tracks,
    ): List<String> = SmartPlaylists.evaluate(
        source,
        SmartPlaylist(id = "s", name = "Prueba", matchAll = matchAll, rules = rules, limit = limit, createdAt = 0L),
        context,
    ).map { it.id }

    @Test
    fun operatorsAndDefaultsDependOnFieldKind() {
        assertEquals(listOf(SmartOp.EQUALS, SmartOp.NOT_EQUALS), SmartPlaylists.operatorsFor(SmartField.FAVORITE))
        assertEquals(listOf(SmartOp.EQUALS, SmartOp.NOT_EQUALS), SmartPlaylists.operatorsFor(SmartField.HIRES))
        assertEquals(
            listOf(SmartOp.GREATER_EQ, SmartOp.LESS_EQ, SmartOp.EQUALS, SmartOp.NOT_EQUALS),
            SmartPlaylists.operatorsFor(SmartField.YEAR),
        )
        assertEquals(SmartPlaylists.operatorsFor(SmartField.YEAR), SmartPlaylists.operatorsFor(SmartField.RATING))
        assertEquals(
            listOf(SmartOp.CONTAINS, SmartOp.NOT_CONTAINS, SmartOp.EQUALS, SmartOp.NOT_EQUALS),
            SmartPlaylists.operatorsFor(SmartField.GENRE),
        )

        assertEquals(SmartRule(SmartField.FAVORITE, SmartOp.EQUALS, "true"), SmartPlaylists.defaultRule(SmartField.FAVORITE))
        assertEquals(SmartRule(SmartField.HIRES, SmartOp.EQUALS, "true"), SmartPlaylists.defaultRule(SmartField.HIRES))
        assertEquals(SmartRule(SmartField.YEAR, SmartOp.GREATER_EQ, "2000"), SmartPlaylists.defaultRule(SmartField.YEAR))
        assertEquals(SmartRule(SmartField.RATING, SmartOp.GREATER_EQ, "1"), SmartPlaylists.defaultRule(SmartField.RATING))
        assertEquals(SmartRule(SmartField.PLAY_COUNT, SmartOp.GREATER_EQ, "1"), SmartPlaylists.defaultRule(SmartField.PLAY_COUNT))
        assertEquals(SmartRule(SmartField.DURATION_MIN, SmartOp.GREATER_EQ, "1"), SmartPlaylists.defaultRule(SmartField.DURATION_MIN))
        assertEquals(SmartRule(SmartField.GENRE, SmartOp.CONTAINS, ""), SmartPlaylists.defaultRule())
    }

    @Test
    fun textRulesIgnoreCaseAndAccents() {
        assertEquals(listOf("t1"), ids(listOf(SmartRule(SmartField.GENRE, SmartOp.CONTAINS, "jazz"))))
        assertEquals(listOf("t3"), ids(listOf(SmartRule(SmartField.GENRE, SmartOp.CONTAINS, "electronica"))))
        assertEquals(listOf("t2"), ids(listOf(SmartRule(SmartField.GENRE, SmartOp.CONTAINS, "folk"))))
        assertEquals(listOf("t1", "t3"), ids(listOf(SmartRule(SmartField.GENRE, SmartOp.NOT_CONTAINS, "folk"))))
        assertEquals(listOf("t1", "t2"), ids(listOf(SmartRule(SmartField.ARTIST, SmartOp.EQUALS, "marea baja"))))
        assertEquals(listOf("t3"), ids(listOf(SmartRule(SmartField.ARTIST, SmartOp.NOT_EQUALS, "Marea Baja"))))
        assertEquals(listOf("t1"), ids(listOf(SmartRule(SmartField.ALBUM, SmartOp.EQUALS, "óxido y miel"))))
        assertEquals(listOf("t3"), ids(listOf(SmartRule(SmartField.TITLE, SmartOp.CONTAINS, "LUCES"))))
        assertEquals(listOf("t3"), ids(listOf(SmartRule(SmartField.FOLDER, SmartOp.CONTAINS, "nocturno"))))
        assertEquals(listOf("t1", "t2"), ids(listOf(SmartRule(SmartField.FORMAT, SmartOp.EQUALS, "flac"))))
        // Un valor vacío en «contiene» deja pasar cualquier texto.
        assertEquals(listOf("t1", "t2", "t3"), ids(listOf(SmartRule(SmartField.TITLE, SmartOp.CONTAINS, ""))))
    }

    @Test
    fun booleanRulesReadFavoriteHiResAndNeverPlayed() {
        assertEquals(listOf("t1"), ids(listOf(SmartRule(SmartField.FAVORITE, SmartOp.EQUALS, "true"))))
        assertEquals(listOf("t1"), ids(listOf(SmartRule(SmartField.FAVORITE, SmartOp.EQUALS, "sí"))))
        assertEquals(listOf("t2", "t3"), ids(listOf(SmartRule(SmartField.FAVORITE, SmartOp.NOT_EQUALS, "true"))))
        assertEquals(listOf("t2", "t3"), ids(listOf(SmartRule(SmartField.FAVORITE, SmartOp.EQUALS, "false"))))
        assertEquals(listOf("t1"), ids(listOf(SmartRule(SmartField.HIRES, SmartOp.EQUALS, "1"))))

        assertEquals(listOf("t2", "t3"), ids(listOf(SmartRule(SmartField.NEVER_PLAYED, SmartOp.EQUALS, "true"))))
        assertEquals(listOf("t1"), ids(listOf(SmartRule(SmartField.NEVER_PLAYED, SmartOp.EQUALS, "no"))))
        assertEquals(listOf("t1"), ids(listOf(SmartRule(SmartField.NEVER_PLAYED, SmartOp.NOT_EQUALS, "true"))))
    }

    @Test
    fun numericRulesCompareYearsRatingsPlaysAndDuration() {
        assertEquals(listOf("t1"), ids(listOf(SmartRule(SmartField.YEAR, SmartOp.GREATER_EQ, "2020"))))
        assertEquals(listOf("t2"), ids(listOf(SmartRule(SmartField.YEAR, SmartOp.LESS_EQ, "2018"))))
        assertEquals(listOf("t1"), ids(listOf(SmartRule(SmartField.YEAR, SmartOp.EQUALS, "2021"))))
        // t3 no tiene año: nunca entra en una comparación numérica.
        assertEquals(listOf("t2"), ids(listOf(SmartRule(SmartField.YEAR, SmartOp.NOT_EQUALS, "2021"))))

        assertEquals(listOf("t1"), ids(listOf(SmartRule(SmartField.RATING, SmartOp.GREATER_EQ, "4"))))
        assertEquals(listOf("t2"), ids(listOf(SmartRule(SmartField.RATING, SmartOp.EQUALS, "3"))))
        assertEquals(listOf("t1"), ids(listOf(SmartRule(SmartField.PLAY_COUNT, SmartOp.GREATER_EQ, "1"))))
        assertEquals(listOf("t2", "t3"), ids(listOf(SmartRule(SmartField.PLAY_COUNT, SmartOp.LESS_EQ, "0"))))

        // 3,5 min = 3 min 30 s (t1); 4,0 min (t2); 3,333 min (t3).
        assertEquals(listOf("t1", "t2"), ids(listOf(SmartRule(SmartField.DURATION_MIN, SmartOp.GREATER_EQ, "3.5"))))
        assertEquals(listOf("t3"), ids(listOf(SmartRule(SmartField.DURATION_MIN, SmartOp.LESS_EQ, "3,4"))))

        assertTrue(ids(listOf(SmartRule(SmartField.YEAR, SmartOp.GREATER_EQ, "mil"))).isEmpty())
        assertTrue(ids(listOf(SmartRule(SmartField.RATING, SmartOp.EQUALS, ""))).isEmpty())
    }

    @Test
    fun combinatorsLimitAndEmptyRules() {
        val strict = listOf(
            SmartRule(SmartField.GENRE, SmartOp.CONTAINS, "jazz"),
            SmartRule(SmartField.RATING, SmartOp.GREATER_EQ, "5"),
            SmartRule(SmartField.PLAY_COUNT, SmartOp.GREATER_EQ, "2"),
            SmartRule(SmartField.FAVORITE, SmartOp.EQUALS, "true"),
            SmartRule(SmartField.HIRES, SmartOp.EQUALS, "true"),
        )
        assertEquals(listOf("t1"), ids(strict, matchAll = true))
        assertEquals(emptyList<String>(), ids(strict + SmartRule(SmartField.YEAR, SmartOp.GREATER_EQ, "2022"), matchAll = true))

        val any = listOf(
            SmartRule(SmartField.GENRE, SmartOp.CONTAINS, "folk"),
            SmartRule(SmartField.HIRES, SmartOp.EQUALS, "true"),
        )
        assertEquals(listOf("t1", "t2"), ids(any, matchAll = false))

        val flac = listOf(SmartRule(SmartField.FORMAT, SmartOp.EQUALS, "flac"))
        assertEquals(listOf("t1"), ids(flac, limit = 1))
        assertEquals(listOf("t1", "t2"), ids(flac, limit = 0))
        assertEquals(listOf("t1", "t2"), ids(flac, limit = 10))

        assertTrue(ids(emptyList(), matchAll = true).isEmpty())
        assertTrue(ids(emptyList(), matchAll = false).isEmpty())
    }

    @Test
    fun descriptionsReadLikeSpanishSentences() {
        assertEquals("Género contiene jazz", SmartPlaylists.describe(SmartRule(SmartField.GENRE, SmartOp.CONTAINS, "jazz")))
        assertEquals("Año es al menos 2020", SmartPlaylists.describe(SmartRule(SmartField.YEAR, SmartOp.GREATER_EQ, "2020")))
        assertEquals("Duración (min) es como mucho 5", SmartPlaylists.describe(SmartRule(SmartField.DURATION_MIN, SmartOp.LESS_EQ, "5")))
        assertEquals("Favorito es sí", SmartPlaylists.describe(SmartRule(SmartField.FAVORITE, SmartOp.EQUALS, "true")))
        assertEquals("Favorito es no", SmartPlaylists.describe(SmartRule(SmartField.FAVORITE, SmartOp.EQUALS, "0")))
        assertEquals("Alta resolución es sí", SmartPlaylists.describe(SmartRule(SmartField.HIRES, SmartOp.EQUALS, "1")))
        assertEquals("Sin reproducir es no", SmartPlaylists.describe(SmartRule(SmartField.NEVER_PLAYED, SmartOp.EQUALS, "false")))

        val all = SmartPlaylist(
            id = "s",
            name = "Noche",
            matchAll = true,
            rules = listOf(
                SmartRule(SmartField.GENRE, SmartOp.CONTAINS, "jazz"),
                SmartRule(SmartField.YEAR, SmartOp.GREATER_EQ, "2020"),
            ),
        )
        assertEquals("Género contiene jazz · Año es al menos 2020", SmartPlaylists.describe(all))
        assertEquals(
            "Género contiene jazz o Formato es FLAC",
            SmartPlaylists.describe(all.copy(matchAll = false, rules = listOf(all.rules[0], SmartRule(SmartField.FORMAT, SmartOp.EQUALS, "FLAC")))),
        )
        assertEquals("Sin reglas", SmartPlaylists.describe(all.copy(rules = emptyList())))
    }

    @Test
    fun mixBuilderOrdersFavoritesTopRecentAndDiscover() {
        val now = 100L * 24 * 60 * 60 * 1000
        val day = 24L * 60 * 60 * 1000
        val all = tracks + t4
        val mixes = MixBuilder.build(
            tracks = all,
            favorites = listOf("t2", "t1", "fantasma"),
            playCounts = mapOf("t1" to 5, "t2" to 5, "t3" to 1),
            lastPlayedMs = mapOf("t1" to now - 10 * day, "t2" to now - 40 * day, "t3" to now - 5 * day),
            dateAddedMs = mapOf("t1" to 100L, "t2" to 300L, "t3" to 200L, "t4" to 40L),
            nowMs = now,
        )
        assertEquals(listOf("favorites", "top", "recent", "discover"), mixes.map { it.id })
        val byId = mixes.associateBy { it.id }
        // Favoritos conserva el orden y descarta IDs que ya no existen.
        assertEquals(listOf("t2", "t1"), byId.getValue("favorites").trackIds)
        // Más escuchadas: empate a 5 resuelto por título; t4 nunca sonó y queda fuera.
        assertEquals(listOf("t2", "t1", "t3"), byId.getValue("top").trackIds)
        // Recién añadidas: por fecha de alta descendente.
        assertEquals(listOf("t2", "t3", "t1", "t4"), byId.getValue("recent").trackIds)
        // Para redescubrir: t2 lleva más de un mes parada y t4 nunca se ha reproducido.
        assertEquals(listOf("t2", "t4"), byId.getValue("discover").trackIds)
        assertEquals("Favoritas", byId.getValue("favorites").title)
        assertEquals("Más escuchadas", byId.getValue("top").title)
        assertEquals("Recién añadidas", byId.getValue("recent").title)
        assertEquals("Para redescubrir", byId.getValue("discover").title)
    }

    @Test
    fun mixBuilderDropsEmptyMixesAndCapsAtThirty() {
        val empty = MixBuilder.build(emptyList(), listOf("t1"), mapOf("t1" to 3), emptyMap(), emptyMap(), 0L)
        assertTrue(empty.isEmpty())

        val all = tracks + t4
        val withoutFavorites = MixBuilder.build(all, emptyList(), mapOf("t3" to 2), emptyMap(), emptyMap(), 0L)
        assertEquals(listOf("top", "recent", "discover"), withoutFavorites.map { it.id })
        val byId = withoutFavorites.associateBy { it.id }
        assertEquals(listOf("t3"), byId.getValue("top").trackIds)
        // Sin fecha de alta ni reproducciones, el desempate es alfabético
        // («luces…», «marea…», «suite…» y «óxido», que va después de la ese).
        assertEquals(listOf("t3", "t2", "t4", "t1"), byId.getValue("recent").trackIds)
        assertEquals(listOf("t2", "t4", "t1"), byId.getValue("discover").trackIds)

        val many = List(35) { i ->
            Track(id = "x$i", title = "Pista $i", artist = "Artista", folderName = "Álbum", fileName = "x$i.flac")
        }
        val dateAdded = many.associate { it.id to it.id.removePrefix("x").toLong() }
        val capped = MixBuilder.build(many, emptyList(), emptyMap(), emptyMap(), dateAdded, 1_000L)
        assertEquals(listOf("recent", "discover"), capped.map { it.id })
        val recent = capped.first { it.id == "recent" }.trackIds
        assertEquals(30, recent.size)
        assertEquals("x34", recent.first())
        assertEquals("x5", recent.last())
    }
}
