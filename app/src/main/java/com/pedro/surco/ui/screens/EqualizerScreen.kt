package com.pedro.surco.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pedro.surco.playback.AudioFxController
import com.pedro.surco.playback.AutoEqParser
import com.pedro.surco.playback.BANDS
import com.pedro.surco.playback.EQ_FILTER_GAIN_MAX
import com.pedro.surco.playback.EQ_FILTER_MAX
import com.pedro.surco.playback.EQ_FREQ_MAX
import com.pedro.surco.playback.EQ_FREQ_MIN
import com.pedro.surco.playback.EQ_MAX_DB
import com.pedro.surco.playback.EQ_MIN_DB
import com.pedro.surco.playback.EQ_PRESETS
import com.pedro.surco.playback.EQ_PREAMP_MAX_DB
import com.pedro.surco.playback.EQ_PREAMP_MIN_DB
import com.pedro.surco.playback.EQ_Q_MAX
import com.pedro.surco.playback.EQ_Q_MIN
import com.pedro.surco.playback.EqFilter
import com.pedro.surco.playback.EqFilterType
import com.pedro.surco.playback.EqResponse
import com.pedro.surco.playback.EqSettings
import com.pedro.surco.playback.EqualizerController
import com.pedro.surco.playback.PRESET_CUSTOM
import com.pedro.surco.playback.ReplayGainMode
import com.pedro.surco.playback.formatGainDb
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.PillStyle
import com.pedro.surco.ui.components.SurcoChip
import com.pedro.surco.ui.components.SurcoIconButton
import com.pedro.surco.ui.components.SurcoTopBar
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.CopperBright
import com.pedro.surco.ui.theme.OnCopper
import com.pedro.surco.ui.theme.Outline
import com.pedro.surco.ui.theme.Sage
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.Surface3
import com.pedro.surco.ui.theme.Surface4
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

private val EQ_TABS = listOf("Gráfico", "Paramétrico", "ReplayGain", "Efectos", "Salida")

@Composable
fun EqualizerScreen(
    controller: EqualizerController,
    fxController: AudioFxController,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
    onOpenAudioOutput: () -> Unit,
) {
    val settings by controller.state.collectAsState()
    val rg by fxController.replayGain.collectAsState()
    val fx by fxController.fx.collectAsState()
    val applied by fxController.applied.collectAsState()
    val perOutput by controller.perOutput.collectAsState()
    val activeKey by controller.activeOutputKey.collectAsState()
    var tab by remember { mutableStateOf(0) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val autoEqLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
            }
            if (text.isNullOrBlank()) {
                onToast("No se pudo leer el archivo")
                return@launch
            }
            val result = AutoEqParser.parse(text)
            if (result.filters.isEmpty() && result.preampDb == null) {
                onToast("No se encontraron filtros de AutoEQ en ese archivo")
                return@launch
            }
            controller.applyAutoEq(result)
            controller.setUseParametric(true)
            controller.setEnabled(true)
            val ignored = if (result.ignoredFilters > 0) " · ${result.ignoredFilters} ignorados" else ""
            onToast("AutoEQ: ${result.filters.size} ${if (result.filters.size == 1) "filtro aplicado" else "filtros aplicados"}$ignored")
        }
    }

    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(
            title = "Ecualizador",
            subtitle = when {
                !settings.enabled -> "Apagado · ${EqualizerController.presetName(settings.presetId)}"
                settings.useParametric -> "Paramétrico · ${settings.filters.size} ${if (settings.filters.size == 1) "filtro" else "filtros"}"
                else -> EqualizerController.presetName(settings.presetId)
            },
            onBack = onBack,
            actions = {
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = { controller.setEnabled(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OnCopper,
                        checkedTrackColor = Copper,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = Surface3,
                        uncheckedBorderColor = Outline,
                    ),
                )
            },
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 10.dp),
        ) {
            items(EQ_TABS.size) { index ->
                SurcoChip(
                    text = EQ_TABS[index],
                    selected = tab == index,
                    onClick = { tab = index },
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            when (tab) {
                0 -> GraphicTab(settings = settings, controller = controller)
                1 -> ParametricTab(
                    settings = settings,
                    controller = controller,
                    onImportAutoEq = {
                        runCatching { autoEqLauncher.launch(arrayOf("*/*")) }
                            .onFailure { onToast("No hay un selector de archivos disponible") }
                    },
                )
                2 -> ReplayGainTab(
                    mode = rg.mode,
                    preampDb = rg.preampDb,
                    fallbackDb = rg.fallbackDb,
                    preventClipping = rg.preventClipping,
                    appliedSummary = applied?.let { rgInfo ->
                        buildString {
                            append("Sonando ahora: ").append(formatGainDb(rgApplied(rgAppliedValue = rgInfo.appliedGainDb)))
                            append("\n").append(rgInfo.summary)
                        }
                    },
                    onMode = { fxController.setMode(it) },
                    onPreamp = { fxController.setPreamp(it) },
                    onFallback = { fxController.setFallback(it) },
                    onPreventClipping = { fxController.setPreventClipping(it) },
                )
                3 -> FxTab(
                    crossfeed = fx.crossfeed,
                    crossfeedLevel = fx.crossfeedLevel,
                    mono = fx.mono,
                    balance = fx.balance,
                    onCrossfeed = { fxController.setCrossfeed(it) },
                    onCrossfeedLevel = { fxController.setCrossfeedLevel(it) },
                    onMono = { fxController.setMono(it) },
                    onBalance = { fxController.setBalance(it) },
                )
                else -> OutputTab(
                    perOutput = perOutput,
                    activeKey = activeKey,
                    onPerOutput = { controller.setPerOutput(it) },
                    onResetActive = { controller.resetActiveProfile() },
                    onOpenAudioOutput = onOpenAudioOutput,
                )
            }
        }
    }
}

