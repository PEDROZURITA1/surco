package com.pedro.surco.playback

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class EqBand(val freqHz: Int, val label: String)

data class EqPreset(
    val id: String,
    val name: String,
    val gainsDb: List<Float>,
    val preampDb: Float = 0f,
)

enum class EqFilterType(val label: String) {
    PEAKING("Campana"),
    LOW_SHELF("Shelf de graves"),
    HIGH_SHELF("Shelf de agudos"),
}

data class EqFilter(
    val type: EqFilterType = EqFilterType.PEAKING,
    val freqHz: Float = 1000f,
    val q: Float = 1f,
    val gainDb: Float = 0f,
)

data class EqSettings(
    val enabled: Boolean = false,
    val preampDb: Float = 0f,
    val gainsDb: List<Float> = List(BANDS.size) { 0f },
    val presetId: String = PRESET_FLAT,
    val useParametric: Boolean = false,
    val filters: List<EqFilter> = emptyList(),
    val revision: Long = 0L,
) {
    /** Filtros que el DSP debe aplicar según el modo activo (gráfico o paramétrico). */
    fun activeFilters(): List<EqFilter> =
        if (useParametric) {
            filters.filter { abs(it.gainDb) >= 0.01f }
        } else {
            BANDS.mapIndexed { index, band ->
                EqFilter(EqFilterType.PEAKING, band.freqHz.toFloat(), EQ_Q.toFloat(), gainsDb.getOrElse(index) { 0f })
            }.filter { abs(it.gainDb) >= 0.01f }
        }
}

val BANDS: List<EqBand> = listOf(
    EqBand(31, "31"),
    EqBand(62, "62"),
    EqBand(125, "125"),
    EqBand(250, "250"),
    EqBand(500, "500"),
    EqBand(1000, "1k"),
    EqBand(2000, "2k"),
    EqBand(4000, "4k"),
    EqBand(8000, "8k"),
    EqBand(16000, "16k"),
)

const val EQ_Q = 1.41
const val EQ_MIN_DB = -12f
const val EQ_MAX_DB = 12f
const val EQ_PREAMP_MIN_DB = -12f
const val EQ_PREAMP_MAX_DB = 6f
const val PRESET_FLAT = "flat"
const val PRESET_CUSTOM = "custom"

const val EQ_FILTER_MAX = 16
const val EQ_FREQ_MIN = 20f
const val EQ_FREQ_MAX = 20000f
const val EQ_Q_MIN = 0.1f
const val EQ_Q_MAX = 12f
const val EQ_FILTER_GAIN_MAX = 12f

val EQ_PRESETS: List<EqPreset> = listOf(
    EqPreset(PRESET_FLAT, "Plano", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), 0f),
    EqPreset("rock", "Rock", listOf(4.5f, 3.5f, 2.0f, 0f, -1.5f, -1.0f, 1.5f, 3.0f, 4.0f, 4.5f), -2.5f),
    EqPreset("pop", "Pop", listOf(-1.0f, 1.5f, 3.5f, 4.5f, 3.0f, 0.5f, -1.0f, -1.0f, 1.5f, 2.5f), -1.5f),
    EqPreset("jazz", "Jazz", listOf(3.5f, 2.5f, 1.0f, 1.5f, -1.5f, -1.5f, 0f, 1.5f, 2.5f, 3.0f), -1.0f),
    EqPreset("classical", "Clásica", listOf(3.0f, 2.0f, 1.0f, 0f, -1.0f, -1.0f, 0f, 1.5f, 2.5f, 3.5f), -1.0f),
    EqPreset("electronic", "Electrónica", listOf(5.0f, 4.0f, 1.5f, -1.0f, -2.0f, 1.0f, 1.5f, 3.0f, 4.5f, 5.0f), -2.0f),
    EqPreset("vocal", "Vocal", listOf(-2.0f, -1.0f, 0f, 2.0f, 3.5f, 4.0f, 3.0f, 1.5f, 0f, -1.0f), -1.0f),
    EqPreset("bass", "Graves+", listOf(6.0f, 5.0f, 4.0f, 2.0f, 0f, 0f, 0f, 0f, 0f, 0f), -2.0f),
    EqPreset("treble", "Agudos+", listOf(0f, 0f, 0f, 0f, 0f, 1.0f, 2.5f, 4.0f, 5.0f, 6.0f), -2.0f),
    EqPreset("warm", "Cálido", listOf(2.5f, 2.0f, 1.5f, 1.0f, 0.5f, 0f, -0.5f, -1.5f, -2.5f, -3.0f), 0f),
)

