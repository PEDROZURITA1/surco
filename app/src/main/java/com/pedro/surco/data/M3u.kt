package com.pedro.surco.data

import java.util.Locale

data class M3uEntry(
    val path: String,
    val title: String? = null,
    val durationSec: Long? = null,
)

/** Lectura y escritura de listas M3U/M3U8 (rutas locales, relativas o absolutas). */
object M3u {

    fun parse(text: String, baseDir: String?): List<M3uEntry> {
        val entries = mutableListOf<M3uEntry>()
        var pendingTitle: String? = null
        var pendingDuration: Long? = null
        for (raw in text.replace("\uFEFF", "").lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                    val rest = line.substringAfter(':')
                    val duration = rest.substringBefore(',').trim().toLongOrNull()
                    val title = rest.substringAfter(',', "").trim().ifEmpty { null }
                    pendingDuration = duration?.takeIf { it >= 0 }
                    pendingTitle = title
                }
                continue
            }
            entries += M3uEntry(resolvePath(line, baseDir), pendingTitle, pendingDuration)
            pendingTitle = null
            pendingDuration = null
        }
        return entries
    }

    /**
     * Recompone una lista M3U que llegó aplanada en una sola línea, por ejemplo al pegarla en
     * un campo de texto que cambia los saltos de línea por espacios. Solo actúa si no hay
     * saltos y el texto contiene marcas de lista; inserta un salto antes de cada #EXTINF y de
     * cada enlace http(s).
     */
    fun reflowFlattened(text: String): String {
        if ('\n' in text || '\r' in text) return text
        if (!text.startsWith("#EXTM3U", ignoreCase = true) && !text.contains("#EXTINF", ignoreCase = true)) {
            return text
        }
        val out = StringBuilder(text.length + 16)
        for (i in text.indices) {
            val atMarker = text.regionMatches(i, "#EXTINF", 0, 7, ignoreCase = true) ||
                text.regionMatches(i, "http://", 0, 7, ignoreCase = true) ||
                text.regionMatches(i, "https://", 0, 8, ignoreCase = true)
            if (i > 0 && atMarker && out.isNotEmpty() && out.last() != '\n') out.append('\n')
            out.append(text[i])
        }
        return out.toString()
    }

    fun resolvePath(raw: String, baseDir: String?): String {
        val clean = raw.replace('\\', '/').trim()
        return when {
            clean.startsWith("file://", ignoreCase = true) -> clean.substring(7)
            clean.startsWith("/") || Regex("^[A-Za-z]:/").containsMatchIn(clean) -> clean
            baseDir.isNullOrBlank() -> clean
            else -> "$baseDir/$clean".replace(Regex("/+"), "/")
        }
    }

    /** Empareja las entradas con la biblioteca: primero por ruta y después por nombre de archivo. */
    fun matchTracks(entries: List<M3uEntry>, tracks: List<Track>): List<Track> {
        val byPath = tracks.associateBy { normalizePath(it.path) }
        val byName = tracks.groupBy { it.fileName.lowercase(Locale.ROOT) }
        val result = mutableListOf<Track>()
        val used = HashSet<String>()
        for (entry in entries) {
            val norm = normalizePath(entry.path)
            var track = byPath[norm]
            if (track == null || track.id in used) {
                val name = norm.substringAfterLast('/').lowercase(Locale.ROOT)
                val folder = norm.substringBeforeLast('/', "")
                val candidates = byName[name].orEmpty().filter { it.id !in used }
                track = candidates.firstOrNull { folder.isNotEmpty() && normalizePath(it.folderPath).endsWith(folder) }
                    ?: candidates.firstOrNull()
            }
            if (track != null && used.add(track.id)) result.add(track)
        }
        return result
    }

    /** Genera el texto M3U; si las pistas cuelgan de [baseDir], guarda rutas relativas. */
    fun build(tracks: List<Track>, baseDir: String?): String = buildString {
        appendLine("#EXTM3U")
        for (track in tracks) {
            val seconds = (track.durationMs / 1000).coerceAtLeast(0)
            appendLine("#EXTINF:$seconds,${track.artist} - ${track.title}")
            val relative = baseDir != null && track.path.startsWith("$baseDir/")
            appendLine(if (relative) track.path.removePrefix("$baseDir/") else track.path)
        }
    }

    private fun normalizePath(path: String): String =
        path.replace('\\', '/').replace(Regex("/+"), "/").trimEnd('/')
}
