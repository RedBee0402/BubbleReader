package com.bubblereader.ui

/**
 * Pure layout decisions for foldables such as the Galaxy Z Fold 8.
 *
 * The Z Fold 8 has a 5.5" 10:16 cover display (compact width), a 7.6" 4:3 inner
 * display that is medium width in portrait and expanded width in landscape.
 * Keeping these decisions in one testable place makes every screen agree on
 * when to switch to a hinge-friendly layout.
 */
object FoldLayoutPolicy {
    /** Material 3 expanded width breakpoint. */
    const val EXPANDED_MIN_WIDTH_DP = 840f

    /** Minimum width/height ratio before treating an expanded window as landscape. */
    const val LANDSCAPE_ASPECT_MIN = 1.08f

    /** Large portrait tablets still benefit from a list-detail split. */
    const val LARGE_PORTRAIT_TWO_PANE_MIN_WIDTH_DP = 1100f

    /** Content height below which the library detail pane switches to a compact header. */
    const val COMPACT_DETAIL_MAX_HEIGHT_DP = 760f

    /** Comfortable maximum reading width for a vertical webtoon strip on wide screens. */
    const val MAX_WEBTOON_STRIP_WIDTH_DP = 680f

    /** Wide, landscape-oriented windows such as the unfolded Z Fold 8 inner display. */
    fun isWideLandscape(widthDp: Float, heightDp: Float): Boolean {
        if (widthDp <= 0f || heightDp <= 0f) return false
        return widthDp >= EXPANDED_MIN_WIDTH_DP && widthDp >= heightDp * LANDSCAPE_ASPECT_MIN
    }

    /**
     * Two-pane library: a 50/50 split that follows the vertical hinge of a book-style
     * foldable in landscape, and also works on landscape tablets and large portrait tablets.
     */
    fun isTwoPaneLibrary(widthDp: Float, heightDp: Float): Boolean {
        if (widthDp <= 0f || heightDp <= 0f) return false
        return widthDp >= EXPANDED_MIN_WIDTH_DP &&
            (widthDp >= heightDp * LANDSCAPE_ASPECT_MIN || widthDp >= LARGE_PORTRAIT_TWO_PANE_MIN_WIDTH_DP)
    }

    /** Compact detail header keeps the action buttons visible on short, wide foldable windows. */
    fun shouldUseCompactDetailPane(contentHeightDp: Float): Boolean {
        return contentHeightDp < COMPACT_DETAIL_MAX_HEIGHT_DP
    }

    /** Number of shelf columns that comfortably fit the available grid width. */
    fun libraryGridColumns(availableWidthDp: Float): Int = when {
        availableWidthDp >= 1040f -> 5
        availableWidthDp >= 780f -> 4
        availableWidthDp >= 560f -> 3
        else -> 2
    }

    /**
     * Webtoon side padding fraction: honour the user's choice, but on wide windows
     * add enough padding to keep the strip at or below [maxStripWidthDp].
     */
    fun effectiveWebtoonSidePadding(
        viewportWidthDp: Float,
        requestedFraction: Float,
        maxStripWidthDp: Float = MAX_WEBTOON_STRIP_WIDTH_DP,
    ): Float {
        if (viewportWidthDp <= 0f) return 0f
        val requested = requestedFraction.coerceIn(0f, 0.45f)
        val adaptive = if (viewportWidthDp > maxStripWidthDp) {
            ((viewportWidthDp - maxStripWidthDp) / 2f) / viewportWidthDp
        } else {
            0f
        }
        return maxOf(requested, adaptive).coerceIn(0f, 0.45f)
    }

    /** First (even) page of the spread that contains [pageIndex]. */
    fun spreadBasePage(pageIndex: Int): Int {
        val safe = pageIndex.coerceAtLeast(0)
        return safe - (safe % 2)
    }

    /** Pages visible at once in paged mode: a single page or a two-page spread. */
    fun spreadPages(currentPage: Int, totalPages: Int, spreadActive: Boolean): List<Int> {
        if (totalPages <= 0) return emptyList()
        if (!spreadActive) return listOf(currentPage.coerceIn(0, totalPages - 1))
        val base = spreadBasePage(currentPage).coerceAtMost(totalPages - 1)
        return buildList {
            add(base)
            if (base + 1 < totalPages) add(base + 1)
        }
    }
}
