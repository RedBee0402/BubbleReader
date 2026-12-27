package com.bubblereader.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleZoomOverlayBoundsTest {
    @Test
    fun fullViewportBoundsStayInsideSafeMargins() {
        val bounds = computeBubbleZoomOverlayBounds(
            origLeft = 100f,
            origTop = 100f,
            origWidth = 100f,
            origHeight = 60f,
            viewportWidth = 1000f,
            viewportHeight = 800f,
            preferredMagnification = 3.5f,
            safeTopPx = 50f,
            safeBottomPx = 50f,
        )

        assertEquals(350f, bounds.width, 0.01f)
        assertEquals(210f, bounds.height, 0.01f)
        assertTrue(bounds.left >= 40f - 0.01f)
        assertTrue(bounds.left + bounds.width <= 960f + 0.01f)
        assertTrue(bounds.top >= 50f - 0.01f)
        assertTrue(bounds.top + bounds.height <= 750f + 0.01f)
    }

    @Test
    fun halfViewportBoundsStayOnActiveHalfOfSpread() {
        // Right half of a 1000 x 800 spread, as used when a bubble sits on the second page.
        val bounds = computeBubbleZoomOverlayBounds(
            origLeft = 505f,
            origTop = 300f,
            origWidth = 60f,
            origHeight = 40f,
            viewportWidth = 500f,
            viewportHeight = 800f,
            preferredMagnification = 3.5f,
            safeTopPx = 50f,
            safeBottomPx = 50f,
            viewportLeft = 500f,
            viewportTop = 0f,
        )

        assertEquals(210f, bounds.width, 0.01f)
        assertEquals(140f, bounds.height, 0.01f)
        // 4% inset inside the half: 500 + 20 = 520.
        assertTrue(bounds.left >= 520f - 0.01f)
        assertTrue(bounds.left + bounds.width <= 980f + 0.01f)
        assertTrue(bounds.top >= 50f - 0.01f)
        assertTrue(bounds.top + bounds.height <= 750f + 0.01f)
    }

    @Test
    fun leftHalfBoundsStayAwayFromHinge() {
        val bounds = computeBubbleZoomOverlayBounds(
            origLeft = 430f,
            origTop = 200f,
            origWidth = 50f,
            origHeight = 50f,
            viewportWidth = 480f,
            viewportHeight = 800f,
            preferredMagnification = 3.5f,
            safeTopPx = 50f,
            safeBottomPx = 50f,
            viewportLeft = 0f,
            viewportTop = 0f,
        )

        assertTrue(bounds.left >= 0f)
        assertTrue(bounds.left + bounds.width <= 480f - 19.2f + 0.01f)
        assertTrue(bounds.top >= 50f)
    }
}
