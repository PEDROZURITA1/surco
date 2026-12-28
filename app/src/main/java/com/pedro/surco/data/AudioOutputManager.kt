package com.pedro.surco.data

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

enum class OutputKind(val label: String) {
    USB("DAC USB"),
    WIRED("Auriculares con cable"),
    BLUETOOTH("Bluetooth"),
    HDMI("HDMI"),
    LINE("Línea"),
    SPEAKER("Altavoz del teléfono"),
    OTHER("Salida de audio"),
}

data class AudioOutputDevice(
    val id: Int,
    val name: String,
    val kind: OutputKind,
    val isUsb: Boolean,
    val capabilities: String,
)

class AudioOutputManager(context: Context) {

    private val audioManager = context.applicationContext.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val mainExecutor = context.applicationContext.mainExecutor

    private val _devices = MutableStateFlow<List<AudioOutputDevice>>(emptyList())
    val devices: StateFlow<List<AudioOutputDevice>> = _devices.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()
    }

    init {
        refresh()
        runCatching { audioManager.registerAudioDeviceCallback(callback, mainHandler) }
    }

    fun refresh() {
        mainExecutor.execute {
            _devices.value = queryDevices()
            listeners.forEach { listener -> runCatching { listener() } }
        }
    }

    fun addListener(listener: () -> Unit) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun findSystemDevice(id: Int): AudioDeviceInfo? {
        if (id < 0) return null
        return runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == id }
        }.getOrNull()
    }

    private fun queryDevices(): List<AudioOutputDevice> {
        val raw = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
        val seen = HashSet<Int>()
        return raw.asSequence()
            .filter { device ->
                val kind = kindOf(device.type)
                kind != null && seen.add(device.id)
            }
            .map { device -> toOutputDevice(device) }
            .sortedWith(compareBy<AudioOutputDevice>({ kindPriority(it.kind) }, { it.name.lowercase(Locale.ROOT) }, { it.id }))
            .toList()
    }

    private fun toOutputDevice(device: AudioDeviceInfo): AudioOutputDevice {
        val kind = kindOf(device.type) ?: OutputKind.OTHER
        val product = runCatching { device.productName?.toString()?.trim() }.getOrNull()
        val hasProductName = !product.isNullOrBlank() && !product.equals("unknown", ignoreCase = true)
        val name = when {
            kind == OutputKind.SPEAKER -> OutputKind.SPEAKER.label
            kind == OutputKind.WIRED -> OutputKind.WIRED.label
            kind == OutputKind.BLUETOOTH -> OutputKind.BLUETOOTH.label
            kind == OutputKind.HDMI -> OutputKind.HDMI.label
            hasProductName -> product!!
            else -> kind.label
        }
        return AudioOutputDevice(
            id = device.id,
            name = name,
            kind = kind,
            isUsb = kind == OutputKind.USB,
            capabilities = describeCapabilities(device, kind),
        )
    }

    private fun describeCapabilities(device: AudioDeviceInfo, kind: OutputKind): String {
        val parts = mutableListOf<String>()
        val rates = runCatching { device.sampleRates.toList() }.getOrDefault(emptyList())
            .filter { it > 0 }.distinct().sorted()
        if (rates.isNotEmpty()) {
            parts.add(rates.joinToString(" / ") { formatSampleRateNumber(it) } + " kHz")
        }
        val channels = runCatching { device.channelCounts.toList() }.getOrDefault(emptyList()).filter { it > 0 }.maxOrNull()
        if (channels != null) parts.add(if (channels == 2) "estéreo" else "$channels canales")
        val encodings = runCatching { device.encodings.toList() }.getOrDefault(emptyList())
        val bits = when {
            22 in encodings || 21 in encodings -> "24/32 bits"
            AudioFormat.ENCODING_PCM_FLOAT in encodings -> "32 bits flotante"
            AudioFormat.ENCODING_PCM_16BIT in encodings -> "16 bits"
            else -> null
        }
        if (bits != null) parts.add(bits)
        if (parts.isEmpty()) return if (kind == OutputKind.USB) "Salida USB disponible" else "Salida disponible"
        return parts.joinToString(" · ")
    }

    companion object {
        fun kindOf(type: Int): OutputKind? = when (type) {
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> OutputKind.USB

            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> OutputKind.WIRED

            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER -> OutputKind.BLUETOOTH

            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_HDMI_EARC -> OutputKind.HDMI

            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_AUX_LINE,
            AudioDeviceInfo.TYPE_DOCK -> OutputKind.LINE

            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> OutputKind.SPEAKER
            else -> null
        }

        private fun kindPriority(kind: OutputKind): Int = when (kind) {
            OutputKind.USB -> 0
            OutputKind.WIRED -> 1
            OutputKind.BLUETOOTH -> 2
            OutputKind.HDMI -> 3
            OutputKind.LINE -> 4
            OutputKind.SPEAKER -> 5
            OutputKind.OTHER -> 6
        }
    }
}
