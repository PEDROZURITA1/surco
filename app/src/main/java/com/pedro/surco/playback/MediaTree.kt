package com.pedro.surco.playback

import com.pedro.surco.data.LibraryUiState
import com.pedro.surco.data.SmartContext
import com.pedro.surco.data.SmartPlaylists
import com.pedro.surco.data.Track
import com.pedro.surco.data.normalizeForSearch
import java.security.MessageDigest

enum class FolderKind { NONE, ROOT, SONGS, ALBUMS, ARTISTS, PLAYLISTS, MIXES, FAVORITES, ALBUM, ARTIST, PLAYLIST, SMART, MIX }

/**
 * Nodo del árbol que se publica a Android Auto, Asistente y otros exploradores de Media3.
 * Es un modelo sin dependencias de Android para poder probarlo en JVM.
 */
data class TreeItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val browsable: Boolean = false,
    val trackId: String? = null,
    val folder: FolderKind = FolderKind.NONE,
)

object MediaTree {
    const val ROOT_ID = "surco_root"
    const val SONGS_ID = "surco_songs"
    const val ALBUMS_ID = "surco_albums"
    const val ARTISTS_ID = "surco_artists"
    const val PLAYLISTS_ID = "surco_playlists"
    const val MIXES_ID = "surco_mixes"
    const val FAVORITES_ID = "surco_favorites"

    private const val ALBUM_PREFIX = "album:"
    private const val ARTIST_PREFIX = "artist:"
    private const val PLAYLIST_PREFIX = "playlist:"
    private const val SMART_PREFIX = "smart:"
    private const val MIX_PREFIX = "mix:"

    fun rootItem(): TreeItem = TreeItem(ROOT_ID, "Surco", "Tu música local", browsable = true, folder = FolderKind.ROOT)

    fun children(id: String, state: LibraryUiState): List<TreeItem> = when {
        id == ROOT_ID -> listOf(
            TreeItem(SONGS_ID, "Canciones", "${state.tracks.size} pistas", browsable = true, folder = FolderKind.SONGS),
            TreeItem(ALBUMS_ID, "Álbumes", "${state.albums.size} álbumes", browsable = true, folder = FolderKind.ALBUMS),
            TreeItem(ARTISTS_ID, "Artistas", "${state.artists.size} artistas", browsable = true, folder = FolderKind.ARTISTS),
            TreeItem(PLAYLISTS_ID, "Listas", "${state.playlists.size + state.smartPlaylists.size} listas", browsable = true, folder = FolderKind.PLAYLISTS),
            TreeItem(MIXES_ID, "Mezclas", "Automáticas", browsable = true, folder = FolderKind.MIXES),
            TreeItem(FAVORITES_ID, "Favoritos", "${state.tracks.count { it.id in state.favorites }} pistas", browsable = true, folder = FolderKind.FAVORITES),
        )
        id == SONGS_ID -> state.tracks.map { playable(it) }
        id == ALBUMS_ID -> state.albums.map { album ->
            TreeItem(
                id = ALBUM_PREFIX + stableKey(album.key),
                title = album.title,
                subtitle = album.artist,
                browsable = true,
                folder = FolderKind.ALBUM,
            )
        }
        id == ARTISTS_ID -> state.artists.map { artist ->
            TreeItem(
                id = ARTIST_PREFIX + stableKey(artist.name),
                title = artist.name,
                subtitle = "${artist.tracks.size} canciones",
                browsable = true,
                folder = FolderKind.ARTIST,
            )
        }
        id == PLAYLISTS_ID -> buildList {
            state.playlists.forEach { playlist ->
                add(
                    TreeItem(
                        id = PLAYLIST_PREFIX + playlist.id,
                        title = playlist.name,
                        subtitle = "${playlist.trackIds.count { tid -> state.tracks.any { it.id == tid } }} canciones",
                        browsable = true,
                        folder = FolderKind.PLAYLIST,
                    )
                )
            }
            state.smartPlaylists.forEach { smart ->
                add(
                    TreeItem(
                        id = SMART_PREFIX + smart.id,
                        title = smart.name,
                        subtitle = "Lista inteligente",
                        browsable = true,
                        folder = FolderKind.SMART,
                    )
                )
            }
        }
        id == MIXES_ID -> state.mixes.map { mix ->
            TreeItem(
                id = MIX_PREFIX + mix.id,
                title = mix.title,
                subtitle = mix.subtitle,
                browsable = true,
                folder = FolderKind.MIX,
            )
        }
        id == FAVORITES_ID -> {
            val byId = state.tracks.associateBy { it.id }
            state.favorites.mapNotNull { byId[it] }.map { playable(it) }
        }
        id.startsWith(ALBUM_PREFIX) -> {
            val key = id.removePrefix(ALBUM_PREFIX)
            state.albums.firstOrNull { stableKey(it.key) == key }?.tracks.orEmpty().map { playable(it) }
        }
        id.startsWith(ARTIST_PREFIX) -> {
            val key = id.removePrefix(ARTIST_PREFIX)
            state.artists.firstOrNull { stableKey(it.name) == key }?.tracks.orEmpty().map { playable(it) }
        }
        id.startsWith(PLAYLIST_PREFIX) -> {
            val playlist = state.playlists.firstOrNull { it.id == id.removePrefix(PLAYLIST_PREFIX) }
            val byId = state.tracks.associateBy { it.id }
            playlist?.trackIds.orEmpty().mapNotNull { byId[it] }.map { playable(it) }
        }
        id.startsWith(SMART_PREFIX) -> {
            val smart = state.smartPlaylists.firstOrNull { it.id == id.removePrefix(SMART_PREFIX) } ?: return emptyList()
            SmartPlaylists.evaluate(state.tracks, smart, contextOf(state)).map { playable(it) }
        }
        id.startsWith(MIX_PREFIX) -> {
            val mix = state.mixes.firstOrNull { it.id == id.removePrefix(MIX_PREFIX) }
            val byId = state.tracks.associateBy { it.id }
            mix?.trackIds.orEmpty().mapNotNull { byId[it] }.map { playable(it) }
        }
        else -> emptyList()
    }

