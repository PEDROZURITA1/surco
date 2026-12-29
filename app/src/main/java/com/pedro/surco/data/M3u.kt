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

    private val flattenedMarker = Regex("(?<=\\s)(?=#EXTM3U|#EXTINF|https?://)", RegexOption.IGNORE_CASE)
    private val structuralMarker = Regex("(?<=\\s)(?=#EXTM3U|#EXTINF)", RegexOption.IGNORE_CASE)
    private val gluedHeader = Regex("(?<=#EXTM3U)(?=#EXTINF)", RegexOption.IGNORE_CASE)
    private val spacedUrl = Regex("(?<=\\s)(?=https?://)", RegexOption.IGNORE_CASE)
    private val inlineUrl = Regex("(?<=,)(?=https?://)", RegexOption.IGNORE_CASE)

    /**
     * Recompone una lista M3U que llegó aplanada, por ejemplo al pegarla en un campo de texto
     * que cambia los saltos de línea por espacios. Trabaja línea por línea y solo toca las que
     * mezclan varias piezas: una con marcas #EXTM3U/#EXTINF precedidas de espacio (o la
     * cabecera pegada a #EXTINF), la cabecera #EXTM3U seguida de enlaces y una línea de enlaces
     * separados por espacios. Un #EXTINF normal cuyo título contenga un enlace se deja intacto.
     * El texto sin nada que recomponer se devuelve tal cual.
     */
    fun reflowFlattened(text: String): String {
        if (!text.contains("#EXTM3U", ignoreCase = true) && !text.contains("#EXTINF", ignoreCase = true)) {
            return text
        }
        var changed = false
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val rebuilt = normalized.lines().joinToString("\n") { line ->
            val split = reflowLine(line)
            if (split != line) changed = true
            split
        }
        return if (changed) rebuilt else text
    }

    private fun reflowLine(line: String): String {
        val trimmed = line.trimStart()
        if (structuralMarker.containsMatchIn(line) || (gluedHeader.containsMatchIn(line) && trimmed.startsWith("#EXTM3U", ignoreCase = true))) {
            val withMarkers = flattenedMarker.replace(gluedHeader.replace(line, "\n"), "\n")
            return inlineUrl.replace(withMarkers, "\n")
        }
        // "#EXTINF:7,https://…": el enlace pegado detrás de la coma pasa a su propia línea.
        if (trimmed.startsWith("#EXTINF:", ignoreCase = true) && inlineUrl.containsMatchIn(line)) {
            return inlineUrl.replace(line, "\n")
        }
        if (trimmed.startsWith("#EXTM3U", ignoreCase = true) && trimmed.length > 7 && trimmed[7].isWhitespace()) {
            return spacedUrl.replace(line, "\n")
        }
        val isUrlLine = trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)
        if (isUrlLine && spacedUrl.containsMatchIn(line)) {
            return spacedUrl.replace(line, "\n")
        }
        return line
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