/** Coeficientes normalizados de un biquad; [a1] y [a2] ya están divididos entre a0. */
data class BiquadCoefficients(
    val b0: Double,
    val b1: Double,
    val b2: Double,
    val a1: Double,
    val a2: Double,
) {
    fun magnitudeDb(freqHz: Double, sampleRate: Double): Double {
        if (sampleRate <= 0.0 || freqHz <= 0.0) return 0.0
        val w = 2.0 * PI * freqHz / sampleRate
        val cos1 = cos(w)
        val sin1 = sin(w)
        val cos2 = cos(2.0 * w)
        val sin2 = sin(2.0 * w)
        val numRe = b0 + b1 * cos1 + b2 * cos2
        val numIm = -(b1 * sin1 + b2 * sin2)
        val denRe = 1.0 + a1 * cos1 + a2 * cos2
        val denIm = -(a1 * sin1 + a2 * sin2)
        val numMag = sqrt(numRe * numRe + numIm * numIm)
        val denMag = sqrt(denRe * denRe + denIm * denIm).coerceAtLeast(1e-12)
        return 20.0 * log10((numMag / denMag).coerceAtLeast(1e-9))
    }
}

/** Diseño de filtros RBJ: campana (peaking) y shelves de primer/segundo orden con Q. */
object BiquadDesign {
    fun design(type: EqFilterType, sampleRate: Double, freqHz: Double, q: Double, gainDb: Double): BiquadCoefficients? {
        if (sampleRate <= 0.0 || abs(gainDb) < 0.01 || freqHz <= 0.0 || freqHz > sampleRate * 0.45) return null
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz / sampleRate
        val cosW = cos(w0)
        val sinW = sin(w0)
        val alpha = sinW / (2.0 * q.coerceAtLeast(0.05))
        return when (type) {
            EqFilterType.PEAKING -> {
                val a0 = 1.0 + alpha / a
                BiquadCoefficients(
                    b0 = (1.0 + alpha * a) / a0,
                    b1 = (-2.0 * cosW) / a0,
                    b2 = (1.0 - alpha * a) / a0,
                    a1 = (-2.0 * cosW) / a0,
                    a2 = (1.0 - alpha / a) / a0,
                )
            }
            EqFilterType.LOW_SHELF -> {
                val sq = 2.0 * sqrt(a) * alpha
                val a0 = (a + 1.0) + (a - 1.0) * cosW + sq
                BiquadCoefficients(
                    b0 = a * ((a + 1.0) - (a - 1.0) * cosW + sq) / a0,
                    b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW) / a0,
                    b2 = a * ((a + 1.0) - (a - 1.0) * cosW - sq) / a0,
                    a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW) / a0,
                    a2 = ((a + 1.0) + (a - 1.0) * cosW - sq) / a0,
                )
            }
            EqFilterType.HIGH_SHELF -> {
                val sq = 2.0 * sqrt(a) * alpha
                val a0 = (a + 1.0) - (a - 1.0) * cosW + sq
                BiquadCoefficients(
                    b0 = a * ((a + 1.0) + (a - 1.0) * cosW + sq) / a0,
                    b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW) / a0,
                    b2 = a * ((a + 1.0) + (a - 1.0) * cosW - sq) / a0,
                    a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW) / a0,
                    a2 = ((a + 1.0) - (a - 1.0) * cosW - sq) / a0,
                )
            }
        }
    }
}