private fun rgApplied(rgAppliedValue: Float): Float = rgAppliedValue

private fun formatDb(value: Float): String {
    val v = if (abs(value) < 0.05f) 0f else value
    val sign = if (v > 0f) "+" else ""
    return if (v == Math.floor(v.toDouble()).toFloat()) String.format(Locale.US, "%s%d dB", sign, v.toInt())
    else String.format(Locale.US, "%s%.1f dB", sign, v)
}

@Composable
private fun EqCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Surface1)
            .border(1.dp, Outline.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column { content() }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnCopper,
                checkedTrackColor = Copper,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = Surface3,
                uncheckedBorderColor = Outline,
            ),
        )
    }
}

// ---------------------------------------------------------------------------
// Pestaña Gráfico
// ---------------------------------------------------------------------------

@Composable
private fun GraphicTab(settings: EqSettings, controller: EqualizerController) {
    Column {
        EqCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Respuesta estimada", style = MaterialTheme.typography.labelLarge, color = TextSecondary, modifier = Modifier.weight(1f))
                Text(
                    text = when {
                        !settings.enabled -> "Apagado"
                        settings.useParametric -> "Paramétrico activo"
                        else -> "Activo"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (settings.enabled) Sage else TextMuted,
                )
            }
            Spacer(Modifier.height(8.dp))
            EqCurve(
                curveSettings = if (settings.useParametric) settings.copy(useParametric = false) else settings,
                dimmed = !settings.enabled || settings.useParametric,
                modifier = Modifier.fillMaxWidth().height(160.dp),
            )
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("20 Hz", "100", "1 kHz", "10 kHz", "20 kHz").forEachIndexed { index, label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        textAlign = when (index) {
                            0 -> TextAlign.Start
                            4 -> TextAlign.End
                            else -> TextAlign.Center
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (settings.useParametric) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Ahora mismo está activo el modo paramétrico. Esta curva muestra el ajuste gráfico, pero no se oye hasta que vuelvas al modo gráfico.",
                style = MaterialTheme.typography.bodySmall,
                color = Copper,
                modifier = Modifier.padding(horizontal = 22.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Presets",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            modifier = Modifier.padding(start = 20.dp, bottom = 10.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (settings.presetId == PRESET_CUSTOM && !settings.useParametric) {
                item(key = "custom") { SurcoChip(text = "Personalizado", selected = true, onClick = {}) }
            }
            items(EQ_PRESETS, key = { it.id }) { preset ->
                SurcoChip(
                    text = preset.name,
                    selected = settings.presetId == preset.id && !settings.useParametric,
                    onClick = {
                        controller.selectPreset(preset.id)
                        if (!settings.enabled) controller.setEnabled(true)
                    },
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Bandas", style = MaterialTheme.typography.titleLarge, color = TextPrimary, modifier = Modifier.weight(1f))
            Text("+12 dB arriba · −12 dB abajo", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BANDS.forEachIndexed { index, band ->
                val gain = settings.gainsDb.getOrElse(index) { 0f }
                BandSlider(
                    label = band.label,
                    gainDb = gain,
                    enabled = true,
                    onChange = {
                        if (settings.useParametric) controller.setUseParametric(false)
                        controller.setBandGain(index, it)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        EqCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Preamplificador", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text("Baja la ganancia si notas distorsión al subir varias bandas.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Text(formatDb(settings.preampDb), style = MaterialTheme.typography.titleMedium, color = CopperBright, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = settings.preampDb,
                onValueChange = { controller.setPreamp(it) },
                valueRange = EQ_PREAMP_MIN_DB..EQ_PREAMP_MAX_DB,
                colors = SliderDefaults.colors(thumbColor = Copper, activeTrackColor = Copper, inactiveTrackColor = Surface3),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            Row(Modifier.fillMaxWidth()) {
                Text("${EQ_PREAMP_MIN_DB.toInt()} dB", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Spacer(Modifier.weight(1f))
                Text("+${EQ_PREAMP_MAX_DB.toInt()} dB", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (settings.presetId == PRESET_CUSTOM) "Ajuste personalizado" else "Preset: ${EqualizerController.presetName(settings.presetId)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                SurcoChip(text = "Plano", selected = false, onClick = { controller.resetToFlat() })
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "El ecualizador procesa el audio en el teléfono con filtros biquad en coma flotante de 64 bits. En Plano o apagado escuchas la señal tal como viene en el archivo.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.padding(horizontal = 22.dp),
        )
    }
}

@Composable
private fun BandSlider(
    label: String,
    gainDb: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rounded = (gainDb * 2f).let { Math.round(it) / 2f }
    val shown = if (abs(rounded) < 0.05f) "0" else {
        val sign = if (rounded > 0f) "+" else "−"
        val absVal = abs(rounded)
        if (absVal == Math.floor(absVal.toDouble()).toFloat()) String.format(Locale.US, "%s%d", sign, absVal.toInt())
        else String.format(Locale.US, "%s%.1f", sign, absVal)
    }
    val trackHeight = 152.dp
    val trackHeightPx = with(LocalDensity.current) { trackHeight.toPx() }
    val span = EQ_MAX_DB - EQ_MIN_DB

    fun gainForY(y: Float): Float {
        val clampedY = y.coerceIn(0f, trackHeightPx)
        return (EQ_MAX_DB - (clampedY / trackHeightPx) * span).coerceIn(EQ_MIN_DB, EQ_MAX_DB)
    }

    Column(
        modifier = modifier.semantics { contentDescription = "Banda $label hercios, $shown decibelios" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = shown,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
            color = when {
                !enabled -> TextMuted
                abs(gainDb) < 0.05f -> TextSecondary
                else -> CopperBright
            },
            maxLines = 1,
            modifier = Modifier.height(20.dp),
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(30.dp)
                .height(trackHeight)
                .clip(RoundedCornerShape(15.dp))
                .background(Surface1)
                .border(1.dp, Outline.copy(alpha = 0.7f), RoundedCornerShape(15.dp))
                .pointerInput(enabled, trackHeightPx) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset -> onChange(gainForY(offset.y)) }
                }
                .pointerInput(enabled, trackHeightPx) {
                    if (!enabled) return@pointerInput
                    detectDragGestures { change, _ ->
                        change.consume()
                        onChange(gainForY(change.position.y))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val zeroY = h / 2f
                drawLine(color = Surface4, start = Offset(w * 0.22f, zeroY), end = Offset(w * 0.78f, zeroY), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                listOf(0.25f, 0.75f).forEach { fraction ->
                    drawLine(color = Surface3, start = Offset(w * 0.34f, h * fraction), end = Offset(w * 0.66f, h * fraction), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
                }
                val valueY = zeroY - (gainDb / EQ_MAX_DB) * (h / 2f)
                val top = minOf(zeroY, valueY)
                val bottom = maxOf(zeroY, valueY)
                if (bottom - top > 0.5f) {
                    drawRoundRect(
                        color = if (enabled) Copper else TextMuted,
                        topLeft = Offset(cx - 2.5.dp.toPx(), top),
                        size = Size(5.dp.toPx(), bottom - top),
                        cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                    )
                }
                val thumbHalf = 4.5.dp.toPx()
                val thumbCy = valueY.coerceIn(thumbHalf + 3.dp.toPx(), h - thumbHalf - 3.dp.toPx())
                drawRoundRect(
                    color = if (enabled) Copper else Surface3,
                    topLeft = Offset(cx - w * 0.38f, thumbCy - thumbHalf),
                    size = Size(w * 0.76f, thumbHalf * 2f),
                    cornerRadius = CornerRadius(thumbHalf, thumbHalf),
                )
                if (enabled) {
                    drawRoundRect(
                        color = OnCopper.copy(alpha = 0.35f),
                        topLeft = Offset(cx - 1.dp.toPx(), thumbCy - thumbHalf + 2.5.dp.toPx()),
                        size = Size(2.dp.toPx(), thumbHalf * 2f - 5.dp.toPx()),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) TextSecondary else TextMuted,
            maxLines = 1,
        )
    }
}

private fun logFreq(freq: Double): Float = (log10(freq / 20.0) / log10(20000.0 / 20.0)).toFloat()

@Composable
private fun EqCurve(
    curveSettings: EqSettings,
    dimmed: Boolean,
    modifier: Modifier = Modifier,
) {
    val points = remember(curveSettings.gainsDb, curveSettings.preampDb, curveSettings.filters, curveSettings.useParametric, curveSettings.enabled, dimmed) {
        val count = 140
        List(count) { index ->
            val t = index / (count - 1f)
            val freq = 20.0 * 1000.0.pow(t.toDouble())
            val raw = EqResponse.totalDb(curveSettings, freq, 48000.0)
            t to raw.coerceIn(-18.0, 18.0).toFloat()
        }
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val mid = h / 2f
        val step = w / 4f
        for (i in 1..4) {
            drawLine(color = Surface3, start = Offset(step * i, 0f), end = Offset(step * i, h), strokeWidth = 1.dp.toPx())
        }
        listOf(0.25f, 0.5f, 0.75f).forEach { fraction ->
            drawLine(color = Surface3, start = Offset(0f, h * fraction), end = Offset(w, h * fraction), strokeWidth = 1.dp.toPx())
        }
        drawLine(color = Outline, start = Offset(0f, mid), end = Offset(w, mid), strokeWidth = 1.5.dp.toPx())

        val path = Path()
        val fill = Path()
        points.forEachIndexed { index, (t, db) ->
            val x = t * w
            val y = mid - (db / 18f) * (h / 2f) * 0.94f
            if (index == 0) {
                path.moveTo(x, y)
                fill.moveTo(x, mid)
                fill.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(w, mid)
        fill.close()
        if (!dimmed) {
            drawPath(fill, color = Copper.copy(alpha = 0.12f))
        }
        drawPath(path, color = if (dimmed) TextMuted.copy(alpha = 0.7f) else Copper, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        if (!dimmed) {
            BANDS.forEach { band ->
                val t = logFreq(band.freqHz.toDouble())
                val db = EqResponse.totalDb(curveSettings, band.freqHz.toDouble(), 48000.0).coerceIn(-18.0, 18.0).toFloat()
                val x = t * w
                val y = mid - (db / 18f) * (h / 2f) * 0.94f
                drawCircle(color = CopperBright, radius = 3.5.dp.toPx(), center = Offset(x, y))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Pestaña Paramétrico
// ---------------------------------------------------------------------------

private fun formatFreq(freq: Float): String =
    if (freq >= 1000f) String.format(Locale.US, "%.2f kHz", freq / 1000f) else String.format(Locale.US, "%.0f Hz", freq)

private fun formatQ(q: Float): String = String.format(Locale.US, "%.2f", q)

@Composable
private fun ParametricTab(
    settings: EqSettings,
    controller: EqualizerController,
    onImportAutoEq: () -> Unit,
) {
    val preview = remember(settings) { settings.copy(useParametric = true, enabled = true) }
    Column {
        EqCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Respuesta paramétrica", style = MaterialTheme.typography.labelLarge, color = TextSecondary, modifier = Modifier.weight(1f))
                Text(
                    text = when {
                        settings.filters.isEmpty() -> "Sin filtros"
                        !settings.enabled -> "Apagado"
                        !settings.useParametric -> "Modo gráfico activo"
                        else -> "${settings.filters.size} ${if (settings.filters.size == 1) "filtro" else "filtros"}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (settings.enabled && settings.useParametric && settings.filters.isNotEmpty()) Sage else TextMuted,
                )
            }
            Spacer(Modifier.height(8.dp))
            EqCurve(
                curveSettings = preview,
                dimmed = !settings.enabled || !settings.useParametric || settings.filters.isEmpty(),
                modifier = Modifier.fillMaxWidth().height(150.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PillButton(
                text = "Importar AutoEQ",
                onClick = onImportAutoEq,
                icon = Icons.Rounded.FileOpen,
                style = PillStyle.Tonal,
                height = 42.dp,
                modifier = Modifier.weight(1f),
            )
            PillButton(
                text = "Añadir filtro",
                onClick = {
                    if (!controller.addFilter()) {
                        // sin espacio
                    } else if (!settings.enabled) {
                        controller.setEnabled(true)
                    }
                },
                icon = Icons.Rounded.Add,
                height = 42.dp,
                enabled = settings.filters.size < EQ_FILTER_MAX,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Hasta $EQ_FILTER_MAX filtros. El archivo AutoEQ debe ser un ParametricEQ.txt con líneas Preamp y Filter.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.weight(1f),
            )
            if (settings.filters.isNotEmpty()) {
                SurcoChip(
                    text = "Vaciar",
                    selected = false,
                    onClick = {
                        controller.clearFilters()
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (settings.filters.isEmpty()) {
            EqCard {
                Text(
                    text = "No hay filtros paramétricos. Añade uno para ajustar una frecuencia concreta con su ganancia y su factor Q, o importa un perfil de AutoEQ para tus auriculares.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Un filtro de campana sube o baja una zona estrecha; los shelf de graves y agudos inclinan todo lo que queda por debajo o por encima de su frecuencia.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                settings.filters.forEachIndexed { index, filter ->
                    FilterCard(
                        index = index,
                        filter = filter,
                        onChange = { controller.updateFilter(index, it) },
                        onRemove = { controller.removeFilter(index) },
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        EqCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Preamplificador", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text("Compartido con el modo gráfico.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Text(formatDb(settings.preampDb), style = MaterialTheme.typography.titleMedium, color = CopperBright, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = settings.preampDb,
                onValueChange = { controller.setPreamp(it) },
                valueRange = EQ_PREAMP_MIN_DB..EQ_PREAMP_MAX_DB,
                colors = SliderDefaults.colors(thumbColor = Copper, activeTrackColor = Copper, inactiveTrackColor = Surface3),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun FilterCard(
    index: Int,
    filter: EqFilter,
    onChange: (EqFilter) -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Surface1)
            .border(1.dp, Outline.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Filtro ${index + 1}", style = MaterialTheme.typography.labelLarge, color = Copper, modifier = Modifier.weight(1f))
            Text(formatDb(filter.gainDb), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            SurcoIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Quitar filtro ${index + 1}",
                onClick = onRemove,
                tint = TextSecondary,
                size = 34.dp,
                iconSize = 18.dp,
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
            items(EqFilterType.entries) { type ->
                SurcoChip(
                    text = type.label,
                    selected = filter.type == type,
                    onClick = { onChange(filter.copy(type = type)) },
                )
            }
        }
        Text("Frecuencia · ${formatFreq(filter.freqHz)}", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        val freqT = (log10(filter.freqHz.toDouble() / EQ_FREQ_MIN) / log10(EQ_FREQ_MAX.toDouble() / EQ_FREQ_MIN)).toFloat().coerceIn(0f, 1f)
        Slider(
            value = freqT,
            onValueChange = { t ->
                val raw = EQ_FREQ_MIN * (EQ_FREQ_MAX / EQ_FREQ_MIN).toDouble().pow(t.coerceIn(0f, 1f).toDouble())
                val snapped = if (raw >= 1000.0) (raw / 10.0).toInt() * 10f else (raw / 1.0).toInt().toFloat()
                onChange(filter.copy(freqHz = snapped.coerceIn(EQ_FREQ_MIN, EQ_FREQ_MAX)))
            },
            colors = SliderDefaults.colors(thumbColor = Copper, activeTrackColor = Copper, inactiveTrackColor = Surface3),
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Ganancia · ${formatDb(filter.gainDb)}", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Slider(
            value = filter.gainDb.coerceIn(-EQ_FILTER_GAIN_MAX, EQ_FILTER_GAIN_MAX),
            onValueChange = { onChange(filter.copy(gainDb = (it * 2f).let { v -> Math.round(v) / 2f })) },
            valueRange = -EQ_FILTER_GAIN_MAX..EQ_FILTER_GAIN_MAX,
            colors = SliderDefaults.colors(thumbColor = Copper, activeTrackColor = Copper, inactiveTrackColor = Surface3),
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Factor Q · ${formatQ(filter.q)}", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        val qT = (log10(filter.q.toDouble() / EQ_Q_MIN) / log10(EQ_Q_MAX.toDouble() / EQ_Q_MIN)).toFloat().coerceIn(0f, 1f)
        Slider(
            value = qT,
            onValueChange = { t ->
                val raw = EQ_Q_MIN * (EQ_Q_MAX / EQ_Q_MIN).toDouble().pow(t.coerceIn(0f, 1f).toDouble())
                onChange(filter.copy(q = ((raw * 100.0).toInt() / 100.0).toFloat().coerceIn(EQ_Q_MIN, EQ_Q_MAX)))
            },
            colors = SliderDefaults.colors(thumbColor = Copper, activeTrackColor = Copper, inactiveTrackColor = Surface3),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---------------------------------------------------------------------------
// Pestaña ReplayGain
// ---------------------------------------------------------------------------

@Composable
private fun ReplayGainTab(
    mode: ReplayGainMode,
    preampDb: Float,
    fallbackDb: Float,
    preventClipping: Boolean,
    appliedSummary: String?,
    onMode: (ReplayGainMode) -> Unit,
    onPreamp: (Float) -> Unit,
    onFallback: (Float) -> Unit,
    onPreventClipping: (Boolean) -> Unit,
) {
    Column {
        Text(
            text = "ReplayGain iguala el volumen entre pistas usando las etiquetas del archivo. Surco lee las etiquetas REPLAYGAIN_* del FLAC y aplica la ganancia antes del ecualizador.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReplayGainMode.entries.forEach { option ->
                SurcoChip(
                    text = option.label,
                    selected = mode == option,
                    onClick = { onMode(option) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        EqCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Preamp", style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                Text(formatGainDb(preampDb), style = MaterialTheme.typography.titleMedium, color = CopperBright, fontWeight = FontWeight.Bold)
            }
            Text("Se suma a la ganancia de cada pista. Úsalo si tu música suena más baja o más alta que otras apps.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Slider(
                value = preampDb,
                onValueChange = onPreamp,
                valueRange = -12f..12f,
                enabled = mode != ReplayGainMode.OFF,
                colors = SliderDefaults.colors(thumbColor = Copper, activeTrackColor = Copper, inactiveTrackColor = Surface3),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(12.dp))
        EqCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Ganancia de respaldo", style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                Text(formatGainDb(fallbackDb), style = MaterialTheme.typography.titleMedium, color = CopperBright, fontWeight = FontWeight.Bold)
            }
            Text("Se aplica a las pistas que no traen ninguna etiqueta ReplayGain.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Slider(
                value = fallbackDb,
                onValueChange = onFallback,
                valueRange = -12f..12f,
                enabled = mode != ReplayGainMode.OFF,
                colors = SliderDefaults.colors(thumbColor = Copper, activeTrackColor = Copper, inactiveTrackColor = Surface3),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(12.dp))
        EqCard {
            ToggleRow(
                title = "Evitar saturación",
                subtitle = "Si la etiqueta incluye el pico de la pista, la ganancia se recorta para que ninguna muestra supere el fondo de escala.",
                checked = preventClipping,
                onChange = onPreventClipping,
            )
        }
        Spacer(Modifier.height(12.dp))
        EqCard {
            Text("Ahora mismo", style = MaterialTheme.typography.labelLarge, color = Copper)
            Spacer(Modifier.height(4.dp))
            if (mode == ReplayGainMode.OFF) {
                Text("ReplayGain desactivado: las pistas suenan con su volumen original.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            } else if (appliedSummary == null) {
                Text("No hay ninguna pista sonando. Al reproducir una pista verás aquí la ganancia real que se está aplicando.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            } else {
                Text(appliedSummary, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "En modo «Por pista» cada canción suena al mismo nivel percibido. En modo «Por álbum» se usa la ganancia del álbum para conservar el contraste de volumen entre sus pistas; si una pista no tiene etiqueta de álbum, se usa la de pista.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.padding(horizontal = 22.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// Pestaña Efectos
// ---------------------------------------------------------------------------

@Composable
private fun FxTab(
    crossfeed: Boolean,
    crossfeedLevel: Float,
    mono: Boolean,
    balance: Float,
    onCrossfeed: (Boolean) -> Unit,
    onCrossfeedLevel: (Float) -> Unit,
    onMono: (Boolean) -> Unit,
    onBalance: (Float) -> Unit,
) {
    Column {
        EqCard {
            ToggleRow(
                title = "Crossfeed",
                subtitle = "Mezcla un poco el canal izquierdo en el derecho (y al revés) con un retardo mínimo y un filtro de graves. En auriculares acerca la imagen al centro y cansa menos en escuchas largas.",
                checked = crossfeed,
                onChange = onCrossfeed,
            )
            Text("Nivel · ${(crossfeedLevel * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = if (crossfeed) TextSecondary else TextMuted)
            Slider(
                value = crossfeedLevel,
                onValueChange = onCrossfeedLevel,
                valueRange = 0f..1f,
                enabled = crossfeed,
                colors = SliderDefaults.colors(thumbColor = Copper, activeTrackColor = Copper, inactiveTrackColor = Surface3),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(12.dp))
        EqCard {
            ToggleRow(
                title = "Mono",
                subtitle = "Suma izquierda y derecha en un solo canal central, igual en ambos oídos. Útil con un solo auricular o altavoz.",
                checked = mono,
                onChange = onMono,
            )
        }
        Spacer(Modifier.height(12.dp))
        EqCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Balance", style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                Text(
                    text = when {
                        abs(balance) < 0.01f -> "Centro"
                        balance < 0f -> "Izquierda ${(-balance * 100).toInt()}%"
                        else -> "Derecha ${(balance * 100).toInt()}%"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = CopperBright,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text("Desplaza el volumen hacia un oído. El centro no altera la señal.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Slider(
                value = balance,
                onValueChange = onBalance,
                valueRange = -1f..1f,
                colors = SliderDefaults.colors(thumbColor = Copper, activeTrackColor = Copper, inactiveTrackColor = Surface3),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth()) {
                Text("Izquierda", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Spacer(Modifier.weight(1f))
                Text("Centro", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Spacer(Modifier.weight(1f))
                Text("Derecha", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            if (abs(balance) >= 0.01f) {
                Spacer(Modifier.height(8.dp))
                SurcoChip(text = "Centrar", selected = false, onClick = { onBalance(0f) })
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "El crossfeed y el balance se calculan en el mismo procesador que el ecualizador, después del ReplayGain. El limitador suave de la cadena evita saturación cuando se acumulan ganancias.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.padding(horizontal = 22.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// Pestaña Salida
// ---------------------------------------------------------------------------

@Composable
private fun OutputTab(
    perOutput: Boolean,
    activeKey: String?,
    onPerOutput: (Boolean) -> Unit,
    onResetActive: () -> Unit,
    onOpenAudioOutput: () -> Unit,
) {
    Column {
        EqCard {
            ToggleRow(
                title = "Perfil independiente por salida",
                subtitle = "Guarda un ecualizador y unos efectos distintos para cada dispositivo de audio: auriculares, DAC USB, Bluetooth, altavoces…",
                checked = perOutput,
                onChange = onPerOutput,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Headphones, contentDescription = null, tint = Copper, modifier = Modifier.width(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Salida activa", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                    Text(
                        text = activeKey?.replace(':', '·') ?: "Salida del sistema",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (perOutput) {
                    "Al cambiar de dispositivo, Surco cambia automáticamente al perfil guardado de esa salida. Si es la primera vez que la usas, empieza en plano."
                } else {
                    "Desactivado: hay un único ecualizador para todas las salidas. Si lo activas ahora, la salida actual conserva su ajuste y las demás empezarán en plano."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PillButton(
                text = "Cambiar salida de audio",
                onClick = onOpenAudioOutput,
                icon = Icons.Rounded.Headphones,
                modifier = Modifier.fillMaxWidth(),
            )
            PillButton(
                text = "Dejar plano el perfil de esta salida",
                onClick = onResetActive,
                icon = Icons.Rounded.Refresh,
                style = PillStyle.Tonal,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "El perfil de cada salida incluye el modo gráfico o paramétrico, los presets, el preamp y los filtros. ReplayGain, crossfeed, mono y balance son globales para todas las salidas.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.padding(horizontal = 22.dp),
        )
    }
}
