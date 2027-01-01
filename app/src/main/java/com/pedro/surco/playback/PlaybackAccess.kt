package com.pedro.surco.playback

/**
 * Política de acceso a la sesión de reproducción. Solo acepta a la propia app, a
 * controladores de confianza del sistema y a Android Auto/Automotive. Los comandos
 * propios (temporizador y repetición A-B) quedan reservados a la app.
 */
internal object PlaybackControllerPolicy {
    fun isAllowed(
        ownPackage: String,
        packageName: String?,
        isTrusted: Boolean,
        mediaNotification: Boolean,
        automotive: Boolean,
        autoCompanion: Boolean,
    ): Boolean =
        packageName == ownPackage || isTrusted || mediaNotification || automotive || autoCompanion

    fun canUseAppCommands(ownPackage: String, packageName: String?): Boolean =
        packageName == ownPackage
}