object EqResponse {
    /** Respuesta total (preamp incluido) de los filtros activos a [freqHz]. */
    fun totalDb(settings: EqSettings, freqHz: Double, sampleRate: Double = 48000.0): Double {
        var total = settings.preampDb.toDouble()
        for (filter in settings.activeFilters()) {
            val coeff = BiquadDesign.design(filter.type, sampleRate, filter.freqHz.toDouble(), filter.q.toDouble(), filter.gainDb.toDouble())
                ?: continue
            total += coeff.magnitudeDb(freqHz, sampleRate)
        }
        return total
    }
}

data class AutoEqResult(
    val preampDb: Float? = null,
    val filters: List<EqFilter> = emptyList(),
    val ignoredFilters: Int = 0,
)

/** Lector de archivos ParametricEQ.txt de AutoEQ (Preamp + Filter N: ON PK/LSC/HSC Fc … Gain … Q …). */
object AutoEqParser {
    private val preampRegex = Regex("^preamp\\s*:\\s*([+-]?\\d+(?:[.,]\\d+)?)\\s*db", RegexOption.IGNORE_CASE)
    private val filterRegex = Regex("^filter\\s+\\d+\\s*:\\s*(on|off)\\s+([a-z_]+)(.*)$", RegexOption.IGNORE_CASE)
    private val fcRegex = Regex("fc\\s+([+-]?\\d+(?:[.,]\\d+)?)\\s*hz", RegexOption.IGNORE_CASE)
    private val gainRegex = Regex("gain\\s+([+-]?\\d+(?:[.,]\\d+)?)\\s*db", RegexOption.IGNORE_CASE)
    private val qRegex = Regex("q\\s+([+-]?\\d+(?:[.,]\\d+)?)", RegexOption.IGNORE_CASE)

    fun parse(text: String): AutoEqResult {
        var preamp: Float? = null
        val filters = mutableListOf<EqFilter>()
        var ignored = 0
        for (rawLine in text.replace("\uFEFF", "").lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val preampMatch = preampRegex.find(line)
            if (preampMatch != null) {
                preamp = parseNum(preampMatch.groupValues[1])?.coerceIn(EQ_PREAMP_MIN_DB, EQ_PREAMP_MAX_DB)
                continue
            }
            val match = filterRegex.find(line) ?: continue
            val enabled = match.groupValues[1].equals("on", ignoreCase = true)
            val type = when (match.groupValues[2].uppercase().replace(" ", "_")) {
                "PK", "PEAK", "PEAKING", "PEQ" -> EqFilterType.PEAKING
                "LS", "LSC", "LOWSHELF", "LOW_SHELF", "LSQ" -> EqFilterType.LOW_SHELF
                "HS", "HSC", "HIGHSHELF", "HIGH_SHELF", "HSQ" -> EqFilterType.HIGH_SHELF
                else -> null
            }
            if (!enabled || type == null) {
                ignored++
                continue
            }
            val rest = match.groupValues[3]
            val fc = fcRegex.find(rest)?.groupValues?.get(1)?.let(::parseNum)
            val gain = gainRegex.find(rest)?.groupValues?.get(1)?.let(::parseNum)
            val q = qRegex.find(rest)?.groupValues?.get(1)?.let(::parseNum) ?: 0.707f
            // Una línea Filter sin Fc o Gain legibles también cuenta como ignorada.
            if (fc == null || gain == null || filters.size >= EQ_FILTER_MAX) {
                ignored++
                continue
            }
            filters += EqFilter(
                type = type,
                freqHz = fc.coerceIn(EQ_FREQ_MIN, EQ_FREQ_MAX),
                q = q.coerceIn(EQ_Q_MIN, EQ_Q_MAX),
                gainDb = gain.coerceIn(-EQ_FILTER_GAIN_MAX, EQ_FILTER_GAIN_MAX),
            )
        }
        return AutoEqResult(preampDb = preamp, filters = filters, ignoredFilters = ignored)
    }

    private fun parseNum(raw: String): Float? = raw.replace(',', '.').toFloatOrNull()
}

private data class EqBackup(
    val current: EqSettings = EqSettings(),
    val perOutput: Boolean = false,
    val activeKey: String? = null,
    val profiles: Map<String, EqSettings> = emptyMap(),
)

