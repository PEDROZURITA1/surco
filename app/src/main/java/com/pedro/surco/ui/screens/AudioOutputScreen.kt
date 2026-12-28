package com.pedro.surco.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.AudioOutputDevice
import com.pedro.surco.data.OutputKind
import com.pedro.surco.data.SettingsStore
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.SurcoIconButton
import com.pedro.surco.ui.components.SurcoTopBar
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.CopperBright
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Sage
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary

private fun iconFor(kind: OutputKind): ImageVector = when (kind) {
    OutputKind.USB -> Icons.Rounded.Usb
    OutputKind.WIRED -> Icons.Rounded.Headphones
    OutputKind.BLUETOOTH -> Icons.Rounded.Bluetooth
    OutputKind.HDMI -> Icons.Rounded.Tv
    OutputKind.LINE -> Icons.Rounded.Cable
    OutputKind.SPEAKER -> Icons.Rounded.Speaker
    OutputKind.OTHER -> Icons.Rounded.Headphones
}

@Composable
fun AudioOutputScreen(
    devices: List<AudioOutputDevice>,
    preferredOutputId: Int,
    onSelect: (Int) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(
            title = "Salida de audio",
            onBack = onBack,
            actions = {
                SurcoIconButton(Icons.Rounded.Refresh, "Actualizar dispositivos", onRefresh, tint = TextSecondary)
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Surface1)
                    .border(1.dp, Outline.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                    .padding(16.dp),
            ) {
                Overline("Cómo funciona")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Surco reproduce en PCM flotante de 32 bits y deja que Android entregue la señal al dispositivo que elijas. Con un DAC USB conectado por cable OTG, el sistema envía el audio directamente al DAC y respeta la frecuencia original del archivo cuando el DAC la admite. Si conectas o quitas auriculares, la salida se actualiza sola.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            Spacer(Modifier.height(20.dp))
            Text(
                text = "Dispositivos",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                modifier = Modifier.padding(bottom = 10.dp),
            )

            val autoSelected = preferredOutputId == SettingsStore.AUTO_OUTPUT_ID
            DeviceRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Automática",
                subtitle = "Surco usa la salida que Android elija en cada momento (altavoz, auriculares, USB o Bluetooth).",
                selected = autoSelected,
                onClick = { onSelect(SettingsStore.AUTO_OUTPUT_ID) },
            )

            Spacer(Modifier.height(8.dp))

            if (devices.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Surface1)
                        .padding(18.dp),
                ) {
                    Text("No se detectan salidas de audio", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Conecta unos auriculares o un DAC USB y pulsa actualizar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            } else {
                devices.forEach { device ->
                    DeviceRow(
                        icon = iconFor(device.kind),
                        title = device.name,
                        subtitle = "${device.kind.label} · ${device.capabilities}",
                        selected = preferredOutputId == device.id,
                        highlight = device.isUsb,
                        onClick = { onSelect(device.id) },
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (!autoSelected && devices.none { it.id == preferredOutputId }) {
                    Text(
                        text = "El dispositivo que elegiste ya no está conectado. Surco volverá a la salida automática.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Copper,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    highlight: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Copper.copy(alpha = 0.10f) else Surface1)
            .border(
                width = 1.dp,
                color = if (selected) Copper.copy(alpha = 0.55f) else Outline.copy(alpha = 0.6f),
                shape = RoundedCornerShape(20.dp),
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(if (highlight) Copper.copy(alpha = 0.16f) else Surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (highlight) CopperBright else Copper, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) CopperBright else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (selected) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Seleccionada", tint = Sage, modifier = Modifier.size(22.dp))
        } else {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, Outline, CircleShape),
            )
        }
    }
}
