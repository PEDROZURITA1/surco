package com.pedro.surco.data

import java.util.Locale

/** Datos de la biblioteca que necesitan las listas inteligentes para evaluar sus reglas. */
data class SmartContext(
    val favorites: Set<String> = emptySet(),
    val ratings: Map<String, Int> = emptyMap(),
    val playCounts: Map<String, Int> = emptyMap(),
    val lastPlayedMs: Map<String, Long> = emptyMap(),
)

object SmartPlaylists {

    fun operatorsFor(field: SmartField): List<SmartOp> = when {
        field.boolean -> listOf(SmartOp.EQUALS, SmartOp.NOT_EQUALS)
        field.numeric -> listOf(SmartOp.GREATER_EQ, SmartOp.LESS_EQ, SmartOp.EQUALS, SmartOp.NOT_EQUALS)
        else -> listOf(SmartOp.CONTAINS, SmartOp.NOT_CONTAINS, SmartOp.EQUALS, SmartOp.NOT_EQUALS)
    }

    fun defaultRule(field: SmartField = SmartField.GENRE): SmartRule = when {
        field.boolean -> SmartRule(field, SmartOp.EQUALS, "true")
        field.numeric -> SmartRule(field, SmartOp.GREATER_EQ, if (field == SmartField.YEAR) "2000" else "1")
        else -> SmartRule(field, SmartOp.CONTAINS, "")
    }

    fun evaluate(tracks: List<Track>, smart: SmartPlaylist, context: SmartContext): List<Track> {
        if (smart.rules.isEmpty()) return emptyList()
        val matched = tracks.filter { track -> matches(track, smart, context) }
        return if (smart.limit > 0) matched.take(smart.limit) else matched
    }

    private fun matches(track: Track, smart: SmartPlaylist, context: SmartContext): Boolean {
        return if (smart.matchAll) smart.rules.all { rule(it, track, context) }
        else smart.rules.any { rule(it, track, context) }
    }

    private fun rule(rule: SmartRule, track: Track, context: SmartContext): Boolean {
        val field = rule.field
        return when {
            field.boolean -> {
                val expected = rule.value.trim().lowercase(Locale.ROOT) in setOf("true", "1", "sí", "si", "yes")
                val actual = when (field) {
                    SmartField.FAVORITE -> track.id in context.favorites
                    SmartField.HIRES -> track.isHiRes
                    SmartField.NEVER_PLAYED -> (context.playCounts[track.id] ?: 0) == 0
                    else -> false
                }
                if (rule.op == SmartOp.NOT_EQUALS) actual != expected else actual == expected
            }
            field.numeric -> numericRule(rule, numericValue(field, track, context))
            else -> textRule(rule, textValue(field, track))
        }
    }

    private fun numericRule(rule: SmartRule, actual: Double?): Boolean {
        if (actual == null) return false
        val target = rule.value.trim().replace(',', '.').toDoubleOrNull() ?: return false
        return when (rule.op) {
            SmartOp.GREATER_EQ -> actual >= target
            SmartOp.LESS_EQ -> actual <= target
            SmartOp.EQUALS -> kotlin.math.abs(actual - target) < 1e-6
            SmartOp.NOT_EQUALS -> kotlin.math.abs(actual - target) >= 1e-6
            SmartOp.CONTAINS -> actual.toString().contains(target.toString())
            SmartOp.NOT_CONTAINS -> !actual.toString().contains(target.toString())
        }
    }

    private fun textRule(rule: SmartRule, actual: String): Boolean {
        val value = normalizeForSearch(rule.value)
        val text = normalizeForSearch(actual)
        return when (rule.op) {
            SmartOp.CONTAINS -> text.contains(value)
            SmartOp.NOT_CONTAINS -> !text.contains(value)
            SmartOp.EQUALS -> text == value
            SmartOp.NOT_EQUALS -> text != value
            SmartOp.GREATER_EQ, SmartOp.LESS_EQ -> text == value
        }
    }

    private fun numericValue(field: SmartField, track: Track, context: SmartContext): Double? = when (field) {
        SmartField.YEAR -> track.year?.toDouble()
        SmartField.RATING -> (context.ratings[track.id] ?: 0).toDouble()
        SmartField.PLAY_COUNT -> (context.playCounts[track.id] ?: 0).toDouble()
        SmartField.DURATION_MIN -> track.durationMs / 60_000.0
        else -> null
    }

    private fun textValue(field: SmartField, track: Track): String = when (field) {
        SmartField.TITLE -> track.title
        SmartField.ARTIST -> track.artist
        SmartField.ALBUM -> track.album
        SmartField.GENRE -> track.genre.orEmpty()
        SmartField.FORMAT -> track.format
        SmartField.FOLDER -> track.folderName.ifBlank { track.folderPath }
        else -> ""
    }

    /** Descripción legible de una regla, por ejemplo «Género contiene jazz». */
    fun describe(rule: SmartRule): String {
        val value = if (rule.field.boolean) {
            val yes = rule.value.trim().lowercase(Locale.ROOT) in setOf("true", "1", "sí", "si", "yes")
            if (yes) "sí" else "no"
        } else rule.value
        return "${rule.field.label} ${rule.op.label} $value".trim()
    }

    fun describe(smart: SmartPlaylist): String {
        if (smart.rules.isEmpty()) return "Sin reglas"
        return smart.rules.joinToString(if (smart.matchAll) " · " else " o ") { describe(it) }
    }
}

object MixBuilder {
    private const val MAX_MIX = 30

    fun build(
        tracks: List<Track>,
        favorites: List<String>,
        playCounts: Map<String, Int>,
        lastPlayedMs: Map<String, Long>,
        dateAddedMs: Map<String, Long>,
        nowMs: Long,
    ): List<Mix> {
        val byId = tracks.associateBy { it.id }
        val favoriteIds = favorites.filter { it in byId }.take(MAX_MIX)

        val top = tracks.filter { (playCounts[it.id] ?: 0) > 0 }
            .sortedWith(compareByDescending<Track> { playCounts[it.id] ?: 0 }.thenBy { it.title.lowercase(Locale.ROOT) })
            .take(MAX_MIX)

        val recent = tracks.sortedWith(
            compareByDescending<Track> { dateAddedMs[it.id] ?: 0L }.thenBy { it.title.lowercase(Locale.ROOT) }
        ).take(MAX_MIX)

        val staleBefore = nowMs - 30L * 24 * 60 * 60 * 1000
        val discover = tracks.filter { track ->
            val plays = playCounts[track.id] ?: 0
            val last = lastPlayedMs[track.id]
            plays == 0 || (last != null && last < staleBefore)
        }.sortedWith(compareByDescending<Track> { (dateAddedMs[it.id] ?: 0L) }.thenBy { it.title.lowercase(Locale.ROOT) })
            .take(MAX_MIX)

        return listOf(
            Mix("favorites", "Favoritas", "Tus canciones marcadas con corazón", favoriteIds),
            Mix("top", "Más escuchadas", "Lo que más suena en Surco", top.map { it.id }),
            Mix("recent", "Recién añadidas", "Lo último que entró en tu biblioteca", recent.map { it.id }),
            Mix("discover", "Para redescubrir", "Pistas sin reproducir o que llevan un mes paradas", discover.map { it.id }),
        ).filter { it.trackIds.isNotEmpty() }
    }
}
