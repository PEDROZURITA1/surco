package com.pedro.surco.data

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.util.Log
import com.google.gson.Gson
import com.pedro.surco.BuildConfig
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
import java.net.URLEncoder
import java.net.UnknownHostException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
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
    /** Entrada que representa una lista M3U remota y no un archivo de audio. */
    val playlist: Boolean = false,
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
    private var lastId = 0L

    // Un solo hilo para el historial: las escrituras quedan ordenadas y fuera del hilo
    // llamante (pausar o reanudar desde la UI ya no toca disco en el hilo principal).
    private val persistExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "surco-downloads-persist").apply { isDaemon = true }
    }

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
        if (looksLikePlaylistText(text)) {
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

    /**
     * Texto con cabecera o marcas M3U, o varias líneas que solo contienen enlaces http(s)
     * (una lista pegada sin #EXTM3U). Un único enlace no se considera lista.
     */
    private fun looksLikePlaylistText(text: String): Boolean {
        if (text.startsWith("#EXTM3U", ignoreCase = true)) return true
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return false
        if (lines.any { it.startsWith("#EXTINF", ignoreCase = true) }) return true
        if (lines.size < 2) return false
        var urls = 0
        for (line in lines) {
            when {
                line.startsWith("#") -> Unit
                line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true) -> urls++
                else -> return false
            }
        }
        return urls > 0
    }

    private fun enqueuePlaylist(rawUrl: String): DownloadStartResult {
        val url = rawUrl.trim()
        scope.launch {
            val outcome = runCatching { readAndEnqueuePlaylist(url) }
            outcome.onFailure { error ->
                addSyntheticFailed(url, friendlyError(error))
            }
        }
        return DownloadStartResult.Started(0L, "Leyendo la lista M3U…")
    }

    /**
     * Descarga una lista M3U remota, resuelve sus rutas relativas contra la URL final (después
     * de redirecciones) y añade las pistas de audio a la cola. Devuelve cuántas añadió.
     */
    private suspend fun readAndEnqueuePlaylist(url: String): Int {
        val opened = openFollowingRedirects(url, null)
        val connection = opened.connection
        val text = try {
            val code = connection.responseCode
            if (code !in 200..299) throw DownloadFailure("respuesta HTTP $code")
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val builder = StringBuilder()
                val buffer = CharArray(4096)
                while (true) {
                    kotlin.coroutines.coroutineContext.ensureActive()
                    val read = reader.read(buffer)
                    if (read < 0) break
                    builder.append(buffer, 0, read)
                    if (builder.length > MAX_M3U_CHARS) throw DownloadFailure("la lista M3U es demasiado grande")
                }
                builder.toString()
            }
        } finally {
            runCatching { connection.disconnect() }
        }
        val entries = M3u.parse(M3u.reflowFlattened(text), baseDir = null)
        val count = enqueueM3uEntries(entries, baseUrl = opened.url)
        if (count == 0) throw DownloadFailure("no se encontraron pistas de audio en la lista")
        return count
    }

    /** Reintenta una entrada de lista M3U fallida: vuelve a leer la lista y encola sus pistas. */
    private suspend fun runPlaylistRetry(id: Long, url: String) {
        try {
            synchronized(lock) {
                replaceEntryLocked(id) { it.copy(status = STATUS_RUNNING, errorMessage = null) }
            }
            val count = readAndEnqueuePlaylist(url)
            kotlin.coroutines.coroutineContext.ensureActive()
            synchronized(lock) {
                // Si la pausaron mientras se leía, la entrada se conserva para reanudarla.
                val stillRunning = _entries.value.any { it.id == id && it.status == STATUS_RUNNING }
                if (stillRunning) {
                    val remaining = _entries.value.filterNot { it.id == id }
                    _entries.value = remaining
                    persistLocked(remaining)
                }
            }
            Log.i(TAG, "Lista M3U releída: $count pistas añadidas")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo leer la lista M3U ($url): ${e.message}")
            synchronized(lock) {
                val current = _entries.value.firstOrNull { it.id == id }
                if (current != null && current.status == STATUS_RUNNING) {
                    replaceEntryLocked(id) { it.copy(status = STATUS_FAILED, errorMessage = friendlyError(e)) }
                }
            }
        } finally {
            synchronized(lock) { jobs.remove(id) }
            pump()
        }
    }

    private fun enqueueM3uEntries(entries: List<M3uEntry>, baseUrl: String?): Int {
        var count = 0
        for (entry in entries) {
            val resolved = runCatching {
                val raw = entry.path.trim()
                when {
                    raw.isEmpty() -> null
                    raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) -> raw
                    !baseUrl.isNullOrBlank() -> URL(URL(baseUrl), encodeRelativePath(raw)).toString()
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
        val extension = urlFileName(uri)
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank() && extension in LibraryScanner.supportedExtensions
    }.getOrDefault(false)

    /**
     * Nombre del archivo a partir de la ruta codificada: decodifica solo los %XX válidos, sin
     * tocar el signo + ni convertir un % suelto en un carácter de reemplazo.
     */
    private fun urlFileName(uri: Uri): String? =
        uri.encodedPath
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
            ?.let { decodePathSegment(it).takeIf { name -> name.isNotBlank() } }

    private fun enqueueAudioUrl(rawUrl: String): DownloadStartResult {
        val url = rawUrl.trim()
        val uri = runCatching { Uri.parse(url) }.getOrNull()
            ?: return DownloadStartResult.Error("El enlace no es válido.")
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https" || uri.host.isNullOrBlank()) {
            return DownloadStartResult.Error("Escribe un enlace completo que empiece por http:// o https://")
        }

        val rawName = urlFileName(uri) ?: "audio.flac"
        val extension = rawName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension !in LibraryScanner.supportedExtensions) {
            return DownloadStartResult.Error("El enlace debe apuntar a un archivo de audio (.flac, .mp3, .m4a, .ogg, .opus, .wav o .aiff).")
        }

        var cleanName = sanitizeFileName(rawName, extension)
        // Un componente de ruta no puede pasar de 255 bytes en ext4/f2fs: con caracteres de
        // varios bytes, 110 caracteres ya se salen. Se recorta la base a 180 bytes UTF-8.
        if (cleanName.toByteArray(Charsets.UTF_8).size > 200) {
            val base = cleanName.substringBeforeLast('.')
            val cut = truncateToUtf8Bytes(base, 180).trim().trimEnd('.', ' ', '_')
            cleanName = "${cut.ifBlank { "audio" }}.$extension"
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
            val name = runCatching { urlFileName(Uri.parse(url)) }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Lista M3U"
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
                playlist = true,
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
                val job = scope.launch {
                    if (entry.playlist) {
                        runPlaylistRetry(entry.id, entry.uri)
                    } else {
                        runDownload(entry.id, entry.uri, entry.title)
                    }
                }
                jobs[entry.id] = job
                active++
                started = true
            }
        }
        // Cada vez que arranca un job se reintenta el servicio en primer plano: si el sistema
        // rechazó el arranque en segundo plano, aquí hay otra oportunidad ya con trabajo real.
        if (started) notifyWorkChanged()
    }

    private suspend fun runDownload(id: Long, url: String, requestedName: String) {
        val temp = tempFile(requestedName)
        var connection: HttpURLConnection? = null
        try {
            val dir = destinationDirectory()
            if (!dir.exists() && !dir.mkdirs()) {
                throw DownloadFailure("no se pudo crear la carpeta Music/Surco")
            }

            var existing = if (temp.isFile) temp.length() else 0L
            if (existing > 0L) {
                connection = openFollowingRedirects(url, existing).connection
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
                connection = openFollowingRedirects(url, null).connection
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
            if (!markRunning(id, total, existing)) return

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

            // Renombrar y marcar el éxito dentro del mismo lock que usa pause(): o la pausa
            // llega primero y el temporal se conserva tal cual, o la descarga ya terminó y
            // pause() se encuentra un estado final y no hace nada.
            val target = synchronized(lock) {
                val entry = _entries.value.firstOrNull { it.id == id }
                if (entry == null || entry.status == STATUS_PAUSED) {
                    null
                } else {
                    val dest = uniqueTargetLocked(dir, requestedName)
                    val renamed = temp.renameTo(dest) || runCatching {
                        temp.copyTo(dest, overwrite = false)
                        temp.delete()
                        true
                    }.getOrDefault(false)
                    if (!renamed) throw DownloadFailure("no se pudo mover el archivo a Music/Surco")
                    replaceEntryLocked(id) {
                        it.copy(
                            title = dest.name,
                            status = STATUS_SUCCESSFUL,
                            downloadedBytes = if (total > 0L) total else downloaded,
                            totalBytes = if (total > 0L) total else downloaded,
                            localUri = Uri.fromFile(dest).toString(),
                            reason = 0,
                            errorMessage = null,
                        )
                    }
                    dest
                }
            } ?: return
            MediaScannerConnection.scanFile(
                appContext,
                arrayOf(target.absolutePath),
                arrayOf(mimeType(target.extension.lowercase(Locale.ROOT))),
                null,
            )
        } catch (e: CancellationException) {
            // La pausa deja la entrada en STATUS_PAUSED: su parte descargada se conserva
            // para reanudar con Range. Si la entrada ya no existe (se quitó), se borra el resto.
            val keepPart = synchronized(lock) {
                _entries.value.any { it.id == id && it.status == STATUS_PAUSED }
            }
            if (!keepPart) runCatching { temp.delete() }
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Descarga fallida ($url): ${e.message}")
            synchronized(lock) {
                val current = _entries.value.firstOrNull { it.id == id }
                if (current != null && current.status != STATUS_PAUSED) {
                    replaceEntryLocked(id) { it.copy(status = STATUS_FAILED, errorMessage = friendlyError(e)) }
                }
            }
        } finally {
            runCatching { connection?.disconnect() }
            synchronized(lock) { jobs.remove(id) }
            pump()
        }
    }

    private class OpenedConnection(val connection: HttpURLConnection, val url: String)

    private fun openFollowingRedirects(rawUrl: String, rangeFrom: Long?): OpenedConnection {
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
            connection.setRequestProperty("User-Agent", "Surco/${BuildConfig.VERSION_NAME} (Android)")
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
                val next = URL(current, location)
                if (!isRedirectAllowed(current.protocol, next.protocol)) {
                    throw DownloadFailure("el servidor redirige de HTTPS a HTTP, lo que no está permitido")
                }
                current = next
                continue
            }
            return OpenedConnection(connection, current.toString())
        }
    }

    // ---------------------------------------------------------------------
    // Estado y persistencia
    // ---------------------------------------------------------------------

    /**
     * Marca la entrada como en curso solo si sigue en cola. Si el usuario la pausó antes de
     * que el job arrancara de verdad, devuelve false y el job se marcha sin tocar el estado:
     * antes pisaba la pausa con STATUS_RUNNING y dejaba la entrada colgada sin job.
     */
    private fun markRunning(id: Long, total: Long, existing: Long): Boolean = synchronized(lock) {
        val current = _entries.value.firstOrNull { it.id == id } ?: return false
        if (current.status == STATUS_PAUSED) return false
        replaceEntryLocked(id) {
            it.copy(status = STATUS_RUNNING, totalBytes = total, downloadedBytes = existing, errorMessage = null)
        }
    }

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
        if (changed) persistLocked(fixed)
        if (fixed.any { it.status == STATUS_PENDING }) {
            runCatching { DownloadService.ensureRunning(appContext) }
        }
    }

    /** Debe llamarse con [lock] tomado: serializa aquí y escribe en el ejecutor propio. */
    private fun persistLocked(entries: List<DownloadEntry>) {
        val json = gson.toJson(entries)
        persistExecutor.execute {
            runCatching { writeEntriesAtomic(json) }
                .onFailure { Log.w(TAG, "No se pudo guardar el historial de descargas: ${it.message}") }
        }
    }

    /** Espera a que el ejecutor vacíe lo ya encolado. */
    fun flushPersistence() {
        runCatching { persistExecutor.submit { }.get(10, TimeUnit.SECONDS) }
    }

    private fun writeEntriesAtomic(json: String) {
        val temp = File(appContext.filesDir, "downloads_v1.json.tmp")
        try {
            temp.writeText(json, Charsets.UTF_8)
            try {
                Files.move(temp.toPath(), entriesFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), entriesFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            temp.delete()
        }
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

        /** Una redirección HTTPS→HTTP degradaría la conexión: se rechaza siempre. */
        internal fun isRedirectAllowed(fromProtocol: String, toProtocol: String): Boolean =
            !(fromProtocol.equals("https", ignoreCase = true) && toProtocol.equals("http", ignoreCase = true))

        /** True si el enlace es HTTP y apunta a una dirección local o privada (red de casa). */
        internal fun isLocalHttpUrl(rawUrl: String): Boolean {
            val uri = runCatching { java.net.URI(rawUrl.trim()) }.getOrNull() ?: return false
            if (!uri.scheme.equals("http", ignoreCase = true)) return false
            val host = uri.host?.lowercase(Locale.ROOT)?.trim('[', ']') ?: return false
            if (host == "localhost" || host.endsWith(".local") || host == "::1") return true
            val parts = host.split('.')
            if (parts.size != 4) return false
            val nums = parts.mapNotNull { it.toIntOrNull() }
            if (nums.size != 4 || nums.any { it !in 0..255 }) return false
            return nums[0] == 127 || nums[0] == 10 ||
                (nums[0] == 192 && nums[1] == 168) ||
                (nums[0] == 172 && nums[1] in 16..31)
        }

        /** Recorta por el final sin partir un carácter: como mucho [maxBytes] en UTF-8. */
        internal fun truncateToUtf8Bytes(text: String, maxBytes: Int): String {
            var bytes = 0
            var end = text.length
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                val size = when {
                    cp < 0x80 -> 1
                    cp < 0x800 -> 2
                    cp < 0x10000 -> 3
                    else -> 4
                }
                if (bytes + size > maxBytes) {
                    end = i
                    break
                }
                bytes += size
                i += Character.charCount(cp)
            }
            return if (end == text.length) text else text.substring(0, end)
        }

        /**
         * Limpia el nombre del archivo conservando siempre la extensión de audio. Nombres como
         * ".flac", "flac" o "..flac" sin base pasan a "audio.flac". También se normaliza a NFC
         * y se retiran los controles de formato Unicode (marcas de dirección bidireccional,
         * espacios de ancho cero…), que pueden falsear la extensión visible del nombre.
         */
        internal fun sanitizeFileName(rawName: String, extension: String): String {
            val normalized = java.text.Normalizer.normalize(rawName, java.text.Normalizer.Form.NFC)
            val replaced = normalized
                .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F\\u007F-\\u009F\\u00AD\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2064\\u2066-\\u2069\\uFEFF]"), "_")
                .trim()
            val base = replaced.substringBeforeLast('.', "").trim().trim('.').trim().trimEnd('.').trim()
            if (base.isBlank()) return "audio.$extension"
            val reserved = setOf("CON", "PRN", "AUX", "NUL", "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9", "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9")
            val safeBase = if (base.uppercase(Locale.ROOT) in reserved) "_$base" else base
            return "$safeBase.$extension"
        }

        /** Decodifica los %XX válidos de un segmento de ruta y deja intactos los % sueltos. */
        internal fun decodePathSegment(raw: String): String {
            if ('%' !in raw) return raw
            val out = StringBuilder(raw.length)
            val pending = java.io.ByteArrayOutputStream()
            fun flush() {
                if (pending.size() > 0) {
                    out.append(String(pending.toByteArray(), Charsets.UTF_8))
                    pending.reset()
                }
            }
            var i = 0
            while (i < raw.length) {
                if (raw[i] == '%' && i + 2 < raw.length) {
                    val hi = hexValue(raw[i + 1])
                    val lo = hexValue(raw[i + 2])
                    if (hi >= 0 && lo >= 0) {
                        pending.write((hi shl 4) or lo)
                        i += 3
                        continue
                    }
                }
                flush()
                out.append(raw[i])
                i++
            }
            flush()
            return out.toString()
        }

        private fun hexValue(c: Char): Int = when (c) {
            in '0'..'9' -> c - '0'
            in 'a'..'f' -> c - 'a' + 10
            in 'A'..'F' -> c - 'A' + 10
            else -> -1
        }

        /** Codifica espacios y caracteres no ASCII de una ruta relativa sin tocar los %XX ya presentes. */
        internal fun encodeRelativePath(raw: String): String {
            val out = StringBuilder(raw.length + 16)
            var i = 0
            while (i < raw.length) {
                val cp = raw.codePointAt(i)
                val count = Character.charCount(cp)
                when {
                    cp == ' '.code -> out.append("%20")
                    cp > 127 -> {
                        val chunk = raw.substring(i, i + count)
                        out.append(URLEncoder.encode(chunk, "UTF-8").replace("+", "%20"))
                    }
                    else -> out.append(raw, i, i + count)
                }
                i += count
            }
            return out.toString()
        }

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
            STATUS_RUNNING -> if (entry.playlist) {
                "Leyendo la lista M3U…"
            } else if (entry.totalBytes > 0L) {
                val percent = ((entry.downloadedBytes * 100) / entry.totalBytes).coerceIn(0, 100)
                "Descargando $percent %"
            } else {
                "Descargando…"
            }
            STATUS_PAUSED -> if (entry.playlist) "En pausa antes de leer la lista" else "En pausa"
            STATUS_SUCCESSFUL -> "Completado"
            STATUS_FAILED -> {
                val prefix = if (entry.playlist) "No se pudo leer la lista" else "No se pudo descargar"
                entry.errorMessage?.let { "$prefix ($it)" } ?: "$prefix"
            }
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
