package com.pedro.surco.playback

/** Línea de letra que suena ahora mismo; la lee el proveedor de la notificación multimedia. */
object LyricsNotificationBus {
    @Volatile
    var currentLine: String? = null
}
