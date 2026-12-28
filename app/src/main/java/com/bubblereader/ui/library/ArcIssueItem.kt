package com.bubblereader.ui.library

import com.bubblereader.data.db.ComicEntity

data class ArcIssueItem(
    val comic: ComicEntity,
    val seriesName: String,
    val issueLabel: String,
    val chronologyYear: Int,
    val chronologyMonth: Int,
)
