package com.pedro.surco.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.PillStyle
import com.pedro.surco.ui.components.SurcoIconButton
import com.pedro.surco.ui.theme.Bg
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Sage
import com.pedro.surco.ui.theme.SpaceGrotesk
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.Surface4
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary

@Composable
fun OnboardingScreen(
    hasStorage: Boolean,
    hasNotifications: Boolean,
    onRequestStorage: () -> Unit,
    onRequestNotifications: () -> Unit,
    onStart: () -> Unit,
) {
    var step by remember { mutableIntStateOf(0) }

    Box(Modifier.fillMaxSize().background(Bg)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(460.dp)
                .background(Brush.verticalGradient(listOf(Copper.copy(alpha = 0.16f), Color.Transparent))),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 26.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (step == 1) {
                    SurcoIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", { step = 0 })
                    Spacer(Modifier.width(4.dp))
                }
                Overline(if (step == 0) "Reproductor local" else "Permisos")
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    repeat(2) { index ->
                        Box(
                            Modifier
                                .padding(start = 6.dp)
                                .height(6.dp)
                                .width(if (index == step) 24.dp else 8.dp)
                                .clip(CircleShape)
                                .background(if (index == step) Copper else Surface4),
                        )
                    }
                }
            }

            if (step == 0) {
                WelcomeContent(Modifier.weight(1f))
                PillButton(
                    text = "Continuar",
                    onClick = { step = 1 },
                    modifier = Modifier.fillMaxWidth(),
                    height = 54.dp,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Sin anuncios  ·  Sin cuentas  ·  Sin rastreo",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
            } else {
                PermissionContent(
                    hasStorage = hasStorage,
                    hasNotifications = hasNotifications,
                    onRequestStorage = onRequestStorage,
                    onRequestNotifications = onRequestNotifications,
                    modifier = Modifier.weight(1f),
                )
                PillButton(
                    text = if (hasStorage) "Empezar a escuchar" else "Conceder acceso a archivos",
                    onClick = { if (hasStorage) onStart() else onRequestStorage() },
                    modifier = Modifier.fillMaxWidth(),
                    height = 54.dp,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Puedes cambiar estos permisos cuando quieras desde Ajustes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun WelcomeContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(6.dp))
        VinylEmblem(168.dp)
        Spacer(Modifier.height(22.dp))
        Text(
            text = "Surco",
            style = MaterialTheme.typography.displayLarge.copy(fontSize = 46.sp, letterSpacing = (-1.6).sp),
            color = TextPrimary,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Un reproductor para tu música local, con ecualizador propio y salida USB.",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(26.dp))
        FeatureRow(
            icon = Icons.Rounded.GraphicEq,
            title = "Hasta 24 bits / 192 kHz",
            description = "FLAC de alta resolución, reproducción sin cortes y salida PCM de 32 bits.",
        )
        FeatureRow(
            icon = Icons.Rounded.Tune,
            title = "Ecualizador de 10 bandas",
            description = "DSP propio con preamplificador y presets, de 31 Hz a 16 kHz.",
        )
        FeatureRow(
            icon = Icons.Rounded.Usb,
            title = "DAC USB",
            description = "Elige la salida conectada y consulta las capacidades que anuncia.",
        )
        FeatureRow(
            icon = Icons.Rounded.Edit,
            title = "Letras, listas y etiquetas",
            description = "Letras sincronizadas, listas, favoritos y editor de etiquetas FLAC.",
        )
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, description: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Copper, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@Composable
private fun PermissionContent(
    hasStorage: Boolean,
    hasNotifications: Boolean,
    onRequestStorage: () -> Unit,
    onRequestNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 14.dp),
    ) {
        Text(
            text = "Acceso a tus archivos",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Surco necesita permiso para leer tu almacenamiento y encontrar tus archivos de audio. También lo usa para escribir las etiquetas cuando editas un FLAC. Tu música no sale del teléfono.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        Spacer(Modifier.height(22.dp))
        PermissionCard(
            icon = Icons.Rounded.FolderOpen,
            title = "Archivos y música",
            description = "Obligatorio para escanear la biblioteca y editar etiquetas.",
            granted = hasStorage,
            actionLabel = "Conceder acceso",
            onAction = onRequestStorage,
        )
        Spacer(Modifier.height(12.dp))
        PermissionCard(
            icon = Icons.Rounded.Notifications,
            title = "Notificaciones",
            description = "Opcional. Muestra los controles de reproducción en la barra de estado.",
            granted = hasNotifications,
            actionLabel = "Permitir",
            onAction = onRequestNotifications,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "En Android 11 o posterior, el acceso se activa en la pantalla de ajustes del sistema con la opción «Permitir acceso a todos los archivos».",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Surface1)
            .border(1.dp, if (granted) Sage.copy(alpha = 0.35f) else Outline, RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Surface2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Copper, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(2.dp))
                Text(description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        Spacer(Modifier.height(14.dp))
        if (granted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Sage, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Concedido", style = MaterialTheme.typography.labelLarge, color = Sage)
            }
        } else {
            PillButton(
                text = actionLabel,
                onClick = onAction,
                style = PillStyle.Primary,
                height = 40.dp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun VinylEmblem(size: Dp) {
    val transition = rememberInfiniteTransition(label = "vinilo")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 28000, easing = LinearEasing)),
        label = "giro",
    )
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = angle },
        ) {
            val radius = this.size.minDimension / 2f
            val c = center
            drawCircle(color = Color(0xFF17191D), radius = radius, center = c)
            drawCircle(color = Color(0xFF101216), radius = radius * 0.985f, center = c)
            // Reflejo suave
            drawArc(
                color = Color.White.copy(alpha = 0.055f),
                startAngle = -70f,
                sweepAngle = 46f,
                useCenter = false,
                topLeft = Offset(c.x - radius * 0.87f, c.y - radius * 0.87f),
                size = Size(radius * 1.74f, radius * 1.74f),
                style = Stroke(width = radius * 0.2f),
            )
            val rings = listOf(0.94f, 0.86f, 0.78f, 0.70f, 0.62f, 0.54f, 0.46f)
            rings.forEachIndexed { index, fraction ->
                drawCircle(
                    color = Copper.copy(alpha = (0.5f - index * 0.055f).coerceAtLeast(0.12f)),
                    radius = radius * fraction,
                    center = c,
                    style = Stroke(width = 1.4.dp.toPx()),
                )
            }
            drawArc(
                color = Copper,
                startAngle = -112f,
                sweepAngle = 30f,
                useCenter = false,
                topLeft = Offset(c.x - radius * 0.965f, c.y - radius * 0.965f),
                size = Size(radius * 1.93f, radius * 1.93f),
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
            )
            drawCircle(color = Copper, radius = radius * 0.31f, center = c)
            drawCircle(color = Color(0xFF14161A), radius = radius * 0.245f, center = c)
            drawCircle(color = Copper.copy(alpha = 0.85f), radius = radius * 0.06f, center = c)
            drawCircle(color = Color(0xFF0B0C0E), radius = radius * 0.024f, center = c)
        }
    }
}
