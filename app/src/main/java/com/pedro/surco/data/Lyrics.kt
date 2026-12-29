package com.pedro.surco.data

import java.io.File
import java.util.Locale

data class LyricWord(
    val timeMs: Long,
    val text: String,
)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
) {
    val hasWordTiming: Boolean get() = words.isNotEmpty()
}

data class ParsedLyrics(
    val lines: List<LyricLine> = emptyList(),
    val plain: String? = null,
    val synced: Boolean = false,
) {
    val isEmpty: Boolean get() = lines.isEmpty() && plain.isNullOrBlank()
    val hasWordTiming: Boolean get() = lines.any { it.hasWordTiming }

    /** Índice de la línea que suena en [positionMs], o -1 si todavía no empieza la primera. */
    fun currentLineIndex(positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var answer = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                answer = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return answer
    }

    /** Texto de la letra sin marcas de tiempo (sirve para la notificación o para editarla). */
    fun plainText(): String =
        if (synced) lines.joinToString("\n") { it.text } else plain.orEmpty()

    /** Reconstruye un LRC con las marcas de línea (sin las de palabra) para el editor. */
    fun toLrcText(): String =
        if (synced) lines.joinToString("\n") { "[${LrcEditor.formatTimestamp(it.timeMs).removeSurrounding("[", "]")}] ${it.text}" }
        else plain.orEmpty()
}

/** Divide una línea con marcas por palabra en tramos indicando cuáles ya se han cantado. */
fun lyricHighlightSegments(line: LyricLine, positionMs: Long): List<Pair<String, Boolean>> {
    if (line.words.isEmpty()) return listOf(line.text to true)
    return line.words.map { word -> word.text to (word.timeMs <= positionMs) }
}

object LyricsParser {
    private val timeTag = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val offsetTag = Regex("^\\[offset:\\s*([+-]?\\d+)]\\s*$", RegexOption.IGNORE_CASE)
    private val metadataTag = Regex("^\\[[a-zA-Z#]+:[^]]*]\\s*$")
    private val wordTimeTag = Regex("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>")
    private val leadingTag = Regex("^\\s*(\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?]\\s*)+")

    fun parse(input: String?): ParsedLyrics {
        if (input.isNullOrBlank()) return ParsedLyrics()
        val text = input.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n').trim()
        if (text.isEmpty()) return ParsedLyrics()

        var offsetMs = 0L
        val timed = mutableListOf<LyricLine>()
        val plainLines = mutableListOf<String>()

        for (rawLine in text.lines()) {
            val line = rawLine.trimEnd()
            val trimmed = line.trim()

            val offsetMatch = offsetTag.matchEntire(trimmed)
            if (offsetMatch != null) {
                offsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                continue
            }

            val matches = timeTag.findAll(line).toList()
            if (matches.isNotEmpty() && line.substring(0, matches.first().range.first).isBlank()) {
                val afterTags = line.substring(matches.last().range.last + 1)
                val words = parseWords(afterTags)
                val lyric = if (words.isNotEmpty()) words.joinToString("") { it.text }.trim() else wordTimeTag.replace(afterTags, "").trim()
                for (match in matches) {
                    val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                    val fraction = match.groupValues[3]
                    val fractionMs = when (fraction.length) {
                        0 -> 0L
                        1 -> (fraction.toLongOrNull() ?: 0L) * 100L
                        2 -> (fraction.toLongOrNull() ?: 0L) * 10L
                        else -> fraction.take(3).toLongOrNull() ?: 0L
                    }
                    val time = minutes * 60_000L + seconds * 1_000L + fractionMs
                    timed.add(LyricLine(time, lyric, words))
                }
            } else {
                if (trimmed.isEmpty()) {
                    if (plainLines.isNotEmpty() && plainLines.last().isNotEmpty()) plainLines.add("")
                    continue
                }
                if (metadataTag.matches(trimmed)) continue
                plainLines.add(trimmed)
            }
        }

        val plain = plainLines.joinToString("\n").trim().ifEmpty { null }
        if (timed.isEmpty()) {
            return ParsedLyrics(plain = plain, synced = false)
        }

        val normalized = timed
            .map { line ->
                line.copy(
                    timeMs = (line.timeMs - offsetMs).coerceAtLeast(0L),
                    words = line.words.map { it.copy(timeMs = (it.timeMs - offsetMs).coerceAtLeast(0L)) },
                )
            }
            .sortedBy { it.timeMs }
        return ParsedLyrics(lines = normalized, plain = plain, synced = true)
    }

    /** Extrae los tramos cantados de una línea mejorada: <mm:ss.xx>palabra<mm:ss.xx>palabra. */
    private fun parseWords(afterTags: String): List<LyricWord> {
        val matches = wordTimeTag.findAll(afterTags).toList()
        if (matches.isEmpty()) return emptyList()
        val prefix = afterTags.substring(0, matches.first().range.first)
        val words = mutableListOf<LyricWord>()
        for ((index, match) in matches.withIndex()) {
            val nextStart = matches.getOrNull(index + 1)?.range?.first ?: afterTags.length
            val raw = afterTags.substring(match.range.last + 1, nextStart)
            val chunk = if (index == 0) prefix + raw else raw
            if (chunk.isEmpty()) continue
            val time = tagToMs(match) ?: continue
            words.add(LyricWord(time, chunk))
        }
        return words
    }

