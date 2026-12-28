package com.pedro.surco.data

data class CueTrack(
    val number: Int,
    val title: String?,
    val performer: String?,
    val startMs: Long,
    val file: String?,
)

data class CueSheet(
    val title: String?,
    val performer: String?,
    val genre: String?,
    val date: String?,
    val comment: String?,
    val tracks: List<CueTrack>,
)

/** Lector de hojas CUE: agrupa álbumes en una sola imagen de audio y marca el inicio de cada pista. */
object CueParser {
    private val indexRegex = Regex("^(\\d{1,3}):(\\d{1,2})[:.](\\d{1,2})$")

    fun parse(text: String): CueSheet? {
        val clean = text.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n')
        var albumTitle: String? = null
        var albumPerformer: String? = null
        var genre: String? = null
        var date: String? = null
        var comment: String? = null
        var currentFile: String? = null
        var inTrack = false
        val tracks = mutableListOf<CueTrack>()
        var number = 0
        var title: String? = null
        var performer: String? = null
        var startMs: Long? = null
        var fileForTrack: String? = null

        fun flushTrack() {
            val start = startMs
            if (inTrack && start != null) {
                tracks.add(CueTrack(number, title, performer, start, fileForTrack))
            }
            title = null
            performer = null
            startMs = null
            fileForTrack = null
        }

        for (raw in clean.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val keyword = line.substringBefore(' ').uppercase()
            val rest = line.substringAfter(' ', "").trim()
            when (keyword) {
                "REM" -> {
                    val remKey = rest.substringBefore(' ').uppercase()
                    val remValue = unquote(rest.substringAfter(' ', "").trim())
                    when (remKey) {
                        "GENRE" -> genre = remValue
                        "DATE" -> date = remValue
                        "COMMENT" -> comment = remValue
                    }
                }
                "FILE" -> {
                    flushTrack()
                    inTrack = false
                    currentFile = parseFileName(rest)
                }
                "TRACK" -> {
                    flushTrack()
                    inTrack = true
                    number = rest.substringBefore(' ').trim().toIntOrNull() ?: (tracks.size + 1)
                    fileForTrack = currentFile
                }
                "TITLE" -> {
                    if (inTrack) title = unquote(rest) else albumTitle = unquote(rest)
                }
                "PERFORMER" -> {
                    if (inTrack) performer = unquote(rest) else albumPerformer = unquote(rest)
                }
                "INDEX" -> {
                    if (inTrack) {
                        val parts = rest.split(Regex("\\s+"))
                        if (parts.size >= 2 && parts[0] == "01") {
                            startMs = parseTime(parts[1])
                        }
                    }
                }
            }
        }
        flushTrack()
        if (tracks.isEmpty()) return null
        return CueSheet(
            title = albumTitle,
            performer = albumPerformer,
            genre = genre,
            date = date,
            comment = comment,
            tracks = tracks,
        )
    }

    /** Convierte «mm:ss:ff» (75 fotogramas por segundo) a milisegundos. */
    fun parseTime(raw: String): Long? {
        val match = indexRegex.find(raw.trim()) ?: return null
        val minutes = match.groupValues[1].toLongOrNull() ?: return null
        val seconds = match.groupValues[2].toLongOrNull() ?: return null
        val frames = match.groupValues[3].toLongOrNull() ?: 0L
        if (seconds > 59L || frames > 74L) return null
        return minutes * 60_000L + seconds * 1_000L + frames * 1000L / 75L
    }

    private fun parseFileName(rest: String): String? {
        if (rest.startsWith("\"")) {
            val end = rest.indexOf('"', 1)
            if (end > 1) return rest.substring(1, end)
        }
        return rest.substringBeforeLast(' ').trim().ifEmpty { rest.trim() }.ifEmpty { null }
    }

    private fun unquote(value: String): String =
        value.removeSurrounding("\"").trim()
}
