package com.pedro.surco.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.Mix
import com.pedro.surco.ui.theme.Bg
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary

/** Ancho del degradado que suaviza la tarjeta cortada en el borde derecho. */
private val FadeWidth = 40.dp

/**
 * Fila horizontal de mezclas. Cada tarjeta lleva la portada como miniatura
 * separada del texto y el borde derecho se funde con el fondo cuando quedan
 * tarjetas por ver.
 */
@Composable
fun MixCarousel(
    mixes: List<Mix>,
    artPathFor: (Mix) -> String?,
    onOpenMix: (Mix) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val canScrollForward by remember { derivedStateOf { listState.canScrollForward } }
    val fadeAlpha by animateFloatAsState(
        targetValue = if (canScrollForward) 1f else 0f,
        label = "mixFade",
    )
    Box(modifier.fillMaxWidth()) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(mixes, key = { "mix-${it.id}" }) { mix ->
                MixCard(
                    mix = mix,
                    artPath = artPathFor(mix),
                    onClick = { onOpenMix(mix) },
                )
            }
        }
        if (fadeAlpha > 0.01f) {
            Box(Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(FadeWidth)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Bg.copy(alpha = 0f), Bg.copy(alpha = fadeAlpha)),
                            ),
                        ),
                )
            }
        }
    }
}

@Composable
private fun MixCard(
    mix: Mix,
    artPath: String?,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .width(280.dp)
            .heightIn(min = 112.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(Surface2, Surface1, Surface1)))
            .border(1.dp, Outline.copy(alpha = 0.55f), shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (artPath != null) {
            CoverArt(artPath, 84.dp, corner = 18.dp)
        } else {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Copper.copy(alpha = 0.26f), Copper.copy(alpha = 0.08f)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Copper,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = mix.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${mix.trackIds.size} ${if (mix.trackIds.size == 1) "pista" else "pistas"}",
                style = MaterialTheme.typography.labelMedium,
                color = Copper,
                maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = mix.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
