package com.pedro.surco.playback

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Los widgets usan PendingIntent.getForegroundService contra PlaybackService para que el
 * sistema permita arrancar la reproducción en frío. Como el servicio está exportado para
 * MediaSessionService, las acciones de widget exigen un token aleatorio que solo vive en
 * las preferencias privadas de la app y viaja dentro del PendingIntent inmutable.
 */
internal object WidgetAuth {
    const val ACTION_TOGGLE = "com.pedro.surco.action.WIDGET_TOGGLE"
    const val ACTION_NEXT = "com.pedro.surco.action.WIDGET_NEXT"
    const val ACTION_PREVIOUS = "com.pedro.surco.action.WIDGET_PREVIOUS"
    const val EXTRA_TOKEN = "com.pedro.surco.extra.WIDGET_TOKEN"

    private const val PREFS = "surco_widget_auth"
    private const val KEY_TOKEN = "widget_token"
    private const val TOKEN_BYTES = 32

    private val widgetActions = setOf(ACTION_TOGGLE, ACTION_NEXT, ACTION_PREVIOUS)

    fun isWidgetAction(action: String?): Boolean = action in widgetActions

    @Synchronized
    fun token(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_TOKEN, null)
        if (!stored.isNullOrEmpty() && stored.length >= TOKEN_BYTES * 2) return stored
        val bytes = ByteArray(TOKEN_BYTES)
        SecureRandom().nextBytes(bytes)
        val value = buildString(bytes.size * 2) {
            for (b in bytes) {
                val v = b.toInt() and 0xFF
                append(HEX[v ushr 4])
                append(HEX[v and 0x0F])
            }
        }
        // Síncrono a propósito: el PendingIntent debe llevar el token ya guardado.
        prefs.edit(commit = true) { putString(KEY_TOKEN, value) }
        return value
    }

    fun isValid(context: Context, intent: Intent?): Boolean {
        val action = intent?.action ?: return false
        if (!isWidgetAction(action)) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val expected = prefs.getString(KEY_TOKEN, null)
        val provided = intent.getStringExtra(EXTRA_TOKEN)
        return tokenMatches(expected, provided)
    }

    internal fun tokenMatches(expected: String?, provided: String?): Boolean {
        if (expected.isNullOrEmpty() || provided.isNullOrEmpty()) return false
        return MessageDigest.isEqual(expected.toByteArray(Charsets.UTF_8), provided.toByteArray(Charsets.UTF_8))
    }

    private val HEX = "0123456789abcdef".toCharArray()
}
