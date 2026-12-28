package com.pedro.surco.data

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.util.Log
import com.google.gson.Gson
import com.pedro.surco.download.DownloadService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLDecoder
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

data class DownloadEntry(
    val id: Long,
    val title: String,
    val status: Int,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val localUri: String?,
    val reason: Int,
    val uri: String,
    val errorMessage: String? = null,
)

sealed interface DownloadStartResult {
    data class Started(val id: Long, val fileName: String) : DownloadStartResult
    data class Error(val message: String) : DownloadStartResult
}

/**
 * Cola de descargas propia dentro de la app. No usa DownloadManager del sistema porque en
 * algunos dispositivos y emuladores falla al leer la respuesta o deja el archivo en una
 * ubicación que la biblioteca no controla.
 *
 * Cada descarga se escribe en un archivo temporal oculto dentro de Music/Surco y solo al
 * completarse recibe su nombre definitivo, de modo que el escáner nunca indexa un FLAC a medio
 * bajar. Las descargas en pausa o interrumpidas se reanudan con la cabecera HTTP Range sobre
 * ese mismo archivo temporal; si el servidor no admite rangos (responde 200), se reinicia.
 */
class DownloadRepository(context: Context) {

    private val appContext = context.applicationContext
    private val gson = Gson()
    private val entriesFile = File(appContext.filesDir, "downloads_v1.json")
    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<Long, Job>()
    private val pausedKeep = HashSet<Long>()
    private var lastId = 0L

    private val _entries = MutableStateFlow<List<DownloadEntry>>(emptyList())
    val entries: StateFlow<List<DownloadEntry>> = _entries.asStateFlow()

    init {
        loadPersisted()
        if (_entries.value.any { it.status == STATUS_PENDING }) {
            pump()
        }
    }

    // ---------------------------------------------------------------------
    // Entrada de enlaces
    // ---------------------------------------------------------------------

    fun enqueue(rawUrl: String): DownloadStartResult = enqueueAudioUrl(rawUrl)

    /**
     * Acepta un enlace de audio, un enlace a una lista .m3u/.m3u8 o el contenido de una lista
     * M3U pegado como texto (con enlaces http/https en cada línea).
     */
    fun enqueueFromInput(input: String): DownloadStartResult {
        val text = input.trim()
        if (text.isEmpty()) {
            return DownloadStartResult.Error("Pega un enlace de audio o el contenido de una lista M3U.")
        }
        val isM3uContent = text.startsWith("#EXTM3U", ignoreCase = true) ||
            text.lineSequence().any { it.trim().startsWith("#EXTINF", ignoreCase = true) }
        if (isM3uContent) {
            val entries = M3u.parse(M3u.reflowFlattened(text), baseDir = null)
            val count = enqueueM3uEntries(entries, baseUrl = null)
            return if (count > 0) {
                DownloadStartResult.Started(0L, if (count == 1) "1 pista añadida a la cola" else "$count pistas añadidas a la cola")
            } else {
                DownloadStartResult.Error("La lista M3U no tiene enlaces http(s) de audio.")
            }
        }
        val looksPlaylist = runCatching {
            val uri = Uri.parse(text)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            val path = uri.path?.lowercase(Locale.ROOT).orEmpty()
            (scheme == "http" || scheme == "https") && (path.endsWith(".m3u") || path.endsWith(".m3u8"))
        }.getOrDefault(false)
        if (looksPlaylist) return enqueuePlaylist(text)
        return enqueueAudioUrl(text)
    }

