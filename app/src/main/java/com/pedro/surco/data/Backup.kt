package com.pedro.surco.data

import com.google.gson.GsonBuilder
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.abs

data class BackupTrackRef(
    val id: String = "",
    val fileName: String = "",
    val folderName: String = "",
    val title: String = "",
    val artist: String = "",
    val durationMs: Long = 0L,
)

data class BackupPayload(
    val version: Int = 1,
    val createdAt: Long = 0L,
    val appVersion: String = "",
    val tracks: List<BackupTrackRef> = emptyList(),
    val collectionsJson: String = "",
    val equalizerJson: String? = null,
    val audioFxJson: String? = null,
    val settingsJson: String? = null,
    val scrobbleJson: String? = null,
    /** Cola pendiente de reproducción del dispositivo origen, con IDs a remapear al importar. */
    val playbackQueue: SavedPlayback? = null,
)

/**
 * Copia de seguridad en ZIP con un único JSON: colecciones, ajustes, ecualizador, efectos,
 * scrobbling y una tabla de pistas (nombre de archivo, carpeta, título, artista, duración)
 * para volver a enlazar los IDs cuando la biblioteca vive en otra ruta o en otro teléfono.
 */
object BackupManager {
    const val ENTRY_NAME = "surco-backup.json"
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun writeZip(payload: BackupPayload, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(ENTRY_NAME))
            zip.write(gson.toJson(payload).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    /** Tope de tamaño del JSON descomprimido: evita que un ZIP malicioso agote la memoria. */
    private const val MAX_JSON_BYTES = 8 * 1024 * 1024

    /** Tope de referencias de pista: ninguna biblioteca real entra en 8 MB con más filas. */
    const val MAX_TRACK_REFS = 100_000

    fun readZip(input: InputStream): BackupPayload? = runCatching {
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name == ENTRY_NAME) {
                    val bytes = readLimited(zip, MAX_JSON_BYTES) ?: return@use null
                    val payload = gson.fromJson(String(bytes, Charsets.UTF_8), BackupPayload::class.java)
                    return@use payload?.takeIf { it.tracks.size <= MAX_TRACK_REFS }
                }
                entry = zip.nextEntry
            }
            null
        }
    }.getOrNull()

    private fun readLimited(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    fun buildPayload(
        appVersion: String,
        tracks: List<Track>,
        collectionsJson: String,
        equalizerJson: String?,
        audioFxJson: String?,
        settingsJson: String?,
        scrobbleJson: String?,
        playbackQueue: SavedPlayback? = null,
    ): BackupPayload = BackupPayload(
        version = 1,
        createdAt = System.currentTimeMillis(),
        appVersion = appVersion,
        tracks = tracks.map { BackupTrackRef(it.id, it.fileName, it.folderName, it.title, it.artist, it.durationMs) },
        collectionsJson = collectionsJson,
        equalizerJson = equalizerJson,
        audioFxJson = audioFxJson,
        settingsJson = settingsJson,
        scrobbleJson = scrobbleJson,
        playbackQueue = playbackQueue,
    )

    /**
     * Mapa id-guardado → id-actual. Prioridad: misma carpeta y archivo; archivo único con ese
     * nombre; y por último título, artista y duración a menos de dos segundos.
     */
    fun buildIdRemap(refs: List<BackupTrackRef>, currentTracks: List<Track>): Map<String, String> {
        val remap = HashMap<String, String>()
        val used = HashSet<String>()
        val byFolderFile = currentTracks.groupBy { key(it.folderName, it.fileName) }
        val byFile = currentTracks.groupBy { it.fileName.lowercase(Locale.ROOT) }
        val byTitle = currentTracks.groupBy { normalizeForSearch(it.title) + "|" + normalizeForSearch(it.artist) }
        val pending = mutableListOf<BackupTrackRef>()
        for (ref in refs) {
            val candidate = byFolderFile[key(ref.folderName, ref.fileName)].orEmpty().firstOrNull { it.id !in used }
            if (candidate != null) {
                remap[ref.id] = candidate.id
                used.add(candidate.id)
            } else {
                pending.add(ref)
            }
        }
        for (ref in pending) {
            val candidates = byFile[ref.fileName.lowercase(Locale.ROOT)].orEmpty().filter { it.id !in used }
            if (candidates.size == 1) {
                remap[ref.id] = candidates[0].id
                used.add(candidates[0].id)
                continue
            }
            val byMeta = byTitle[normalizeForSearch(ref.title) + "|" + normalizeForSearch(ref.artist)].orEmpty()
                .filter { it.id !in used && abs(it.durationMs - ref.durationMs) <= 2000L }
            if (byMeta.size == 1) {
                remap[ref.id] = byMeta[0].id
                used.add(byMeta[0].id)
            }
        }
        return remap
    }

    fun countMatched(refs: List<BackupTrackRef>, remap: Map<String, String>): Int = refs.count { it.id in remap }

    /**
     * Traduce los IDs de una cola guardada y recoloca el índice en la pista que ocupaba ese
     * hueco. Si la pista actual se perdió en el remapeo, el índice cae en su sitio más cercano.
     */
    fun remapSavedQueue(queue: SavedQueue, remap: Map<String, String>?): SavedQueue {
        val original = (queue.trackIds as List<String>?).orEmpty()
        val mapped = original.mapNotNull { id -> if (remap == null) id else remap[id] }
        val currentMapped = queue.index.let { idx ->
            original.getOrNull(idx)?.let { id -> if (remap == null) id else remap[id] }
        }
        val newIndex = currentMapped?.let { mapped.indexOf(it) }?.takeIf { it >= 0 } ?: 0
        return queue.copy(
            trackIds = mapped,
            index = newIndex.coerceIn(0, (mapped.size - 1).coerceAtLeast(0)),
            positionMs = queue.positionMs.coerceAtLeast(0L),
        )
    }

    /** Igual que [remapSavedQueue] para la cola pendiente de reproducción del servicio. */
    fun remapSavedPlayback(saved: SavedPlayback, remap: Map<String, String>?): SavedPlayback {
        val original = (saved.queueIds as List<String>?).orEmpty()
        val mapped = original.mapNotNull { id -> if (remap == null) id else remap[id] }
        val currentMapped = saved.index.let { idx ->
            original.getOrNull(idx)?.let { id -> if (remap == null) id else remap[id] }
        }
        val newIndex = currentMapped?.let { mapped.indexOf(it) }?.takeIf { it >= 0 } ?: 0
        return saved.copy(
            queueIds = mapped,
            index = newIndex.coerceIn(0, (mapped.size - 1).coerceAtLeast(0)),
            positionMs = saved.positionMs.coerceAtLeast(0L),
        )
    }

    /** Las copias nuevas no llevan credenciales; las antiguas sí y requieren confirmación. */
    fun containsScrobbleCredentials(payload: BackupPayload): Boolean =
        payload.scrobbleJson?.takeIf { it.isNotBlank() }
            ?.let { ScrobbleBackupCodec.containsCredentials(it) } == true

    private fun key(folder: String, file: String): String =
        folder.lowercase(Locale.ROOT) + "/" + file.lowercase(Locale.ROOT)
}
