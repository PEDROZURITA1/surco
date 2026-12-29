package com.pedro.surco.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.pedro.surco.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale

enum class ScrobbleService(val label: String) {
    NONE("Desactivado"),
    LASTFM("Last.fm"),
    LISTENBRAINZ("ListenBrainz"),
}

data class ScrobbleSettings(
    val service: ScrobbleService = ScrobbleService.NONE,
    val lastFmUsername: String = "",
    val lastFmPassword: String = "",
    val lastFmApiKey: String = "",
    val lastFmApiSecret: String = "",
    val lastFmSessionKey: String = "",
    val listenBrainzToken: String = "",
) {
    val ready: Boolean
        get() = when (service) {
            ScrobbleService.NONE -> false
            ScrobbleService.LASTFM -> lastFmSessionKey.isNotBlank() && lastFmApiKey.isNotBlank() && lastFmApiSecret.isNotBlank()
            ScrobbleService.LISTENBRAINZ -> listenBrainzToken.isNotBlank()
        }
}

data class ScrobbleEntry(
    val artist: String = "",
    val track: String = "",
    val album: String = "",
    val durationSec: Int = 0,
    val timestampSec: Long = 0L,
)

private data class ScrobbleBackup(
    val settings: ScrobbleSettings = ScrobbleSettings(),
    val pending: List<ScrobbleEntry> = emptyList(),
)

/** Firma y parámetros de Last.fm; separados de la red para poder probarlos en JVM. */
object LastFm {
    const val API_URL = "https://ws.audioscrobbler.com/2.0/"

    /** Firma oficial: MD5 de los parámetros ordenados por clave (clave+valor) seguidos del secreto. */
    fun sign(params: Map<String, String>, secret: String): String {
        val payload = buildString {
            params.keys.filter { it != "format" && it != "callback" }.sorted().forEach { key ->
                append(key).append(params[key].orEmpty())
            }
            append(secret)
        }
        return md5Hex(payload)
    }

    fun authParams(username: String, password: String, apiKey: String, secret: String): Map<String, String> {
        val params = linkedMapOf(
            "method" to "auth.getMobileSession",
            "username" to username,
            "password" to password,
            "api_key" to apiKey,
        )
        params["api_sig"] = sign(params, secret)
        params["format"] = "json"
        return params
    }

    fun scrobbleParams(entries: List<ScrobbleEntry>, sessionKey: String, apiKey: String, secret: String): Map<String, String> {
        val params = linkedMapOf(
            "method" to "track.scrobble",
            "api_key" to apiKey,
            "sk" to sessionKey,
        )
        entries.forEachIndexed { index, entry ->
            params["artist[$index]"] = entry.artist
            params["track[$index]"] = entry.track
            params["timestamp[$index]"] = entry.timestampSec.toString()
            if (entry.album.isNotBlank()) params["album[$index]"] = entry.album
            if (entry.durationSec > 0) params["duration[$index]"] = entry.durationSec.toString()
        }
        params["api_sig"] = sign(params, secret)
        params["format"] = "json"
        return params
    }

