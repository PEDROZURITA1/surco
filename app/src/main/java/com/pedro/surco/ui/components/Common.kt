package com.pedro.surco.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pedro.surco.data.Album
import com.pedro.surco.data.Track
import com.pedro.surco.data.formatDuration
import com.pedro.surco.data.formatSampleRateNumber
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.CopperBright
import com.pedro.surco.ui.theme.OnCopper
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.Surface3
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

object ArtCache {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    private fun key(path: String, px: Int): String = "$path|${File(path).lastModified()}|$px"

    fun peek(path: String?, px: Int): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        return cache.get(key(path, px))?.asImageBitmap()
    }

    fun load(path: String?, px: Int): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.isFile) return null
        val cacheKey = key(path, px)
        cache.get(cacheKey)?.let { return it.asImageBitmap() }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
        val bitmap = BitmapFactory.decodeFile(
            path,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return null
        cache.put(cacheKey, bitmap)
        return bitmap.asImageBitmap()
    }

    fun clear() {
        cache.evictAll()
    }
}

/**
 * Portada efectiva de cada pista: la del álbum (que ya incluye la carátula personalizada)
 * o, si la pista no está en ningún álbum, la suya propia.
 */
@Composable
fun rememberArtMap(library: com.pedro.surco.data.LibraryUiState): Map<String, String?> {
    return androidx.compose.runtime.remember(library.albums) {
        HashMap<String, String?>().apply {
            for (album in library.albums) {
                for (track in album.tracks) put(track.id, album.artPath ?: track.artPath)
            }
        }
    }
}

fun com.pedro.surco.data.LibraryUiState.artFor(track: Track?): String? {
    if (track == null) return null
    val album = albums.firstOrNull { candidate -> candidate.tracks.any { it.id == track.id } }
    return album?.artPath ?: track.artPath
}

@Composable
fun rememberArt(path: String?, px: Int): ImageBitmap? {
    val state = produceState<ImageBitmap?>(
        initialValue = ArtCache.peek(path, px),
        key1 = path,
        key2 = px,
    ) {
        value = if (path.isNullOrBlank()) null else withContext(Dispatchers.IO) { ArtCache.load(path, px) }
    }
    return state.value
}

@Composable
fun CoverArt(
    path: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
    shape: Shape = RoundedCornerShape(corner),
) {
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceIn(48, 1024)
    val art = rememberArt(path, px)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Brush.linearGradient(listOf(Surface3, Surface1))),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = null,
                tint = Copper.copy(alpha = 0.5f),
                modifier = Modifier.size(size * 0.38f),
            )
        }
    }
}

@Composable
fun SurcoIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TextPrimary,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    iconSize: Dp = 24.dp,
) {
    IconButton(onClick = onClick, modifier = modifier.size(size), enabled = enabled) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.3f),
            modifier = Modifier.size(iconSize),
        )
    }
}

enum class PillStyle { Primary, Tonal, Outline, Ghost }

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: PillStyle = PillStyle.Primary,
    enabled: Boolean = true,
    height: Dp = 48.dp,
) {
    val container = when (style) {
        PillStyle.Primary -> Copper
        PillStyle.Tonal -> Surface3
        PillStyle.Outline -> Color.Transparent
        PillStyle.Ghost -> Color.Transparent
    }
    val content = when (style) {
        PillStyle.Primary -> OnCopper
        PillStyle.Tonal -> TextPrimary
        PillStyle.Outline -> TextPrimary
        PillStyle.Ghost -> Copper
    }
    val border = if (style == PillStyle.Outline) BorderStroke(1.dp, Outline) else null
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(height),
        shape = CircleShape,
        border = border,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = if (style == PillStyle.Primary) Copper.copy(alpha = 0.28f) else Surface2,
            disabledContentColor = TextMuted,
        ),
        contentPadding = PaddingValues(horizontal = 22.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun SurcoChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) Copper else Surface2)
            .then(if (selected) Modifier else Modifier.border(1.dp, Outline, CircleShape))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) OnCopper else TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
