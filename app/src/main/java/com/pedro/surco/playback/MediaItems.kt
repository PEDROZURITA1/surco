package com.pedro.surco.playback

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.pedro.surco.data.Track
import java.io.File

fun buildMediaItem(context: Context, track: Track): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(track.title)
        .setArtist(track.artist)
        .setAlbumTitle(track.album)
        .setAlbumArtist(track.albumArtist)
        .setTrackNumber(track.trackNumber)
        .setGenre(track.genre)
        .setComposer(track.composer)
        .setRecordingYear(track.year)
        .setIsPlayable(true)
        .setIsBrowsable(false)

    val artPath = track.artPath
    if (!artPath.isNullOrBlank()) {
        val file = File(artPath)
        if (file.isFile) {
            runCatching {
                val artUri = FileProvider.getUriForFile(context, "${context.packageName}.art", file)
                runCatching {
                    context.grantUriPermission("com.android.systemui", artUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                metadata.setArtworkUri(artUri)
            }
        }
    }

    val builder = MediaItem.Builder()
        .setMediaId(track.id)
        .setUri(Uri.fromFile(File(track.path)))
        .setMediaMetadata(metadata.build())
    val clipStart = track.clipStartMs
    if (clipStart != null) {
        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(clipStart.coerceAtLeast(0L))
        val clipEnd = track.clipEndMs
        if (clipEnd != null && clipEnd > clipStart) clipping.setEndPositionMs(clipEnd)
        builder.setClippingConfiguration(clipping.build())
    }
    return builder.build()
}