    private fun md5Hex(text: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Scrobbling opcional a ListenBrainz o Last.fm. Los envíos fallidos se guardan en una cola
 * persistente y se reintentan en la siguiente reproducción o al pulsar «Enviar pendientes ahora».
 */
class ScrobbleRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("surco_scrobble", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val flushMutex = Mutex()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<ScrobbleSettings> = _settings.asStateFlow()

    private val _pending = MutableStateFlow(loadPending())
    val pending: StateFlow<List<ScrobbleEntry>> = _pending.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    fun update(transform: (ScrobbleSettings) -> ScrobbleSettings) {
        val next = transform(_settings.value)
        if (next == _settings.value) return
        _settings.value = next
        prefs.edit()
            .putString(KEY_SERVICE, next.service.name)
            .putString(KEY_LASTFM_USER, next.lastFmUsername)
            .putString(KEY_LASTFM_PASSWORD, next.lastFmPassword)
            .putString(KEY_LASTFM_API_KEY, next.lastFmApiKey)
            .putString(KEY_LASTFM_API_SECRET, next.lastFmApiSecret)
            .putString(KEY_LASTFM_SESSION, next.lastFmSessionKey)
            .putString(KEY_LISTENBRAINZ_TOKEN, next.listenBrainzToken)
            .apply()
    }

    fun clearStatus() {
        _status.value = null
    }

    /** Inicia sesión en Last.fm con usuario y contraseña y guarda la clave de sesión. */
    fun authenticateLastFm() {
        val s = _settings.value
        if (s.lastFmUsername.isBlank() || s.lastFmPassword.isBlank() || s.lastFmApiKey.isBlank() || s.lastFmApiSecret.isBlank()) {
            _status.value = "Completa usuario, contraseña, clave y secreto de API."
            return
        }
        _status.value = "Conectando con Last.fm…"
        scope.launch {
            val result = runCatching {
                val response = postForm(LastFm.API_URL, LastFm.authParams(s.lastFmUsername, s.lastFmPassword, s.lastFmApiKey, s.lastFmApiSecret))
                val json = JsonParser.parseString(response).asJsonObject
                if (json.has("error")) error(json.get("error").asString + ": " + json.get("message")?.asString.orEmpty())
                json.getAsJsonObject("session").get("key").asString
            }
            result.onSuccess { key ->
                update { it.copy(lastFmSessionKey = key) }
                _status.value = "Sesión de Last.fm iniciada como ${_settings.value.lastFmUsername}."
            }.onFailure { error ->
                _status.value = "Last.fm: ${error.message ?: "no se pudo iniciar sesión"}"
            }
        }
    }

    fun validateListenBrainz() {
        val token = _settings.value.listenBrainzToken.trim()
        if (token.isBlank()) {
            _status.value = "Escribe tu token de ListenBrainz."
            return
        }
        _status.value = "Comprobando token…"
        scope.launch {
            val result = runCatching {
                val conn = (URL("https://api.listenbrainz.org/1/validate-token").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("Authorization", "Token $token")
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code !in 200..299) error("HTTP $code")
                val json = JsonParser.parseString(body).asJsonObject
                if (!json.get("valid").asBoolean) error("token no válido")
                json.get("user_name")?.asString?.takeIf { it.isNotBlank() } ?: "usuario"
            }
            result.onSuccess { user -> _status.value = "ListenBrainz conectado como $user." }
                .onFailure { _status.value = "ListenBrainz: ${it.message ?: "no se pudo validar el token"}" }
        }
    }

    /** Encola una reproducción si el servicio está activo y listo. */
    fun onTrackPlayed(track: Track, playedAtMs: Long) {
        if (!_settings.value.ready) return
        val entry = ScrobbleEntry(
            artist = track.artist,
            track = track.title,
            album = track.album.takeIf { it != UNKNOWN_ALBUM }.orEmpty(),
            durationSec = (track.durationMs / 1000L).toInt().coerceAtLeast(0),
            timestampSec = playedAtMs / 1000L,
        )
        val next = (_pending.value + entry).takeLast(MAX_PENDING)
        _pending.value = next
        persistPending(next)
        flush()
    }

    fun flush() {
        scope.launch {
            flushMutex.withLock {
                val settings = _settings.value
                if (!settings.ready) return@withLock
                while (true) {
                    val batch = _pending.value.take(BATCH)
                    if (batch.isEmpty()) return@withLock
                    val outcome = runCatching { submit(settings, batch) }
                    if (outcome.isSuccess) {
                        val remaining = _pending.value.drop(batch.size)
                        _pending.value = remaining
                        persistPending(remaining)
                        _status.value = "Enviadas ${batch.size} reproducciones a ${settings.service.label}."
                    } else {
                        _status.value = "${settings.service.label}: ${outcome.exceptionOrNull()?.message ?: "error de red"}. Quedan ${_pending.value.size} en cola."
                        return@withLock
                    }
                }
            }
        }
    }

    private fun submit(settings: ScrobbleSettings, batch: List<ScrobbleEntry>) {
        when (settings.service) {
            ScrobbleService.NONE -> Unit
            ScrobbleService.LISTENBRAINZ -> {
                val payload = buildString {
                    append("{\"listen_type\":\"import\",\"payload\":[")
                    batch.forEachIndexed { index, entry ->
                        if (index > 0) append(',')
                        append("{\"listened_at\":").append(entry.timestampSec)
                        append(",\"track_metadata\":{\"artist_name\":").append(jsonString(entry.artist))
                        append(",\"track_name\":").append(jsonString(entry.track))
                        if (entry.album.isNotBlank()) append(",\"release_name\":").append(jsonString(entry.album))
                        append("}}")
                    }
                    append("]}")
                }
                postJson(
                    "https://api.listenbrainz.org/1/submit-listens",
                    payload,
                    mapOf("Authorization" to "Token ${settings.listenBrainzToken.trim()}"),
                )
            }
            ScrobbleService.LASTFM -> {
                val response = postForm(
                    LastFm.API_URL,
                    LastFm.scrobbleParams(batch, settings.lastFmSessionKey, settings.lastFmApiKey, settings.lastFmApiSecret),
                )
                val json = JsonParser.parseString(response).asJsonObject
                if (json.has("error")) error(json.get("message")?.asString ?: "error ${json.get("error")}")
            }
        }
    }

    private fun postForm(url: String, params: Map<String, String>): String {
        val body = params.entries.joinToString("&") { (key, value) ->
            URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
        }
        return post(url, body, "application/x-www-form-urlencoded")
    }

    private fun postJson(url: String, json: String, headers: Map<String, String>): String =
        post(url, json, "application/json", headers)

    private fun post(url: String, body: String, contentType: String, headers: Map<String, String> = emptyMap()): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("User-Agent", "Surco/${BuildConfig.VERSION_NAME} (Android)")
            headers.forEach { (key, value) -> setRequestProperty(key, value) }
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("HTTP $code ${text.take(120)}".trim())
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun jsonString(value: String): String = gson.toJson(value)

    fun exportState(): String = gson.toJson(ScrobbleBackup(_settings.value, _pending.value))

    fun importState(json: String): Boolean = runCatching {
        val backup = gson.fromJson(json, ScrobbleBackup::class.java) ?: return false
        val s = backup.settings
        val clean = ScrobbleSettings(
            service = s.service,
            lastFmUsername = s.lastFmUsername.orEmpty(),
            lastFmPassword = s.lastFmPassword.orEmpty(),
            lastFmApiKey = s.lastFmApiKey.orEmpty(),
            lastFmApiSecret = s.lastFmApiSecret.orEmpty(),
            lastFmSessionKey = s.lastFmSessionKey.orEmpty(),
            listenBrainzToken = s.listenBrainzToken.orEmpty(),
        )
        _settings.value = clean
        prefs.edit()
            .putString(KEY_SERVICE, clean.service.name)
            .putString(KEY_LASTFM_USER, clean.lastFmUsername)
            .putString(KEY_LASTFM_PASSWORD, clean.lastFmPassword)
            .putString(KEY_LASTFM_API_KEY, clean.lastFmApiKey)
            .putString(KEY_LASTFM_API_SECRET, clean.lastFmApiSecret)
            .putString(KEY_LASTFM_SESSION, clean.lastFmSessionKey)
            .putString(KEY_LISTENBRAINZ_TOKEN, clean.listenBrainzToken)
            .apply()
        true
    }.getOrDefault(false)

    private fun loadSettings(): ScrobbleSettings = ScrobbleSettings(
        service = runCatching { ScrobbleService.valueOf(prefs.getString(KEY_SERVICE, ScrobbleService.NONE.name) ?: ScrobbleService.NONE.name) }
            .getOrDefault(ScrobbleService.NONE),
        lastFmUsername = prefs.getString(KEY_LASTFM_USER, "").orEmpty(),
        lastFmPassword = prefs.getString(KEY_LASTFM_PASSWORD, "").orEmpty(),
        lastFmApiKey = prefs.getString(KEY_LASTFM_API_KEY, "").orEmpty(),
        lastFmApiSecret = prefs.getString(KEY_LASTFM_API_SECRET, "").orEmpty(),
        lastFmSessionKey = prefs.getString(KEY_LASTFM_SESSION, "").orEmpty(),
        listenBrainzToken = prefs.getString(KEY_LISTENBRAINZ_TOKEN, "").orEmpty(),
    )

    private fun loadPending(): List<ScrobbleEntry> {
        val raw = prefs.getString(KEY_PENDING, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<ScrobbleEntry>>() {}.type
            gson.fromJson<List<ScrobbleEntry>>(raw, type)?.filterNotNull().orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun persistPending(list: List<ScrobbleEntry>) {
        prefs.edit().putString(KEY_PENDING, gson.toJson(list)).apply()
    }

    companion object {
        private const val MAX_PENDING = 500
        private const val BATCH = 25
        private const val KEY_SERVICE = "service"
        private const val KEY_LASTFM_USER = "lastfm_user"
        private const val KEY_LASTFM_PASSWORD = "lastfm_password"
        private const val KEY_LASTFM_API_KEY = "lastfm_api_key"
        private const val KEY_LASTFM_API_SECRET = "lastfm_api_secret"
        private const val KEY_LASTFM_SESSION = "lastfm_session"
        private const val KEY_LISTENBRAINZ_TOKEN = "listenbrainz_token"
        private const val KEY_PENDING = "pending"
    }
}
