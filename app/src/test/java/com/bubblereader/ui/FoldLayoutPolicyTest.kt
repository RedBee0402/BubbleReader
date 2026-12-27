package com.bubblereader.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldLayoutPolicyTest {
    @Test
    fun fold8InnerLandscapeIsWideLandscapeAndTwoPane() {
        // 7.6" 4:3 inner display, 2448 x 1848 px at ~2.625 density.
        assertTrue(FoldLayoutPolicy.isWideLandscape(932f, 704f))
        assertTrue(FoldLayoutPolicy.isTwoPaneLibrary(932f, 704f))
    }

    @Test
    fun fold8InnerPortraitIsNotWideLandscape() {
        assertFalse(FoldLayoutPolicy.isWideLandscape(704f, 932f))
        assertFalse(FoldLayoutPolicy.isTwoPaneLibrary(704f, 932f))
    }

    @Test
    fun fold8CoverDisplayStaysSinglePane() {
        // 5.5" 10:16 cover display, 1248 x 1972 px at ~2.75 density.
        assertFalse(FoldLayoutPolicy.isWideLandscape(454f, 717f))
        assertFalse(FoldLayoutPolicy.isTwoPaneLibrary(454f, 717f))
    }

    @Test
    fun largePortraitTabletUsesTwoPane() {
        assertFalse(FoldLayoutPolicy.isWideLandscape(1200f, 1600f))
        assertTrue(FoldLayoutPolicy.isTwoPaneLibrary(1200f, 1600f))
    }

    @Test
    fun gridColumnsAdaptToAvailableWidth() {
        assertEquals(2, FoldLayoutPolicy.libraryGridColumns(422f))
        assertEquals(2, FoldLayoutPolicy.libraryGridColumns(434f))
        assertEquals(3, FoldLayoutPolicy.libraryGridColumns(656f))
        assertEquals(4, FoldLayoutPolicy.libraryGridColumns(800f))
        assertEquals(4, FoldLayoutPolicy.libraryGridColumns(952f))
        assertEquals(5, FoldLayoutPolicy.libraryGridColumns(1200f))
    }

    @Test
    fun compactDetailIsUsedOnShortFoldableLandscape() {
        assertTrue(FoldLayoutPolicy.shouldUseCompactDetailPane(570f))
        assertFalse(FoldLayoutPolicy.shouldUseCompactDetailPane(820f))
    }

    @Test
    fun webtoonStripIsCappedOnWideWindowsButHonoursUserPaddingOnPhones() {
        assertEquals(0f, FoldLayoutPolicy.effectiveWebtoonSidePadding(454f, 0f), 0.0001f)
        assertEquals(0.24f, FoldLayoutPolicy.effectiveWebtoonSidePadding(454f, 0.24f), 0.0001f)

        val innerPortrait = FoldLayoutPolicy.effectiveWebtoonSidePadding(704f, 0f)
        assertTrue(innerPortrait > 0f)
        assertEquals(680f, 704f * (1f - 2f * innerPortrait), 0.5f)

        val innerLandscape = FoldLayoutPolicy.effectiveWebtoonSidePadding(932f, 0f)
        assertEquals(680f, 932f * (1f - 2f * innerLandscape), 0.5f)

        val requestedOnWide = FoldLayoutPolicy.effectiveWebtoonSidePadding(932f, 0.24f)
        assertEquals(0.24f, requestedOnWide, 0.0001f)
    }

    @Test
    fun spreadPagesPairFromEvenBaseAndHandleLastOddPage() {
        assertEquals(listOf(0, 1), FoldLayoutPolicy.spreadPages(0, 21, true))
        assertEquals(listOf(4, 5), FoldLayoutPolicy.spreadPages(5, 21, true))
        assertEquals(listOf(20), FoldLayoutPolicy.spreadPages(20, 21, true))
        assertEquals(listOf(7), FoldLayoutPolicy.spreadPages(7, 21, false))
        assertEquals(emptyList<Int>(), FoldLayoutPolicy.spreadPages(0, 0, true))
    }
}