    private fun enqueuePlaylist(rawUrl: String): DownloadStartResult {
        val url = rawUrl.trim()
        scope.launch {
            val outcome = runCatching {
                val connection = openFollowingRedirects(url, null)
                try {
                    val code = connection.responseCode
                    if (code !in 200..299) throw DownloadFailure("respuesta HTTP $code")
                    val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        val builder = StringBuilder()
                        val buffer = CharArray(4096)
                        while (true) {
                            val read = reader.read(buffer)
                            if (read < 0) break
                            builder.append(buffer, 0, read)
                            if (builder.length > MAX_M3U_CHARS) throw DownloadFailure("la lista M3U es demasiado grande")
                        }
                        builder.toString()
                    }
                    val entries = M3u.parse(text, baseDir = null)
                    val count = enqueueM3uEntries(entries, baseUrl = url)
                    if (count == 0) throw DownloadFailure("no se encontraron pistas de audio en la lista")
                    count
                } finally {
                    runCatching { connection.disconnect() }
                }
            }
            outcome.onFailure { error ->
                addSyntheticFailed(url, "Lista M3U: ${friendlyError(error)}")
            }
        }
        return DownloadStartResult.Started(0L, "Leyendo la lista M3U…")
    }

    private fun enqueueM3uEntries(entries: List<M3uEntry>, baseUrl: String?): Int {
        var count = 0
        for (entry in entries) {
            val resolved = runCatching {
                val raw = entry.path.trim()
                when {
                    raw.isEmpty() -> null
                    raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) -> raw
                    !baseUrl.isNullOrBlank() -> URL(URL(baseUrl), raw).toString()
                    else -> null
                }
            }.getOrNull() ?: continue
            if (isAudioUrl(resolved)) {
                val result = enqueueAudioUrl(resolved)
                if (result is DownloadStartResult.Started) count++
            }
        }
        return count
    }

    private fun isAudioUrl(url: String): Boolean = runCatching {
        val uri = Uri.parse(url)
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        val extension = uri.lastPathSegment
            ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank() && extension in LibraryScanner.supportedExtensions
    }.getOrDefault(false)

    private fun enqueueAudioUrl(rawUrl: String): DownloadStartResult {
        val url = rawUrl.trim()
        val uri = runCatching { Uri.parse(url) }.getOrNull()
            ?: return DownloadStartResult.Error("El enlace no es válido.")
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https" || uri.host.isNullOrBlank()) {
            return DownloadStartResult.Error("Escribe un enlace completo que empiece por http:// o https://")
        }

        val rawName = uri.lastPathSegment?.let {
            runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
        }?.takeIf { it.isNotBlank() } ?: "audio.flac"

        val extension = rawName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension !in LibraryScanner.supportedExtensions) {
            return DownloadStartResult.Error("El enlace debe apuntar a un archivo de audio (.flac, .mp3, .m4a, .ogg, .opus, .wav o .aiff).")
        }

        var cleanName = rawName.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_").trim().trim('.')
        if (cleanName.isBlank()) cleanName = "audio.$extension"
        if (cleanName.length > 110) {
            val base = cleanName.substringBeforeLast('.').take(100)
            cleanName = "$base.$extension"
        }

        val id: Long
        val finalName: String
        synchronized(lock) {
            id = maxOf(lastId + 1, System.currentTimeMillis())
            lastId = id
            finalName = uniqueNameLocked(cleanName)
            val entry = DownloadEntry(
                id = id,
                title = finalName,
                status = STATUS_PENDING,
                downloadedBytes = 0L,
                totalBytes = -1L,
                localUri = null,
                reason = 0,
                uri = url,
                errorMessage = null,
            )
            val updated = listOf(entry) + _entries.value
            _entries.value = updated
            persistLocked(updated)
        }
        pump()
        notifyWorkChanged()
        return DownloadStartResult.Started(id, finalName)
    }

    private fun addSyntheticFailed(url: String, message: String) {
        synchronized(lock) {
            val id = maxOf(lastId + 1, System.currentTimeMillis())
            lastId = id
            val name = runCatching {
                Uri.parse(url).lastPathSegment?.let { URLDecoder.decode(it, "UTF-8") }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Lista M3U"
            val entry = DownloadEntry(
                id = id,
                title = name,
                status = STATUS_FAILED,
                downloadedBytes = 0L,
                totalBytes = -1L,
                localUri = null,
                reason = 0,
                uri = url,
                errorMessage = message,
            )
            val updated = listOf(entry) + _entries.value
            _entries.value = updated
            persistLocked(updated)
        }
    }

    // ---------------------------------------------------------------------
    // Control de la cola
    // ---------------------------------------------------------------------

    /** Pausa una descarga activa o en cola; conserva la parte ya descargada. */
    fun pause(id: Long) {
        var jobToCancel: Job? = null
        synchronized(lock) {
            val entry = _entries.value.firstOrNull { it.id == id } ?: return
            if (entry.status != STATUS_RUNNING && entry.status != STATUS_PENDING) return
            pausedKeep.add(id)
            replaceEntryLocked(id) { it.copy(status = STATUS_PAUSED) }
            jobToCancel = jobs[id]
        }
        jobToCancel?.cancel()
    }

    /** Reanuda una descarga en pausa o reintenta una fallida desde la parte ya bajada. */
    fun resume(id: Long) {
        val changed = synchronized(lock) {
            val entry = _entries.value.firstOrNull { it.id == id } ?: return
            if (entry.status != STATUS_PAUSED && entry.status != STATUS_FAILED) return
            replaceEntryLocked(id) { it.copy(status = STATUS_PENDING, errorMessage = null) }
            true
        }
        if (changed) {
            pump()
            notifyWorkChanged()
        }
    }

    fun retry(id: Long) = resume(id)

    fun pauseAll() {
        val running = _entries.value.filter { it.status == STATUS_RUNNING || it.status == STATUS_PENDING }.map { it.id }
        running.forEach { pause(it) }
    }

    fun resumeAllPaused() {
        val paused = _entries.value.filter { it.status == STATUS_PAUSED }.map { it.id }
        if (paused.isEmpty()) return
        paused.forEach { id ->
            synchronized(lock) {
                replaceEntryLocked(id) { it.copy(status = STATUS_PENDING, errorMessage = null) }
            }
        }
        pump()
        notifyWorkChanged()
    }

    /** Quita una entrada del historial; si estaba activa o a medias, borra también su archivo temporal. */
    fun remove(id: Long) {
        synchronized(lock) {
            val entry = _entries.value.firstOrNull { it.id == id }
            val job = jobs.remove(id)
            pausedKeep.remove(id)
            val remaining = _entries.value.filterNot { it.id == id }
            if (remaining.size != _entries.value.size) {
                _entries.value = remaining
                persistLocked(remaining)
            }
            job?.cancel()
            if (entry != null && entry.status != STATUS_SUCCESSFUL) {
                runCatching { tempFile(entry.title).delete() }
            }
        }
        pump()
    }

    // ---------------------------------------------------------------------
    // Descarga
    // ---------------------------------------------------------------------

    private fun pump() {
        var started = false
        synchronized(lock) {
            var active = jobs.size
            if (active >= MAX_CONCURRENT) return
            val pending = _entries.value.filter { it.status == STATUS_PENDING && it.id !in jobs }.sortedBy { it.id }
            for (entry in pending) {
                if (active >= MAX_CONCURRENT) break
                val job = scope.launch { runDownload(entry.id, entry.uri, entry.title) }
                jobs[entry.id] = job
                active++
                started = true
            }
        }
    }

    private suspend fun runDownload(id: Long, url: String, requestedName: String) {
        val temp = tempFile(requestedName)
        synchronized(lock) { pausedKeep.remove(id) }
        var connection: HttpURLConnection? = null
        try {
            val dir = destinationDirectory()
            if (!dir.exists() && !dir.mkdirs()) {
                throw DownloadFailure("no se pudo crear la carpeta Music/Surco")
            }

            var existing = if (temp.isFile) temp.length() else 0L
            if (existing > 0L) {
                connection = openFollowingRedirects(url, existing)
                val resumeCode = connection.responseCode
                val contentRange = connection.getHeaderField("Content-Range")
                val validResume = resumeCode == HttpURLConnection.HTTP_PARTIAL &&
                    contentRange != null && contentRange.startsWith("bytes $existing-")
                if (!validResume) {
                    // El servidor no admite rangos o la parte no coincide: se empieza de cero.
                    runCatching { connection.disconnect() }
                    connection = null
                    existing = 0L
                }
            }
            if (connection == null) {
                connection = openFollowingRedirects(url, null)
            }
            val code = connection.responseCode
            if (code !in 200..299) throw DownloadFailure("respuesta HTTP $code")
            val contentType = connection.contentType.orEmpty().lowercase(Locale.ROOT)
            if (contentType.startsWith("text/html")) {
                throw DownloadFailure("el enlace no devuelve un archivo de audio")
            }
            val total = if (code == HttpURLConnection.HTTP_PARTIAL) {
                connection.getHeaderField("Content-Range")?.substringAfterLast('/')?.trim()?.toLongOrNull()?.takeIf { it > 0L } ?: -1L
            } else {
                connection.contentLengthLong.takeIf { it > 0L } ?: -1L
            }
            if (total > 0L && existing == 0L) {
                val usable = dir.usableSpace
                if (usable in 1L until total + (1L shl 20)) throw DownloadFailure("sin espacio suficiente")
            }
            if (!updateEntry(id) {
                    it.copy(status = STATUS_RUNNING, totalBytes = total, downloadedBytes = existing, errorMessage = null)
                }
            ) return

            var downloaded = existing
            var lastReport = 0L
            FileOutputStream(temp, existing > 0L).use { out ->
                connection.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        kotlin.coroutines.coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastReport >= 200L) {
                            lastReport = now
                            if (!updateEntry(id) { it.copy(downloadedBytes = downloaded) }) {
                                temp.delete()
                                return
                            }
                        }
                    }
                }
                out.flush()
            }
            kotlin.coroutines.coroutineContext.ensureActive()
            if (total > 0L && downloaded < total) throw DownloadFailure("la descarga se cortó antes de tiempo")
            if (downloaded <= 0L) throw DownloadFailure("el archivo llegó vacío")

            val target = synchronized(lock) { uniqueTargetLocked(dir, requestedName) }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = false)
                temp.delete()
            }
            MediaScannerConnection.scanFile(
                appContext,
                arrayOf(target.absolutePath),
                arrayOf(mimeType(target.extension.lowercase(Locale.ROOT))),
                null,
            )
            updateEntry(id) {
                it.copy(
                    title = target.name,
                    status = STATUS_SUCCESSFUL,
                    downloadedBytes = if (total > 0L) total else downloaded,
                    totalBytes = if (total > 0L) total else downloaded,
                    localUri = Uri.fromFile(target).toString(),
                    reason = 0,
                    errorMessage = null,
                )
            }
        } catch (e: CancellationException) {
            val keepPart = synchronized(lock) { id in pausedKeep && _entries.value.any { it.id == id } }
            if (!keepPart) runCatching { temp.delete() }
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Descarga fallida ($url): ${e.message}")
            updateEntry(id) { it.copy(status = STATUS_FAILED, errorMessage = friendlyError(e)) }
        } finally {
            runCatching { connection?.disconnect() }
            synchronized(lock) { jobs.remove(id) }
            pump()
        }
    }

    private fun openFollowingRedirects(rawUrl: String, rangeFrom: Long?): HttpURLConnection {
        var current = URL(rawUrl)
        var redirects = 0
        while (true) {
            val connection = (current.openConnection() as? HttpURLConnection)
                ?: throw DownloadFailure("el enlace no usa HTTP")
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept-Encoding", "identity")
            connection.setRequestProperty("User-Agent", "Surco/1.1 (Android)")
            if (rangeFrom != null && rangeFrom > 0L) {
                connection.setRequestProperty("Range", "bytes=$rangeFrom-")
            }
            val code = connection.responseCode
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank() || ++redirects > 5) {
                    throw DownloadFailure("demasiadas redirecciones")
                }
                current = URL(current, location)
                continue
            }
            return connection
        }
    }

    // ---------------------------------------------------------------------
    // Estado y persistencia
    // ---------------------------------------------------------------------

    private fun updateEntry(id: Long, transform: (DownloadEntry) -> DownloadEntry): Boolean = synchronized(lock) {
        val current = _entries.value
        val index = current.indexOfFirst { it.id == id }
        if (index < 0) return false
        val updated = current.toMutableList().also { it[index] = transform(it[index]) }
        _entries.value = updated
        persistLocked(updated)
        true
    }

    /** Debe llamarse con [lock] tomado. */
    private fun replaceEntryLocked(id: Long, transform: (DownloadEntry) -> DownloadEntry): Boolean {
        val current = _entries.value
        val index = current.indexOfFirst { it.id == id }
        if (index < 0) return false
        val updated = current.toMutableList().also { it[index] = transform(it[index]) }
        _entries.value = updated
        persistLocked(updated)
        return true
    }

    private fun loadPersisted() {
        val loaded = runCatching {
            if (entriesFile.isFile) {
                gson.fromJson(entriesFile.readText(Charsets.UTF_8), Array<DownloadEntry>::class.java)
                    ?.filterNotNull().orEmpty()
            } else {
                emptyList()
            }
        }.onFailure { Log.w(TAG, "No se pudo cargar el historial de descargas: ${it.message}") }
            .getOrDefault(emptyList())

        var changed = false
        val fixed = loaded.map { entry ->
            if (entry.status == STATUS_RUNNING) {
                // La app se cerró a mitad de una descarga: vuelve a la cola y se reanuda con Range.
                changed = true
                entry.copy(status = STATUS_PENDING, errorMessage = null)
            } else {
                entry
            }
        }.sortedByDescending { it.id }
        lastId = fixed.maxOfOrNull { it.id } ?: 0L
        _entries.value = fixed
        if (changed) persistedLocked(fixed)
        if (fixed.any { it.status == STATUS_PENDING }) {
            runCatching { DownloadService.ensureRunning(appContext) }
        }
    }

    private fun persistLocked(entries: List<DownloadEntry>) {
        persistedLocked(entries)
    }

    private fun persistedLocked(entries: List<DownloadEntry>) {
        runCatching {
            val temp = File(appContext.filesDir, "downloads_v1.json.tmp")
            temp.writeText(gson.toJson(entries), Charsets.UTF_8)
            if (!temp.renameTo(entriesFile)) {
                entriesFile.writeText(gson.toJson(entries), Charsets.UTF_8)
                temp.delete()
            }
        }.onFailure { Log.w(TAG, "No se pudo guardar el historial de descargas: ${it.message}") }
    }

    private fun notifyWorkChanged() {
        runCatching { DownloadService.ensureRunning(appContext) }
    }

    private fun tempFile(title: String): File = File(destinationDirectory(), ".$title.surco-part")

    /** Debe llamarse con [lock] tomado. */
    private fun uniqueNameLocked(original: String): String {
        val activeTitles = _entries.value.map { it.title }.toSet()
        fun taken(candidate: String): Boolean =
            candidate in activeTitles ||
                File(destinationDirectory(), candidate).exists() ||
                tempFile(candidate).exists()

        if (!taken(original)) return original
        val base = original.substringBeforeLast('.')
        val ext = original.substringAfterLast('.', "")
        var index = 1
        while (index <= 999) {
            val candidate = if (ext.isEmpty()) "$base ($index)" else "$base ($index).$ext"
            if (!taken(candidate)) return candidate
            index++
        }
        return "${System.currentTimeMillis()}-$original"
    }

    /** Debe llamarse con [lock] tomado. */
    private fun uniqueTargetLocked(dir: File, original: String): File {
        if (!File(dir, original).exists()) return File(dir, original)
        val base = original.substringBeforeLast('.')
        val ext = original.substringAfterLast('.', "")
        var index = 1
        while (index <= 999) {
            val candidate = if (ext.isEmpty()) "$base ($index)" else "$base ($index).$ext"
            if (!File(dir, candidate).exists()) return File(dir, candidate)
            index++
        }
        return File(dir, "${System.currentTimeMillis()}-$original")
    }

    private fun friendlyError(error: Throwable): String = when (error) {
        is DownloadFailure -> error.message ?: "error desconocido"
        is UnknownHostException -> "no se encontró el servidor"
        is SocketTimeoutException -> "tiempo de espera agotado"
        is SSLException -> "error de conexión segura"
        is ConnectException -> "no se pudo conectar con el servidor"
        is java.io.FileNotFoundException -> "no se pudo escribir el archivo"
        is IOException -> "conexión interrumpida"
        is SecurityException -> "sin permiso para escribir en Music/Surco"
        else -> error.message ?: "error desconocido"
    }

    private class DownloadFailure(message: String) : Exception(message)

    companion object {
        private const val TAG = "SurcoDownloads"
        private const val MAX_CONCURRENT = 2
        private const val MAX_M3U_CHARS = 512_000

        const val STATUS_PENDING = 1
        const val STATUS_RUNNING = 2
        const val STATUS_PAUSED = 4
        const val STATUS_SUCCESSFUL = 8
        const val STATUS_FAILED = 16

        @Suppress("DEPRECATION")
        fun destinationDirectory(): File =
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Surco")

        fun statusLabel(entry: DownloadEntry): String = when (entry.status) {
            STATUS_PENDING -> "En cola"
            STATUS_RUNNING -> if (entry.totalBytes > 0L) {
                val percent = ((entry.downloadedBytes * 100) / entry.totalBytes).coerceIn(0, 100)
                "Descargando $percent %"
            } else {
                "Descargando…"
            }
            STATUS_PAUSED -> "En pausa"
            STATUS_SUCCESSFUL -> "Completado"
            STATUS_FAILED -> entry.errorMessage?.let { "No se pudo descargar ($it)" } ?: "No se pudo descargar"
            else -> "Estado desconocido"
        }

        private fun mimeType(ext: String): String = when (ext) {
            "flac" -> "audio/flac"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "aac" -> "audio/aac"
            "ogg", "oga", "opus" -> "audio/ogg"
            "wav", "wave" -> "audio/x-wav"
            "aif", "aiff" -> "audio/aiff"
            "mka", "webm" -> "audio/webm"
            else -> "audio/*"
        }
    }
}
