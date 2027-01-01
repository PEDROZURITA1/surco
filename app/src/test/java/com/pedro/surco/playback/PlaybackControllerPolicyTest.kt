package com.pedro.surco.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackControllerPolicyTest {

    private val own = "com.pedro.surco"

    @Test
    fun acceptsOwnAppAndSystemOrCarControllers() {
        assertTrue(PlaybackControllerPolicy.isAllowed(own, own, false, false, false, false))
        assertTrue(PlaybackControllerPolicy.isAllowed(own, "com.android.systemui", isTrusted = true, false, false, false))
        assertTrue(PlaybackControllerPolicy.isAllowed(own, "com.android.bluetooth", isTrusted = true, false, false, false))
        assertTrue(PlaybackControllerPolicy.isAllowed(own, "com.android.car.media", false, false, automotive = true, false))
        assertTrue(PlaybackControllerPolicy.isAllowed(own, "com.google.android.projection.gearhead", false, false, false, autoCompanion = true))
        assertTrue(PlaybackControllerPolicy.isAllowed(own, own, false, mediaNotification = true, false, false))
    }

    @Test
    fun rejectsThirdPartyApps() {
        assertFalse(PlaybackControllerPolicy.isAllowed(own, "com.evil.app", false, false, false, false))
        assertFalse(PlaybackControllerPolicy.isAllowed(own, "com.pedro.surco.debug", false, false, false, false))
        assertFalse(PlaybackControllerPolicy.isAllowed(own, null, false, false, false, false))
    }

    @Test
    fun appCommandsOnlyForOwnPackage() {
        assertTrue(PlaybackControllerPolicy.canUseAppCommands(own, own))
        assertFalse(PlaybackControllerPolicy.canUseAppCommands(own, "com.google.android.projection.gearhead"))
        assertFalse(PlaybackControllerPolicy.canUseAppCommands(own, "com.evil.app"))
        assertFalse(PlaybackControllerPolicy.canUseAppCommands(own, null))
    }
}
