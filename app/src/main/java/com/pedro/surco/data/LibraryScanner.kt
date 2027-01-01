package com.pedro.surco.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

data class ScanResult(
    val tracks: List<Track>,
    val added: Int,
    val removed: Int,
    val totalFilesFound: Int,
    /** Falso cuando ninguna raíz de escaneo está disponible (carpeta desmontada, sin permiso…). */
    val libraryRootAvailable: Boolean = true,
)

class LibraryScanner(
    private val context: Context,
    private val settingsStore: SettingsStore? = null,
) {

    private val folderCoverCache: MutableMap<String, String?> =
        Collections.synchronizedMap(HashMap<String, String?>())

    suspend fun scan(
        previous: List<Track>,
        forcePaths: Set<String> = emptySet(),
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): ScanResult = withContext(Dispatchers.IO) {
        folderCoverCache.clear()
        val roots = scanRoots()
        if (roots.isEmpty()) {
            // Sin raíces disponibles (por ejemplo, una carpeta personalizada en una tarjeta
            // desmontada) se conserva la biblioteca anterior en vez de vaciarla.
            return@withContext ScanResult(previous, 0, 0, 0, libraryRootAvailable = false)
        }
        val files = collectAudioFiles(roots)
        val total = files.size
        onProgress(0, total)
        if (total == 0) {
            ArtStore.cleanup(context, emptySet())
            return@withContext ScanResult(emptyList(), 0, previous.size, 0)
        }

        val previousByPath = previous.associateBy { it.path }
        val cueBindings = findCueSheets(files)
        val extracted = Collections.synchronizedMap(LinkedHashMap<String, Track>())
        val done = AtomicInteger(0)
        // Dos a la vez: cada FLAC conserva sus bloques de metadatos en RAM durante la extracción.
        val semaphore = Semaphore(2)

        coroutineScope {
            files.map { file ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val path = file.absolutePath
                        val binding = cueBindings[path]
                        val candidates: List<Track> = try {
                            if (binding != null) {
                                // La imagen referenciada por una hoja CUE se convierte en pistas virtuales.
                                extractCueTracks(file, binding)
                            } else {
                                val cached = previousByPath[path]?.takeIf { !it.isCueTrack && it.cueSheet == null }
                                // Si la pista no tenía carátula, se vuelve a mirar la carpeta para
                                // detectar un cover.jpg añadido después del escaneo anterior.
                                val artUpToDate = cached != null && if (cached.artPath != null) {
                                    File(cached.artPath).isFile
                                } else {
                                    folderCoverArt(file.parent.orEmpty()) == null
                                }
                                val candidate = if (path !in forcePaths &&
                                    cached != null && cached.sizeBytes == file.length() &&
                                    cached.modifiedMs == file.lastModified() &&
                                    artUpToDate
                                ) {
                                    val lyricsNow = !cached.embeddedLyrics.isNullOrBlank() || findSidecar(file) != null
                                    if (lyricsNow != cached.hasLyrics) cached.copy(hasLyrics = lyricsNow) else cached
                                } else {
                                    extract(file)
                                }
                                listOfNotNull(candidate)
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "No se pudo leer ${file.name}: ${e.message}")
                            emptyList()
                        }
                        candidates.forEach { extracted[it.id] = it }
                        onProgress(done.incrementAndGet(), total)
                    }
                }
            }.awaitAll()
        }

        val tracks = extracted.values.sortedWith(
            compareBy<Track>({ it.title.lowercase(Locale.ROOT) }, { it.artist.lowercase(Locale.ROOT) })
        )
        val referencedArt = tracks.mapNotNull { it.artPath }.toSet()
        ArtStore.cleanup(context, referencedArt)

        val previousPaths = previous.map { it.path }.toSet()
        val newPaths = tracks.map { it.path }.toSet()
        return@withContext ScanResult(
            tracks = tracks,
            added = newPaths.count { it !in previousPaths },
            removed = previousPaths.count { it !in newPaths },
            totalFilesFound = files.size,
        )
    }

    /**
     * Raíces que se escanean en el próximo análisis: solo la carpeta elegida en Ajustes
     * o todas las raíces del almacenamiento si no hay una carpeta personalizada.
     */
    fun scanRoots(): List<File> {
        val custom = settingsStore?.musicFolder?.value
        if (!custom.isNullOrBlank()) {
            val dir = File(custom)
            return if (dir.isDirectory && dir.canRead()) listOf(dir) else emptyList()
        }
        return storageRoots()
    }

    fun storageRoots(): List<File> {
        val roots = LinkedHashSet<File>()
        runCatching {
            val sm = context.getSystemService(StorageManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                sm.storageVolumes.forEach { volume ->
                    if (volume.state == Environment.MEDIA_MOUNTED) {
                        volume.directory?.let { roots.add(it) }
                    }
                }
            }
        }
        runCatching { roots.add(Environment.getExternalStorageDirectory()) }
        runCatching {
            context.getExternalFilesDirs(null).forEach { dir ->
                var current: File? = dir
                repeat(4) { current = current?.parentFile }
                if (current != null && current.exists()) roots.add(current)
            }
        }
        return roots.filter { it.exists() && it.canRead() }.distinctBy { it.absolutePath }
    }

    private fun collectAudioFiles(roots: List<File>, maxDepth: Int = 24): List<File> {
        val result = ArrayList<File>()
        val visitedDirs = HashSet<String>()
        val queue = ArrayDeque<Pair<File, Int>>()
        roots.forEach { queue.add(it to 0) }

        while (queue.isNotEmpty()) {
            val (dir, depth) = queue.removeFirst()
            if (depth > maxDepth) continue
            val key = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
            if (!visitedDirs.add(key)) continue
            val children = try {
                dir.listFiles()
            } catch (e: SecurityException) {
                null
            } ?: continue

            for (child in children) {
                val name = child.name
                if (name.startsWith(".")) continue
                if (child.isDirectory) {
                    if (name.equals("Android", ignoreCase = true)) continue
                    queue.add(child to depth + 1)
                } else if (child.isFile && isSupportedAudio(name) && child.length() > 1024L) {
                    result.add(child)
                }
            }
        }
        return result.sortedBy { it.absolutePath }
    }

    private data class CueBinding(
        val cueFile: File,
        val sheet: CueSheet,
        val tracks: List<CueTrack>,
    )

    /**
     * Busca hojas .cue en las carpetas de los audios encontrados y asocia cada imagen
     * referenciada (mismo nombre, sin distinguir mayúsculas) con sus pistas.
     */
    private fun findCueSheets(audioFiles: List<File>): Map<String, CueBinding> {
        val result = HashMap<String, CueBinding>()
        val byDir = audioFiles.groupBy { it.parentFile?.absolutePath.orEmpty() }
        for ((dirPath, dirFiles) in byDir) {
            if (dirPath.isBlank()) continue
            val dir = File(dirPath)
            val cues = runCatching {
                dir.listFiles()?.filter {
                    it.isFile && it.extension.equals("cue", ignoreCase = true) && it.length() in 1..(512L * 1024)
                }
            }.getOrNull().orEmpty()
            if (cues.isEmpty()) continue
            val byName = dirFiles.associateBy { it.name.lowercase(Locale.ROOT) }
            for (cue in cues.sortedBy { it.name.lowercase(Locale.ROOT) }) {
                val text = readCueText(cue) ?: continue
                val sheet = CueParser.parse(text) ?: continue
                val groups = sheet.tracks.groupBy { it.file?.lowercase(Locale.ROOT) }
                for ((fileName, tracks) in groups) {
                    val audio = fileName?.let { byName[it] } ?: continue
                    if (audio.absolutePath !in result) {
                        result[audio.absolutePath] = CueBinding(cue, sheet, tracks.sortedBy { it.startMs })
                    }
                }
            }
        }
        return result
    }

    private fun readCueText(cue: File): String? = runCatching {
        if (cue.length() > MAX_CUE_BYTES) return@runCatching null
        val bytes = cue.readBytes()
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        try {
            decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: java.nio.charset.CharacterCodingException) {
            // Las hojas CUE antiguas suelen venir en Windows-1252.
            String(bytes, java.nio.charset.Charset.forName("windows-1252"))
        }
    }.getOrNull()

    private suspend fun extractCueTracks(file: File, binding: CueBinding): List<Track> {
        val full = extract(file) ?: return emptyList()
        val totalMs = full.durationMs.coerceAtLeast(0L)
        val sorted = binding.tracks.sortedBy { it.startMs }
        val sheet = binding.sheet
        val result = ArrayList<Track>(sorted.size)
        sorted.forEachIndexed { index, cueTrack ->
            val start = cueTrack.startMs.coerceAtLeast(0L)
            if (totalMs > 0L && start >= totalMs - 250L) return@forEachIndexed
            val nextStart = sorted.getOrNull(index + 1)?.startMs
            val end: Long = when {
                // Si la hoja CUE se alarga más que el audio real, la pista termina con el archivo.
                nextStart != null && nextStart > start -> if (totalMs > 0L) minOf(nextStart, totalMs) else nextStart
                totalMs > start -> totalMs
                else -> return@forEachIndexed
            }
            val duration = end - start
            if (duration < 200L) return@forEachIndexed
            val number = cueTrack.number.takeIf { it > 0 } ?: (index + 1)
            val title = cueTrack.title?.takeIf { it.isNotBlank() } ?: "Pista $number"
            val artist = cueTrack.performer?.takeIf { it.isNotBlank() }
                ?: sheet.performer?.takeIf { it.isNotBlank() }
                ?: full.artist
            val albumArtist = sheet.performer?.takeIf { it.isNotBlank() } ?: full.albumArtist
            val album = sheet.title?.takeIf { it.isNotBlank() } ?: full.album
            val bitrate = if (duration > 0L) ((file.length() * 8L) / duration).toInt().takeIf { it > 0 } else full.bitrateKbps
            result.add(
                full.copy(
                    id = ArtStore.md5Hex("${file.absolutePath}#cue$number").take(20),
                    title = title,
                    artist = artist,
                    albumArtist = albumArtist,
                    album = album,
                    trackNumber = number,
                    totalTracks = sorted.size,
                    discNumber = null,
                    year = parseYear(sheet.date) ?: full.year,
                    genre = sheet.genre?.takeIf { it.isNotBlank() } ?: full.genre,
                    comment = sheet.comment?.takeIf { it.isNotBlank() } ?: full.comment,
                    durationMs = duration,
                    bitrateKbps = bitrate,
                    embeddedLyrics = null,
                    hasLyrics = findSidecar(file) != null,
                    clipStartMs = start,
                    clipEndMs = end,
                    cueSheet = binding.cueFile.absolutePath,
                )
            )
        }
        return result
    }

    private suspend fun extract(file: File): Track? {
        val ext = file.extension.lowercase(Locale.ROOT)
        return if (ext == "flac") {
            runCatching { extractFlac(file) }.getOrNull() ?: extractWithRetriever(file, "FLAC")
        } else {
            extractWithRetriever(file, formatLabel(ext))
        }
    }

    private fun extractFlac(file: File): Track? {
        val data = FlacFile.read(file)
        val info = data.streamInfo ?: return null
        val tags = data.vorbis ?: FlacFile.VorbisComment("", emptyList())

        val title = tags.first("TITLE") ?: file.nameWithoutExtension
        val artists = tags.all("ARTIST")
        val artist = artists.joinToString(", ").ifBlank {
            tags.first("ALBUMARTIST", "ALBUM ARTIST") ?: UNKNOWN_ARTIST
        }
        val albumArtist = tags.first("ALBUMARTIST", "ALBUM ARTIST") ?: artist
        val album = tags.first("ALBUM") ?: UNKNOWN_ALBUM

        val (trackNumber, trackTotalFromNumber) = parseNumberPair(tags.first("TRACKNUMBER", "TRACK"))
        val totalTracks = trackTotalFromNumber
            ?: tags.first("TRACKTOTAL", "TOTALTRACKS", "TOTALTRACK")?.toIntOrNull()
        val (discNumber, _) = parseNumberPair(tags.first("DISCNUMBER", "DISC NUMBER", "DISC"))
        val year = parseYear(tags.first("DATE", "YEAR"))
        val genre = tags.first("GENRE")
        val composer = tags.first("COMPOSER", "LYRICIST")
        val comment = tags.first("COMMENT", "DESCRIPTION")

        val embeddedLyrics = pickLyrics(tags)
        val durationMs = info.durationMs
        val bitrateKbps = if (durationMs > 0) ((file.length() * 8L) / durationMs).toInt() else null

        val picture = data.pictures.firstOrNull { it.isFrontCover } ?: data.pictures.firstOrNull()
        val artPath = picture?.let {
            ArtStore.saveArtwork(context, ArtStore.stableId(file.absolutePath), it.data)
        } ?: folderCoverArt(file.parent.orEmpty())

        val hasLyrics = !embeddedLyrics.isNullOrBlank() || findSidecar(file) != null
        return Track(
            id = ArtStore.stableId(file.absolutePath),
            path = file.absolutePath,
            fileName = file.name,
            folderPath = file.parent.orEmpty(),
            folderName = file.parentFile?.name.orEmpty(),
            title = title,
            artist = artist,
            albumArtist = albumArtist,
            album = album,
            trackNumber = trackNumber,
            totalTracks = totalTracks,
            discNumber = discNumber,
            year = year,
            genre = genre,
            composer = composer,
            comment = comment,
            durationMs = durationMs,
            bitrateKbps = bitrateKbps,
            sampleRateHz = info.sampleRate,
            bitsPerSample = info.bitsPerSample,
            channels = info.channels,
            format = "FLAC",
            sizeBytes = file.length(),
            modifiedMs = file.lastModified(),
            artPath = artPath,
            embeddedLyrics = embeddedLyrics,
            hasLyrics = hasLyrics,
            replayGainTrackDb = parseGainDb(tags.first("REPLAYGAIN_TRACK_GAIN")),
            replayGainAlbumDb = parseGainDb(tags.first("REPLAYGAIN_ALBUM_GAIN")),
            replayGainTrackPeak = parsePeak(tags.first("REPLAYGAIN_TRACK_PEAK")),
            replayGainAlbumPeak = parsePeak(tags.first("REPLAYGAIN_ALBUM_PEAK")),
        )
    }

    private fun extractWithRetriever(file: File, format: String): Track? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            fun meta(key: Int): String? = retriever.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }

            val title = meta(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: file.nameWithoutExtension
            val artist = meta(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: meta(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                ?: UNKNOWN_ARTIST
            val albumArtist = meta(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                ?: meta(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: UNKNOWN_ARTIST
            val album = meta(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: UNKNOWN_ALBUM
            val (trackNo, totalFromTrack) = parseNumberPair(meta(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER))
            val (discNo, _) = parseNumberPair(meta(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER))
            val year = parseYear(meta(MediaMetadataRetriever.METADATA_KEY_YEAR) ?: meta(MediaMetadataRetriever.METADATA_KEY_DATE))
            val genre = meta(MediaMetadataRetriever.METADATA_KEY_GENRE)
            val composer = meta(MediaMetadataRetriever.METADATA_KEY_COMPOSER)
            val comment: String? = null
            val durationMs = meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (durationMs <= 0L) return null
            val bitrate = meta(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.let { it / 1000 }
            var sampleRate: Int? = null
            var bits: Int? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                sampleRate = meta(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()
                bits = meta(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull()
            }
            val channels: Int? = null
            val embeddedPicture = retriever.embeddedPicture
            val artPath = embeddedPicture?.let {
                ArtStore.saveArtwork(context, ArtStore.stableId(file.absolutePath), it)
            } ?: folderCoverArt(file.parent.orEmpty())
            val hasLyrics = findSidecar(file) != null

            return Track(
                id = ArtStore.stableId(file.absolutePath),
                path = file.absolutePath,
                fileName = file.name,
                folderPath = file.parent.orEmpty(),
                folderName = file.parentFile?.name.orEmpty(),
                title = title,
                artist = artist,
                albumArtist = albumArtist,
                album = album,
                trackNumber = trackNo,
                totalTracks = totalFromTrack,
                discNumber = discNo,
                year = year,
                genre = genre,
                composer = composer,
                comment = comment,
                durationMs = durationMs,
                bitrateKbps = bitrate,
                sampleRateHz = sampleRate,
                bitsPerSample = bits,
                channels = channels,
                format = format,
                sizeBytes = file.length(),
                modifiedMs = file.lastModified(),
                artPath = artPath,
                embeddedLyrics = null,
                hasLyrics = hasLyrics,
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun folderCoverArt(folderPath: String): String? {
        if (folderPath.isBlank()) return null
        synchronized(folderCoverCache) {
            if (folderCoverCache.containsKey(folderPath)) return folderCoverCache[folderPath]
            val cover = findFolderCover(File(folderPath))
            val saved = cover?.let { file ->
                runCatching {
                    ArtStore.saveArtwork(
                        context,
                        "folder_${ArtStore.md5Hex(folderPath).take(16)}",
                        file.readBytes(),
                    )
                }.getOrNull()
            }
            folderCoverCache[folderPath] = saved
            return saved
        }
    }

    private fun findFolderCover(folder: File): File? {
        if (!folder.isDirectory) return null
        val names = setOf(
            "cover.jpg", "cover.jpeg", "cover.png", "cover.webp",
            "folder.jpg", "folder.jpeg", "folder.png", "folder.webp",
            "front.jpg", "front.jpeg", "front.png", "front.webp",
            "album.jpg", "album.jpeg", "album.png", "album.webp",
        )
        return runCatching {
            folder.listFiles()
                ?.filter { it.isFile && it.name.lowercase(Locale.ROOT) in names && it.length() in 1..(20L * 1024 * 1024) }
                ?.sortedWith(compareBy({ coverPriority(it.name) }, { it.name }))
                ?.firstOrNull()
        }.getOrNull()
    }

    private fun coverPriority(name: String): Int {
        val lower = name.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("cover.") -> 0
            lower.startsWith("folder.") -> 1
            lower.startsWith("front.") -> 2
            else -> 3
        }
    }

    private fun pickLyrics(tags: FlacFile.VorbisComment): String? {
        val keys = listOf("LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS", "SYNCEDLYRICS", "SYNCED LYRICS")
        val candidates = keys.flatMap { tags.all(it) }.filter { it.isNotBlank() }.distinct()
        if (candidates.isEmpty()) return null
        val timeTag = Regex("\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?]")
        return candidates.firstOrNull { timeTag.containsMatchIn(it) } ?: candidates.first()
    }

    private fun parseGainDb(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        return Regex("([+-]?\\d+(?:[.,]\\d+)?)\\s*dB", RegexOption.IGNORE_CASE)
            .find(raw)?.groupValues?.get(1)?.replace(',', '.')?.toFloatOrNull()
    }

    private fun parsePeak(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        return raw.trim().replace(',', '.').toFloatOrNull()?.takeIf { it > 0f }
    }

    companion object {
        private const val TAG = "SurcoScanner"
        private const val MAX_CUE_BYTES = 2L * 1024 * 1024

        val supportedExtensions = setOf("flac", "mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "wave", "aif", "aiff", "mka", "webm")

        fun isSupportedAudio(fileName: String): Boolean =
            fileName.substringAfterLast('.', "").lowercase(Locale.ROOT) in supportedExtensions

        fun formatLabel(ext: String): String = when (ext.lowercase(Locale.ROOT)) {
            "flac" -> "FLAC"
            "mp3" -> "MP3"
            "m4a" -> "M4A"
            "aac" -> "AAC"
            "ogg", "oga" -> "OGG"
            "opus" -> "OPUS"
            "wav", "wave" -> "WAV"
            "aif", "aiff" -> "AIFF"
            "mka" -> "MKA"
            "webm" -> "WEBM"
            else -> ext.uppercase(Locale.ROOT)
        }

        fun parseNumberPair(raw: String?): Pair<Int?, Int?> {
            if (raw.isNullOrBlank()) return null to null
            val match = Regex("(\\d+)(?:\\s*/\\s*(\\d+))?").find(raw.trim()) ?: return null to null
            val first = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
            val second = match.groupValues.getOrNull(2)?.toIntOrNull()?.takeIf { it > 0 }
            return first to second
        }

        fun parseYear(raw: String?): Int? {
            if (raw.isNullOrBlank()) return null
            val match = Regex("(\\d{4})").find(raw) ?: return null
            val year = match.groupValues[1].toIntOrNull() ?: return null
            return year.takeIf { it in 1000..2999 }
        }

        /**
         * Recuento rápido de pistas de audio dentro de una carpeta y sus subcarpetas.
         * Devuelve -1 si la carpeta es demasiado grande y se agota el presupuesto de tiempo o directorios.
         */
        fun countAudioFiles(
            dir: File,
            maxDirs: Int = 900,
            maxMillis: Long = 350L,
            maxFiles: Int = 20_000,
            maxDepth: Int = 24,
        ): Int {
            if (!dir.isDirectory || !dir.canRead()) return 0
            val deadline = System.nanoTime() + maxMillis * 1_000_000L
            val queue = ArrayDeque<Pair<File, Int>>()
            queue.add(dir to 0)
            var visited = 0
            var count = 0
            while (queue.isNotEmpty()) {
                val (current, depth) = queue.removeFirst()
                visited++
                if (visited > maxDirs || (visited % 24 == 0 && System.nanoTime() > deadline)) return -1
                val children = try {
                    current.listFiles()
                } catch (e: SecurityException) {
                    null
                } ?: continue
                for (child in children) {
                    val name = child.name
                    if (name.startsWith(".")) continue
                    if (child.isDirectory) {
                        if (depth + 1 <= maxDepth && !name.equals("Android", ignoreCase = true)) {
                            queue.add(child to depth + 1)
                        }
                    } else if (child.isFile && isSupportedAudio(name) && child.length() > 1024L) {
                        count++
                        if (count >= maxFiles) return -1
                    }
                }
            }
            return count
        }

        fun findSidecar(file: File): File? {
            val parent = file.parentFile ?: return null
            val base = file.nameWithoutExtension
            val lower = File(parent, "$base.lrc")
            if (lower.isFile && lower.length() > 0) return lower
            return parent.listFiles()?.firstOrNull {
                it.isFile && it.length() > 0 && it.name.equals("$base.lrc", ignoreCase = true)
            }
        }
    }
}