private fun roundHalfDb(value: Float): Float = (value * 2f).roundToInt() / 2f

/** Limita un valor finito al rango [min]..[max]; NaN o infinito pasan a [fallback]. */
internal fun Float.finiteClamped(min: Float, max: Float, fallback: Float = 0f): Float =
    if (isFinite()) coerceIn(min, max) else fallback

private fun matchPreset(gains: List<Float>, preampDb: Float): String {
    for (preset in EQ_PRESETS) {
        if (abs(preset.preampDb - preampDb) > 0.05f) continue
        var matches = true
        for (i in BANDS.indices) {
            if (abs(preset.gainsDb[i] - gains.getOrElse(i) { 0f }) > 0.05f) {
                matches = false
                break
            }
        }
        if (matches) return preset.id
    }
    return PRESET_CUSTOM
}

/**
 * Estado del ecualizador (10 bandas gráficas o paramétrico), perfiles por salida y
 * persistencia. La UI lo observa como StateFlow y el hilo de audio lee [audioSnapshot]
 * sin bloquearse.
 */
class EqualizerController(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("surco_equalizer", Context.MODE_PRIVATE)
    private val gson = Gson()

    @Volatile
    private var snapshot: EqSettings = load()

    private val _state = MutableStateFlow(snapshot)
    val state: StateFlow<EqSettings> = _state.asStateFlow()

    val audioSnapshot: EqSettings get() = snapshot

    private val _perOutput = MutableStateFlow(prefs.getBoolean(KEY_PER_OUTPUT, false))
    val perOutput: StateFlow<Boolean> = _perOutput.asStateFlow()

    private val _activeOutputKey = MutableStateFlow(prefs.getString(KEY_ACTIVE_OUTPUT, null))
    val activeOutputKey: StateFlow<String?> = _activeOutputKey.asStateFlow()

    private val profiles = LinkedHashMap<String, EqSettings>()
    private var activeKey: String? = prefs.getString(KEY_ACTIVE_OUTPUT, null)

    init {
        loadProfiles()
    }

    val activePresetName: String
        get() = if (snapshot.useParametric) "Paramétrico (${snapshot.filters.size} filtros)" else presetName(snapshot.presetId)

    @Synchronized
    private fun update(newSettings: EqSettings) {
        val next = newSettings.copy(revision = snapshot.revision + 1)
        snapshot = next
        _state.value = next
        persist(next)
        if (_perOutput.value) {
            activeKey?.let { key ->
                profiles[key] = next.copy(revision = 0L)
                persistProfilesLocked()
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        if (snapshot.enabled == enabled) return
        update(snapshot.copy(enabled = enabled))
    }

    fun selectPreset(presetId: String) {
        if (presetId == PRESET_CUSTOM) return
        val preset = EQ_PRESETS.firstOrNull { it.id == presetId } ?: return
        update(
            snapshot.copy(
                gainsDb = preset.gainsDb.toList(),
                preampDb = preset.preampDb,
                presetId = preset.id,
                useParametric = false,
            )
        )
    }

    fun setBandGain(index: Int, gainDb: Float) {
        if (index !in BANDS.indices) return
        val rounded = roundHalfDb(gainDb).coerceIn(EQ_MIN_DB, EQ_MAX_DB)
        if (snapshot.gainsDb.getOrElse(index) { 0f } == rounded && !snapshot.useParametric) return
        val gains = snapshot.gainsDb.toMutableList().also { list ->
            while (list.size < BANDS.size) list.add(0f)
        }
        gains[index] = rounded
        update(snapshot.copy(gainsDb = gains, presetId = matchPreset(gains, snapshot.preampDb), useParametric = false))
    }

    fun setPreamp(preampDb: Float) {
        val rounded = roundHalfDb(preampDb).coerceIn(EQ_PREAMP_MIN_DB, EQ_PREAMP_MAX_DB)
        if (snapshot.preampDb == rounded) return
        val nextPreset = if (snapshot.useParametric) snapshot.presetId else matchPreset(snapshot.gainsDb, rounded)
        update(snapshot.copy(preampDb = rounded, presetId = nextPreset))
    }

    fun resetToFlat() {
        val preset = EQ_PRESETS.first()
        update(
            snapshot.copy(
                gainsDb = preset.gainsDb.toList(),
                preampDb = preset.preampDb,
                presetId = preset.id,
                useParametric = false,
                filters = emptyList(),
            )
        )
    }

    // ---------------------------------------------------------------------
    // Ecualizador paramétrico
    // ---------------------------------------------------------------------

    fun setUseParametric(useParametric: Boolean) {
        if (snapshot.useParametric == useParametric) return
        update(snapshot.copy(useParametric = useParametric))
    }

    fun addFilter(filter: EqFilter = defaultFilterFor(snapshot.filters)): Boolean {
        if (snapshot.filters.size >= EQ_FILTER_MAX) return false
        update(snapshot.copy(filters = snapshot.filters + filter, useParametric = true))
        return true
    }

    fun updateFilter(index: Int, filter: EqFilter) {
        if (index !in snapshot.filters.indices) return
        val clean = filter.copy(
            freqHz = filter.freqHz.finiteClamped(EQ_FREQ_MIN, EQ_FREQ_MAX, 1000f),
            q = filter.q.finiteClamped(EQ_Q_MIN, EQ_Q_MAX, 1f),
            gainDb = filter.gainDb.finiteClamped(-EQ_FILTER_GAIN_MAX, EQ_FILTER_GAIN_MAX),
        )
        if (snapshot.filters[index] == clean) return
        val filters = snapshot.filters.toMutableList()
        filters[index] = clean
        update(snapshot.copy(filters = filters, useParametric = true))
    }

    fun removeFilter(index: Int) {
        if (index !in snapshot.filters.indices) return
        val filters = snapshot.filters.toMutableList()
        filters.removeAt(index)
        update(snapshot.copy(filters = filters))
    }

    fun clearFilters() {
        if (snapshot.filters.isEmpty()) return
        update(snapshot.copy(filters = emptyList()))
    }

    /** Sustituye la lista de filtros por la de un archivo AutoEQ y adopta su preamp. */
    fun applyAutoEq(result: AutoEqResult) {
        val filters = result.filters.take(EQ_FILTER_MAX).map {
            it.copy(
                freqHz = it.freqHz.coerceIn(EQ_FREQ_MIN, EQ_FREQ_MAX),
                q = it.q.coerceIn(EQ_Q_MIN, EQ_Q_MAX),
                gainDb = it.gainDb.coerceIn(-EQ_FILTER_GAIN_MAX, EQ_FILTER_GAIN_MAX),
            )
        }
        update(
            snapshot.copy(
                filters = filters,
                preampDb = (result.preampDb ?: snapshot.preampDb).coerceIn(EQ_PREAMP_MIN_DB, EQ_PREAMP_MAX_DB),
                useParametric = true,
            )
        )
    }

    // ---------------------------------------------------------------------
    // Perfiles por salida
    // ---------------------------------------------------------------------

    /** La llama el servicio cuando cambia la salida activa (clave tipo:nombre del dispositivo). */
    @Synchronized
    fun setActiveOutput(key: String?) {
        if (key == activeKey) return
        val previousKey = activeKey
        activeKey = key
        _activeOutputKey.value = key
        prefs.edit().putString(KEY_ACTIVE_OUTPUT, key).apply()
        if (!_perOutput.value) return
        if (previousKey != null) profiles[previousKey] = snapshot.copy(revision = 0L)
        val stored = key?.let { profiles[it] }
        val next = (stored ?: EqSettings()).copy(revision = snapshot.revision + 1)
        snapshot = next
        _state.value = next
        persist(next)
        persistProfilesLocked()
    }

    @Synchronized
    fun setPerOutput(enabled: Boolean) {
        if (_perOutput.value == enabled) return
        _perOutput.value = enabled
        prefs.edit().putBoolean(KEY_PER_OUTPUT, enabled).apply()
        if (enabled) {
            activeKey?.let { profiles[it] = snapshot.copy(revision = 0L) }
            persistProfilesLocked()
        }
    }

    /** Deja el ecualizador plano para la salida activa sin tocar las demás. */
    fun resetActiveProfile() {
        val flat = EQ_PRESETS.first()
        update(
            snapshot.copy(
                preampDb = flat.preampDb,
                gainsDb = flat.gainsDb.toList(),
                presetId = flat.id,
                useParametric = false,
                filters = emptyList(),
            )
        )
    }

    // ---------------------------------------------------------------------
    // Copia de seguridad
    // ---------------------------------------------------------------------

    @Synchronized
    fun exportState(): String {
        if (_perOutput.value) {
            activeKey?.let { profiles[it] = snapshot.copy(revision = 0L) }
        }
        return gson.toJson(
            EqBackup(
                current = snapshot.copy(revision = 0L),
                perOutput = _perOutput.value,
                activeKey = activeKey,
                profiles = LinkedHashMap(profiles),
            )
        )
    }

    /** Fase de validación de la restauración: parsea y saneea sin tocar el estado actual. */
    @Synchronized
    fun canImportState(json: String): Boolean = runCatching {
        val backup = gson.fromJson(json, EqBackup::class.java) ?: return false
        sanitize(backup.current)
        backup.profiles?.values?.forEach { sanitize(it) }
        true
    }.getOrDefault(false)

    @Synchronized
    fun importState(json: String): Boolean {
        val backup = runCatching { gson.fromJson(json, EqBackup::class.java) }.getOrNull() ?: return false
        return runCatching {
            // Gson no llama al constructor: un JSON incompleto puede dejar campos nulos o con NaN.
            val rawCurrent: EqSettings? = backup.current
            val current = sanitize(rawCurrent)
            val restoredProfiles = LinkedHashMap<String, EqSettings>()
            val rawProfiles: Map<String, EqSettings?>? = backup.profiles
            rawProfiles?.forEach { (rawKey, rawValue) ->
                val key: String? = rawKey
                if (!key.isNullOrBlank()) restoredProfiles[key] = sanitize(rawValue)
            }
            val perOutput = backup.perOutput
            val storedActive: String? = backup.activeKey
            profiles.clear()
            profiles.putAll(restoredProfiles)
            _perOutput.value = perOutput
            activeKey = storedActive?.takeIf { it.isNotBlank() }
            _activeOutputKey.value = activeKey
            val next = current.copy(revision = snapshot.revision + 1)
            snapshot = next
            _state.value = next
            persist(next)
            prefs.edit()
                .putBoolean(KEY_PER_OUTPUT, perOutput)
                .putString(KEY_ACTIVE_OUTPUT, activeKey)
                .apply()
            persistProfilesLocked()
            true
        }.getOrDefault(false)
    }

    private fun sanitize(raw: EqSettings?): EqSettings {
        if (raw == null) return EqSettings()
        val gains: List<Float>? = raw.gainsDb
        val cleanGains = if (gains?.size == BANDS.size) {
            gains.map { it.finiteClamped(EQ_MIN_DB, EQ_MAX_DB) }
        } else {
            List(BANDS.size) { 0f }
        }
        val rawFilters: List<EqFilter?>? = raw.filters
        val cleanFilters = rawFilters.orEmpty().take(EQ_FILTER_MAX).map { rawFilter ->
            if (rawFilter == null) {
                EqFilter()
            } else {
                val type: EqFilterType? = rawFilter.type
                EqFilter(
                    type = type ?: EqFilterType.PEAKING,
                    freqHz = rawFilter.freqHz.finiteClamped(EQ_FREQ_MIN, EQ_FREQ_MAX, 1000f),
                    q = rawFilter.q.finiteClamped(EQ_Q_MIN, EQ_Q_MAX, 1f),
                    gainDb = rawFilter.gainDb.finiteClamped(-EQ_FILTER_GAIN_MAX, EQ_FILTER_GAIN_MAX),
                )
            }
        }
        val rawPreset: String? = raw.presetId
        return EqSettings(
            enabled = raw.enabled,
            preampDb = raw.preampDb.finiteClamped(EQ_PREAMP_MIN_DB, EQ_PREAMP_MAX_DB),
            gainsDb = cleanGains,
            presetId = rawPreset?.takeIf { it.isNotBlank() } ?: PRESET_FLAT,
            useParametric = raw.useParametric,
            filters = cleanFilters,
            revision = 0L,
        )
    }

    // ---------------------------------------------------------------------
    // Persistencia
    // ---------------------------------------------------------------------

    private fun load(): EqSettings {
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val preamp = prefs.getFloat(KEY_PREAMP, 0f).finiteClamped(EQ_PREAMP_MIN_DB, EQ_PREAMP_MAX_DB)
        val rawGains = prefs.getString(KEY_GAINS, null)
        val gains = if (rawGains.isNullOrBlank()) {
            List(BANDS.size) { 0f }
        } else {
            val parsed = rawGains.split(',').mapNotNull { it.trim().toFloatOrNull()?.takeIf { v -> v.isFinite() } }
            if (parsed.size == BANDS.size) parsed.map { it.coerceIn(EQ_MIN_DB, EQ_MAX_DB) }
            else List(BANDS.size) { 0f }
        }
        val storedPreset = prefs.getString(KEY_PRESET, PRESET_FLAT) ?: PRESET_FLAT
        val presetId = if (storedPreset == PRESET_CUSTOM) PRESET_CUSTOM else matchPreset(gains, preamp)
        val rawFilters = prefs.getString(KEY_FILTERS, null)
        val filters = if (rawFilters.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching {
                val type = object : TypeToken<List<EqFilter>>() {}.type
                gson.fromJson<List<EqFilter>>(rawFilters, type)?.take(EQ_FILTER_MAX).orEmpty()
            }.getOrDefault(emptyList())
        }
        val useParametric = prefs.getBoolean(KEY_USE_PARAMETRIC, false)
        return sanitize(
            EqSettings(
                enabled = enabled,
                preampDb = preamp,
                gainsDb = gains,
                presetId = presetId,
                useParametric = useParametric,
                filters = filters,
                revision = 0L,
            )
        )
    }

    private fun persist(settings: EqSettings) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, settings.enabled)
            .putFloat(KEY_PREAMP, settings.preampDb)
            .putString(KEY_GAINS, settings.gainsDb.joinToString(","))
            .putString(KEY_PRESET, settings.presetId)
            .putBoolean(KEY_USE_PARAMETRIC, settings.useParametric)
            .putString(KEY_FILTERS, gson.toJson(settings.filters))
            .apply()
    }

    private fun loadProfiles() {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return
        runCatching {
            val type = object : TypeToken<Map<String, EqSettings>>() {}.type
            val map: Map<String, EqSettings?>? = gson.fromJson(raw, type)
            map?.forEach { (rawKey, value) ->
                val key: String? = rawKey
                if (!key.isNullOrBlank()) profiles[key] = sanitize(value)
            }
        }
    }

    private fun persistProfilesLocked() {
        prefs.edit().putString(KEY_PROFILES, gson.toJson(LinkedHashMap(profiles))).apply()
    }

    companion object {
        private const val KEY_ENABLED = "enabled"
        private const val KEY_PREAMP = "preamp_db"
        private const val KEY_GAINS = "gains_db"
        private const val KEY_PRESET = "preset_id"
        private const val KEY_USE_PARAMETRIC = "use_parametric"
        private const val KEY_FILTERS = "parametric_filters"
        private const val KEY_PER_OUTPUT = "per_output"
        private const val KEY_PROFILES = "output_profiles"
        private const val KEY_ACTIVE_OUTPUT = "active_output_key"

        fun presetName(presetId: String): String =
            if (presetId == PRESET_CUSTOM) "Personalizado"
            else EQ_PRESETS.firstOrNull { it.id == presetId }?.name ?: "Plano"

        fun defaultFilterFor(existing: List<EqFilter>): EqFilter = EqFilter(
            type = EqFilterType.PEAKING,
            freqHz = 1000f,
            q = 1.0f,
            gainDb = 0f,
        )
    }
}
