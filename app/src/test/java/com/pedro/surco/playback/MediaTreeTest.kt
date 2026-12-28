package com.pedro.surco.playback

import com.pedro.surco.data.Album
import com.pedro.surco.data.Artist
import com.pedro.surco.data.LibraryUiState
import com.pedro.surco.data.Mix
import com.pedro.surco.data.Playlist
import com.pedro.surco.data.SmartField
import com.pedro.surco.data.SmartOp
import com.pedro.surco.data.SmartPlaylist
import com.pedro.surco.data.SmartRule
import com.pedro.surco.data.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaTreeTest {

    private val t1 = Track(
        id = "t1",
        title = "Óxido",
        artist = "Marea Baja",
        album = "Óxido y Miel",
        albumArtist = "Marea Baja",
        folderName = "Óxido y Miel",
        folderPath = "/music/Óxido y Miel",
        fileName = "Óxido.flac",
        genre = "Jazz",
        year = 2021,
        durationMs = 240_000L,
        bitsPerSample = 24,
        sampleRateHz = 192_000,
    )

    private val t2 = Track(
        id = "t2",
        title = "Marea baja",
        artist = "Marea Baja",
        album = "Cartografía",
        albumArtist = "Marea Baja",
        folderName = "Cartografía",
        folderPath = "/music/Cartografía",
        fileName = "Marea baja.flac",
        genre = "Folk",
        year = 2018,
        durationMs = 215_000L,
        bitsPerSample = 16,
        sampleRateHz = 44_100,
    )

    private val t3 = Track(
        id = "t3",
        title = "Luces de neón",
        artist = "Nocturno en Cobre",
        album = "Nocturno en Cobre",
        albumArtist = "Nocturno en Cobre",
        folderName = "Nocturno en Cobre",
        folderPath = "/music/Nocturno en Cobre",
        fileName = "Luces de neón.flac",
        genre = "Electrónica",
        durationMs = 200_000L,
        bitsPerSample = 16,
        sampleRateHz = 44_100,
    )

    private val albums = listOf(
        Album("Óxido y Miel|Marea Baja", "Óxido y Miel", "Marea Baja", "Marea Baja", 2021, null, listOf(t1)),
        Album("Cartografía|Marea Baja", "Cartografía", "Marea Baja", "Marea Baja", 2018, null, listOf(t2)),
        Album("Nocturno en Cobre|Nocturno en Cobre", "Nocturno en Cobre", "Nocturno en Cobre", "Nocturno en Cobre", null, null, listOf(t3)),
    )

    private val state = LibraryUiState(
        tracks = listOf(t1, t2, t3),
        albums = albums,
        artists = listOf(
            Artist("Marea Baja", listOf(t1, t2), albums.take(2), null),
            Artist("Nocturno en Cobre", listOf(t3), listOf(albums[2]), null),
        ),
        playlists = listOf(Playlist("p1", "Favoritas de la ruta", listOf("t3", "t1", "borrado"), 0L)),
        favorites = listOf("t1"),
        ratings = mapOf("t1" to 5),
        playCounts = mapOf("t2" to 3),
        lastPlayedMs = mapOf("t2" to 5_000L),
        smartPlaylists = listOf(
            SmartPlaylist(
                id = "s1",
                name = "Jazz en alta resolución",
                matchAll = true,
                rules = listOf(
                    SmartRule(SmartField.GENRE, SmartOp.CONTAINS, "jazz"),
                    SmartRule(SmartField.HIRES, SmartOp.EQUALS, "true"),
                ),
                createdAt = 1L,
            )
        ),
        mixes = listOf(Mix("top", "Más escuchadas", "Lo que más suena en Surco", listOf("t2", "t3", "borrado"))),
    )

    @Test
    fun rootItemAndSectionsCarryCounts() {
        val root = MediaTree.rootItem()
        assertEquals(MediaTree.ROOT_ID, root.id)
        assertEquals("Surco", root.title)
        assertEquals("Tu música local", root.subtitle)
        assertTrue(root.browsable)
        assertEquals(FolderKind.ROOT, root.folder)

        val sections = MediaTree.children(MediaTree.ROOT_ID, state)
        assertEquals(
            listOf(
                MediaTree.SONGS_ID,
                MediaTree.ALBUMS_ID,
                MediaTree.ARTISTS_ID,
                MediaTree.PLAYLISTS_ID,
                MediaTree.MIXES_ID,
                MediaTree.FAVORITES_ID,
            ),
            sections.map { it.id },
        )
        assertEquals(
            listOf("Canciones", "Álbumes", "Artistas", "Listas", "Mezclas", "Favoritos"),
            sections.map { it.title },
        )
        assertEquals(
            listOf("3 pistas", "3 álbumes", "2 artistas", "2 listas", "Automáticas", "1 pistas"),
            sections.map { it.subtitle },
        )
        assertTrue(sections.all { it.browsable })
        assertEquals(
            listOf(
                FolderKind.SONGS,
                FolderKind.ALBUMS,
                FolderKind.ARTISTS,
                FolderKind.PLAYLISTS,
                FolderKind.MIXES,
                FolderKind.FAVORITES,
            ),
            sections.map { it.folder },
        )
    }

    @Test
    fun songsAndFavoritesReturnPlayableItems() {
        val songs = MediaTree.children(MediaTree.SONGS_ID, state)
        assertEquals(listOf("t1", "t2", "t3"), songs.map { it.id })
        assertEquals(listOf("Óxido", "Marea baja", "Luces de neón"), songs.map { it.title })
        assertEquals("Marea Baja · Óxido y Miel", songs[0].subtitle)
        assertFalse(songs[0].browsable)
        assertEquals("t1", songs[0].trackId)
        assertEquals(FolderKind.NONE, songs[0].folder)

        val favorites = MediaTree.children(MediaTree.FAVORITES_ID, state)
        assertEquals(listOf("t1"), favorites.map { it.id })
        assertEquals("t1", favorites[0].trackId)
    }

    @Test
    fun albumsArtistsPlaylistsSmartListsAndMixesExpandToTracks() {
        val albumItems = MediaTree.children(MediaTree.ALBUMS_ID, state)
        assertEquals(3, albumItems.size)
        assertEquals(FolderKind.ALBUM, albumItems[0].folder)
        assertTrue(albumItems[0].browsable)
        assertEquals("Óxido y Miel", albumItems[0].title)
        assertEquals("Marea Baja", albumItems[0].subtitle)
        assertTrue(albumItems[0].id.startsWith("album:"))
        assertEquals(listOf("t1"), MediaTree.children(albumItems[0].id, state).map { it.id })
        // El identificador del álbum es estable entre llamadas.
        assertEquals(albumItems[0].id, MediaTree.children(MediaTree.ALBUMS_ID, state)[0].id)

        val artistItems = MediaTree.children(MediaTree.ARTISTS_ID, state)
        assertEquals(listOf("Marea Baja", "Nocturno en Cobre"), artistItems.map { it.title })
        assertEquals("2 canciones", artistItems[0].subtitle)
        assertEquals(FolderKind.ARTIST, artistItems[0].folder)
        assertEquals(listOf("t1", "t2"), MediaTree.children(artistItems[0].id, state).map { it.id })

        val listItems = MediaTree.children(MediaTree.PLAYLISTS_ID, state)
        assertEquals(2, listItems.size)
        assertEquals("playlist:p1", listItems[0].id)
        assertEquals("Favoritas de la ruta", listItems[0].title)
        assertEquals("2 canciones", listItems[0].subtitle)
        assertEquals(FolderKind.PLAYLIST, listItems[0].folder)
        assertEquals("smart:s1", listItems[1].id)
        assertEquals("Jazz en alta resolución", listItems[1].title)
        assertEquals("Lista inteligente", listItems[1].subtitle)
        assertEquals(FolderKind.SMART, listItems[1].folder)
        // Las pistas borradas se omiten y se respeta el orden de la lista.
        assertEquals(listOf("t3", "t1"), MediaTree.children("playlist:p1", state).map { it.id })
        // La lista inteligente se evalúa con favoritos, calificaciones y reproducciones.
        assertEquals(listOf("t1"), MediaTree.children("smart:s1", state).map { it.id })

        val mixItems = MediaTree.children(MediaTree.MIXES_ID, state)
        assertEquals(1, mixItems.size)
        assertEquals("mix:top", mixItems[0].id)
        assertEquals("Más escuchadas", mixItems[0].title)
        assertEquals("Lo que más suena en Surco", mixItems[0].subtitle)
        assertEquals(FolderKind.MIX, mixItems[0].folder)
        assertEquals(listOf("t2", "t3"), MediaTree.children("mix:top", state).map { it.id })
    }

    @Test
    fun itemLookupResolvesContainersTracksAndRejectsUnknownIds() {
        assertEquals(MediaTree.ROOT_ID, MediaTree.item(MediaTree.ROOT_ID, state)!!.id)
        val albumId = MediaTree.children(MediaTree.ALBUMS_ID, state)[1].id
        assertEquals("Cartografía", MediaTree.item(albumId, state)!!.title)
        assertEquals("playlist:p1", MediaTree.item("playlist:p1", state)!!.id)
        assertEquals("Jazz en alta resolución", MediaTree.item("smart:s1", state)!!.title)
        assertEquals("Más escuchadas", MediaTree.item("mix:top", state)!!.title)

        val trackItem = MediaTree.item("t3", state)!!
        assertEquals("t3", trackItem.trackId)
        assertEquals("Luces de neón", trackItem.title)
        assertFalse(trackItem.browsable)
        assertEquals(FolderKind.NONE, trackItem.folder)

        assertNull(MediaTree.item("album:no-existe", state))
        assertNull(MediaTree.item("artist:no-existe", state))
        assertNull(MediaTree.item("playlist:no-existe", state))
        assertNull(MediaTree.item("smart:no-existe", state))
        assertNull(MediaTree.item("mix:no-existe", state))
        assertNull(MediaTree.item("nada", state))
        assertTrue(MediaTree.children("album:no-existe", state).isEmpty())
        assertTrue(MediaTree.children("artist:no-existe", state).isEmpty())
        assertTrue(MediaTree.children("playlist:no-existe", state).isEmpty())
        assertTrue(MediaTree.children("smart:no-existe", state).isEmpty())
        assertTrue(MediaTree.children("mix:no-existe", state).isEmpty())
        assertTrue(MediaTree.children("nada", state).isEmpty())
    }

    @Test
    fun searchMatchesTitleArtistAndAlbumWithoutCaseOrAccents() {
        assertEquals(listOf("t1", "t2"), MediaTree.search("marea", state).map { it.id })
        assertEquals(listOf("t1"), MediaTree.search("oxido miel", state).map { it.id })
        assertEquals(listOf("t3"), MediaTree.search("NOCTURNO", state).map { it.id })
        assertEquals(listOf("t2"), MediaTree.search("cartografia", state).map { it.id })
        assertEquals(listOf("t1"), MediaTree.search("marea", state, limit = 1).map { it.id })
        assertTrue(MediaTree.search("", state).isEmpty())
        assertTrue(MediaTree.search("   ", state).isEmpty())
        assertTrue(MediaTree.search("inexistente", state).isEmpty())
    }

    @Test
    fun contextAndStableKeyAreConsistent() {
        val context = MediaTree.contextOf(state)
        assertEquals(setOf("t1"), context.favorites)
        assertEquals(mapOf("t1" to 5), context.ratings)
        assertEquals(mapOf("t2" to 3), context.playCounts)
        assertEquals(mapOf("t2" to 5_000L), context.lastPlayedMs)

        val key = MediaTree.stableKey("Óxido y Miel|Marea Baja")
        assertEquals(24, key.length)
        assertEquals(key, MediaTree.stableKey("Óxido y Miel|Marea Baja"))
        assertTrue(key != MediaTree.stableKey("Cartografía|Marea Baja"))
        assertTrue(key.all { it in "0123456789abcdef" })
    }

    @Test
    fun emptyLibraryStillShowsSections() {
        val empty = LibraryUiState()
        val sections = MediaTree.children(MediaTree.ROOT_ID, empty)
        assertEquals(6, sections.size)
        assertEquals("0 pistas", sections[0].subtitle)
        assertEquals("0 álbumes", sections[1].subtitle)
        assertEquals("0 artistas", sections[2].subtitle)
        assertEquals("0 listas", sections[3].subtitle)
        assertEquals("0 pistas", sections[5].subtitle)
        assertTrue(MediaTree.children(MediaTree.SONGS_ID, empty).isEmpty())
        assertTrue(MediaTree.children(MediaTree.FAVORITES_ID, empty).isEmpty())
        assertTrue(MediaTree.children(MediaTree.MIXES_ID, empty).isEmpty())
        assertTrue(MediaTree.search("algo", empty).isEmpty())
    }
}