    private fun tagToMs(match: MatchResult): Long? {
        val minutes = match.groupValues[1].toLongOrNull() ?: return null
        val seconds = match.groupValues[2].toLongOrNull() ?: return null
        val fraction = match.groupValues[3]
        val fractionMs = when (fraction.length) {
            0 -> 0L
            1 -> (fraction.toLongOrNull() ?: 0L) * 100L
            2 -> (fraction.toLongOrNull() ?: 0L) * 10L
            else -> fraction.take(3).toLongOrNull() ?: 0L
        }
        return minutes * 60_000L + seconds * 1_000L + fractionMs
    }

    /** Texto de una línea sin sus marcas de tiempo iniciales ni de palabra. */
    fun stripLine(line: String): String = wordTimeTag.replace(leadingTag.replace(line, ""), "").trim()
}

/** Utilidades del editor LRC: formatear marcas y estampar la línea donde está el cursor. */
object LrcEditor {

    private val leadingTag = Regex("^\\s*(\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?]\\s*)+")

    data class StampResult(val text: String, val cursor: Int, val changed: Boolean)

    fun formatTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val centis = (safe % 1000L) / 10L
        val totalSeconds = safe / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "[%02d:%02d.%02d]", minutes, seconds, centis)
    }

    /**
     * Pone la marca de tiempo de [positionMs] al principio de la línea que contiene [cursor]
     * (sustituyendo la que tuviera) y devuelve el cursor al inicio de la línea siguiente para
     * poder marcar varias líneas seguidas.
     */
    fun stampAtCursor(text: String, cursor: Int, positionMs: Long): StampResult {
        val clamped = cursor.coerceIn(0, text.length)
        val lineStart = if (clamped == 0) 0 else text.lastIndexOf('\n', clamped - 1).let { if (it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
        val line = text.substring(lineStart, lineEnd)
        val content = line.replace(leadingTag, "").trimStart()
        if (content.isEmpty()) return StampResult(text, clamped, false)
        val newLine = "${formatTimestamp(positionMs)} $content"
        val newText = text.substring(0, lineStart) + newLine + text.substring(lineEnd)
        val beforeNext = lineStart + newLine.length
        val nextCursor = if (beforeNext < newText.length && newText[beforeNext] == '\n') beforeNext + 1 else beforeNext
        return StampResult(newText, nextCursor, true)
    }

    /** Quita todas las marcas de línea y de palabra, dejando el texto plano para volver a marcar. */
    fun clearTimestamps(text: String): String =
        text.lines().joinToString("\n") { LyricsParser.stripLine(it) }
}

object LyricsLoader {

    fun sidecarFile(track: Track): File? {
        if (track.path.isBlank()) return null
        return LibraryScanner.findSidecar(File(track.path))
    }

    fun hasAnyLyrics(track: Track): Boolean {
        // Las pistas de una hoja CUE comparten el .lrc de la imagen; hay que ver si la ventana
        // de tiempo de esa pista contiene alguna línea.
        if (track.clipStartMs != null) return !load(track).isEmpty
        return !track.embeddedLyrics.isNullOrBlank() || sidecarFile(track) != null
    }

    fun load(track: Track): ParsedLyrics {
        val start = track.clipStartMs
        val sidecar = sidecarFile(track)
        if (sidecar != null) {
            val sidecarText = runCatching { sidecar.readText(Charsets.UTF_8) }.getOrNull()
            val parsed = LyricsParser.parse(sidecarText)
            val windowed = if (start != null) windowLyrics(parsed, start, track.clipEndMs) else parsed
            if (!windowed.isEmpty) return windowed
        }
        val embedded = LyricsParser.parse(track.embeddedLyrics)
        return if (start != null) windowLyrics(embedded, start, track.clipEndMs) else embedded
    }

    /**
     * Recorta una letra con marcas de tiempo a la ventana [clipStartMs, clipEndMs) de una pista
     * CUE y desplaza sus tiempos para que empiecen en 0 al reproducir esa pista. La letra sin
     * marcas de tiempo solo se asigna a la primera pista (la que empieza en 0).
     */
    fun windowLyrics(parsed: ParsedLyrics, clipStartMs: Long, clipEndMs: Long?): ParsedLyrics {
        val start = clipStartMs.coerceAtLeast(0L)
        if (!parsed.synced) return if (start == 0L) parsed else ParsedLyrics()
        val until = clipEndMs?.takeIf { it > start } ?: Long.MAX_VALUE
        val lines = parsed.lines
            .filter { it.timeMs >= start && it.timeMs < until }
            .map { line ->
                line.copy(
                    timeMs = (line.timeMs - start).coerceAtLeast(0L),
                    words = line.words.map { it.copy(timeMs = (it.timeMs - start).coerceAtLeast(0L)) },
                )
            }
        if (start == 0L && lines.size == parsed.lines.size) return parsed
        return ParsedLyrics(lines = lines, plain = null, synced = lines.isNotEmpty())
    }

    /** Texto editable para el editor LRC: usa el .lrc existente tal cual o la letra incrustada. */
    fun editableText(track: Track): String {
        val sidecar = sidecarFile(track)
        if (sidecar != null) {
            val raw = runCatching { sidecar.readText(Charsets.UTF_8) }.getOrNull()
            if (!raw.isNullOrBlank()) return raw.trim()
        }
        val embedded = track.embeddedLyrics
        if (!embedded.isNullOrBlank()) return embedded.trim()
        return ""
    }

    fun saveSidecar(track: Track, text: String): Boolean {
        if (track.path.isBlank()) return false
        return runCatching {
            val audio = File(track.path)
            val target = File(audio.parentFile, "${audio.nameWithoutExtension}.lrc")
            target.writeText(text.trim() + "\n", Charsets.UTF_8)
            target.isFile
        }.getOrDefault(false)
    }
}
