package com.bubblereader.ui.library

import com.bubblereader.data.db.ComicEntity

sealed class LibraryShelfEntry {
    abstract val stableKey: String
    abstract val sortTitle: String

    data class Single(
        val comic: ComicEntity
    ) : LibraryShelfEntry() {
        override val stableKey: String = "single_${comic.id}"
        override val sortTitle: String = comic.title
    }

    data class Run(
        val runKey: String,
        val title: String,
        val issues: List<RunIssueItem>
    ) : LibraryShelfEntry() {
        override val stableKey: String = "run_$runKey"
        override val sortTitle: String = title

        val totalCount: Int
            get() = issues.size

        val completedCount: Int
            get() = issues.count { it.comic.isCompleted }

        val isFullyCompleted: Boolean
            get() = issues.isNotEmpty() && completedCount == issues.size

        val coverComic: ComicEntity
            get() = issues.first().comic

        val nextUnreadIssue: RunIssueItem?
            get() = issues.firstOrNull { !it.comic.isCompleted }

        val issueRangeLabel: String
            get() {
                val first = issues.firstOrNull()?.parsed?.issueLabel ?: return ""
                val last = issues.lastOrNull()?.parsed?.issueLabel ?: return first
                return if (first == last) first else "$first – $last"
            }

        val missingIssues: List<String>
            get() = ComicRunGrouper.findMissingIssueLabels(issues)
    }

    /** All issues of one story arc, ordered chronologically. */
    data class Arc(
        val arcKey: String,
        val title: String,
        val seriesLabel: String,
        val startYear: Int,
        val startMonth: Int,
        val issues: List<ArcIssueItem>,
    ) : LibraryShelfEntry() {
        override val stableKey: String = "arc_$arcKey"
        override val sortTitle: String = title

        val totalCount: Int
            get() = issues.size

        val completedCount: Int
            get() = issues.count { it.comic.isCompleted }

        val isFullyCompleted: Boolean
            get() = issues.isNotEmpty() && completedCount == issues.size

        val coverComic: ComicEntity
            get() = issues.first().comic

        val nextUnreadIssue: ArcIssueItem?
            get() = issues.firstOrNull { !it.comic.isCompleted }

        val yearLabel: String
            get() = if (startYear > 0) startYear.toString() else ""
    }
}
