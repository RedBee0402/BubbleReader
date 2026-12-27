package com.bubblereader.data.model

enum class ReadingMode {
    /** Horizontal page turning; two-page spreads are used automatically on wide windows. */
    PAGED,

    /** Continuous vertical scrolling through whole pages. */
    VERTICAL,

    /** Continuous vertical strip for webtoons. */
    WEBTOON
}