    fun item(id: String, state: LibraryUiState): TreeItem? {
        if (id == ROOT_ID) return rootItem()
        val section = when (id) {
            SONGS_ID -> TreeItem(SONGS_ID, "Canciones", "${state.tracks.size} pistas", browsable = true, folder = FolderKind.SONGS)
            ALBUMS_ID -> TreeItem(ALBUMS_ID, "Álbumes", "${state.albums.size} álbumes", browsable = true, folder = FolderKind.ALBUMS)
            ARTISTS_ID -> TreeItem(ARTISTS_ID, "Artistas", "${state.artists.size} artistas", browsable = true, folder = FolderKind.ARTISTS)
            PLAYLISTS_ID -> TreeItem(PLAYLISTS_ID, "Listas", browsable = true, folder = FolderKind.PLAYLISTS)
            MIXES_ID -> TreeItem(MIXES_ID, "Mezclas", browsable = true, folder = FolderKind.MIXES)
            FAVORITES_ID -> TreeItem(FAVORITES_ID, "Favoritos", browsable = true, folder = FolderKind.FAVORITES)
            else -> null
        }
        if (section != null) return section
        when {
            id.startsWith(ALBUM_PREFIX) -> {
                val key = id.removePrefix(ALBUM_PREFIX)
                val album = state.albums.firstOrNull { stableKey(it.key) == key } ?: return null
                return TreeItem(id, album.title, album.artist, browsable = true, folder = FolderKind.ALBUM)
            }
            id.startsWith(ARTIST_PREFIX) -> {
                val key = id.removePrefix(ARTIST_PREFIX)
                val artist = state.artists.firstOrNull { stableKey(it.name) == key } ?: return null
                return TreeItem(id, artist.name, "${artist.tracks.size} canciones", browsable = true, folder = FolderKind.ARTIST)
            }
            id.startsWith(PLAYLIST_PREFIX) -> {
                val playlist = state.playlists.firstOrNull { it.id == id.removePrefix(PLAYLIST_PREFIX) } ?: return null
                return TreeItem(id, playlist.name, "${playlist.trackIds.size} canciones", browsable = true, folder = FolderKind.PLAYLIST)
            }
            id.startsWith(SMART_PREFIX) -> {
                val smart = state.smartPlaylists.firstOrNull { it.id == id.removePrefix(SMART_PREFIX) } ?: return null
                return TreeItem(id, smart.name, "Lista inteligente", browsable = true, folder = FolderKind.SMART)
            }
            id.startsWith(MIX_PREFIX) -> {
                val mix = state.mixes.firstOrNull { it.id == id.removePrefix(MIX_PREFIX) } ?: return null
                return TreeItem(id, mix.title, mix.subtitle, browsable = true, folder = FolderKind.MIX)
            }
        }
        val track = state.tracks.firstOrNull { it.id == id } ?: return null
        return playable(track)
    }

    /** Busca por título, artista o álbum sin distinguir mayúsculas ni tildes. */
    fun search(query: String, state: LibraryUiState, limit: Int = 60): List<TreeItem> {
        val tokens = normalizeForSearch(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        return state.tracks.asSequence()
            .filter { track ->
                val haystack = normalizeForSearch("${track.title} ${track.artist} ${track.album} ${track.albumArtist}")
                tokens.all { it in haystack }
            }
            .take(limit)
            .map { playable(it) }
            .toList()
    }

    fun contextOf(state: LibraryUiState): SmartContext = SmartContext(
        favorites = state.favorites.toSet(),
        ratings = state.ratings,
        playCounts = state.playCounts,
        lastPlayedMs = state.lastPlayedMs,
    )

    private fun playable(track: Track): TreeItem = TreeItem(
        id = track.id,
        title = track.title,
        subtitle = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
        browsable = false,
        trackId = track.id,
        folder = FolderKind.NONE,
    )

    fun stableKey(text: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }
}
