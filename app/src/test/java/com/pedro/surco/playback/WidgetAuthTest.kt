package com.pedro.surco.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetAuthTest {

    @Test
    fun tokenOnlyMatchesItself() {
        val token = "a".repeat(64)
        assertTrue(WidgetAuth.tokenMatches(token, token))
        assertFalse(WidgetAuth.tokenMatches(token, token.dropLast(1) + "b"))
        assertFalse(WidgetAuth.tokenMatches(token, null))
        assertFalse(WidgetAuth.tokenMatches(token, ""))
        assertFalse(WidgetAuth.tokenMatches(null, token))
        assertFalse(WidgetAuth.tokenMatches("", ""))
    }

    @Test
    fun onlyWidgetActionsAreAccepted() {
        assertTrue(WidgetAuth.isWidgetAction(WidgetAuth.ACTION_TOGGLE))
        assertTrue(WidgetAuth.isWidgetAction(WidgetAuth.ACTION_NEXT))
        assertTrue(WidgetAuth.isWidgetAction(WidgetAuth.ACTION_PREVIOUS))
        assertFalse(WidgetAuth.isWidgetAction("androidx.media3.session.MediaSessionService"))
        assertFalse(WidgetAuth.isWidgetAction(null))
    }
}