fun Overline(text: String, modifier: Modifier = Modifier, color: Color = Copper) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        letterSpacing = 1.8.sp,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
fun HiResChip(modifier: Modifier = Modifier, text: String = "HI-RES") {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Copper.copy(alpha = 0.16f))
            .border(1.dp, Copper.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = Copper,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (actionText != null && onAction != null) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onAction)
                    .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(actionText, style = MaterialTheme.typography.labelLarge, color = Copper)
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Copper, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun SurcoTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(56.dp)
            .padding(start = if (onBack != null) 8.dp else 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            SurcoIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", onBack)
            Spacer(Modifier.width(4.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryText: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(Surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Copper, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            PillButton(actionText, onAction)
        }
        if (secondaryText != null && onSecondary != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = secondaryText,
                style = MaterialTheme.typography.labelLarge,
                color = Copper,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onSecondary)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
fun SurcoDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = 20.dp),
        thickness = 1.dp,
        color = Outline.copy(alpha = 0.55f),
    )
}

@Composable
fun SurcoRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    tint: Color = Copper,
    iconBackground: Color = Surface2,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (trailing != null) {
            trailing()
        } else if (onClick != null) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted, modifier = Modifier.size(22.dp))
        }
    }
}

private fun hiResTag(track: Track): String {
    val bits = track.bitsPerSample
    val rate = track.sampleRateHz
    return if (bits != null && rate != null) "$bits/${formatSampleRateNumber(rate)}" else "HI-RES"
}

/** Cinco estrellas para calificar una pista. Tocar la estrella activa borra la calificación. */
@Composable
fun RatingStars(
    rating: Int,
    onRate: (Int) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    enabled: Boolean = true,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        for (star in 1..5) {
            val filled = star <= rating
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = enabled) { onRate(if (rating == star) 0 else star) }
                    .padding(3.dp),
            ) {
                Icon(
                    imageVector = if (filled) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = "$star ${if (star == 1) "estrella" else "estrellas"}",
                    tint = if (filled) Copper else TextMuted,
                    modifier = Modifier.size(size),
                )
            }
        }
    }
}

@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    leadingNumber: Int? = null,
    showArt: Boolean = true,
    showAlbum: Boolean = true,
    subtitleOverride: String? = null,
    artPath: String? = track.artPath,
    rating: Int = 0,
    favorite: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingNumber != null) {
            Text(
                text = leadingNumber.toString().padStart(2, '0'),
                style = MaterialTheme.typography.labelMedium,
                color = if (isCurrent) Copper else TextMuted,
                modifier = Modifier.width(30.dp),
            )
        } else if (showArt) {
            CoverArt(artPath ?: track.artPath, 46.dp, corner = 11.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCurrent) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Copper, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isCurrent) Copper else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(2.dp))
            val subtitle = subtitleOverride ?: buildString {
                append(track.artist)
                if (showAlbum && track.album.isNotBlank() && track.album != "Sin álbum") {
                    append(" · ")
                    append(track.album)
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (favorite) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.Favorite, contentDescription = "Favorita", tint = CopperBright, modifier = Modifier.size(14.dp))
        }
        if (rating > 0) {
            Spacer(Modifier.width(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Star, contentDescription = "Calificación $rating de 5", tint = Copper, modifier = Modifier.size(13.dp))
                Text("$rating", style = MaterialTheme.typography.labelSmall, color = Copper)
            }
        }
        if (track.isHiRes) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Copper.copy(alpha = 0.12f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(hiResTag(track), style = MaterialTheme.typography.labelSmall, color = Copper)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(formatDuration(track.durationMs), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        SurcoIconButton(
            icon = Icons.Rounded.MoreVert,
            contentDescription = "Más opciones",
            onClick = onMore,
            tint = TextMuted,
            size = 36.dp,
            iconSize = 20.dp,
        )
    }
}

@Composable
fun AlbumCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 152.dp,
) {
    Column(
        modifier = modifier
            .width(width)
            .clickable(onClick = onClick),
    ) {
        Box {
            CoverArt(album.artPath, width, corner = 18.dp)
            if (album.hasHiRes) {
                Box(Modifier.align(Alignment.TopStart).padding(8.dp)) {
                    HiResChip()
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            text = album.title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        val subtitle = buildString {
            append(album.artist)
            album.year?.let { append(" · "); append(it) }
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
    }
}
