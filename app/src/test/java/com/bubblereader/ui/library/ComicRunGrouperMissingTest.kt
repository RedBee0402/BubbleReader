package com.bubblereader.ui.library

import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.ProcessingStatus
import com.bubblereader.data.model.ReadingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicRunGrouperMissingTest {
    private fun issue(number: Int, label: String = "#$number"): RunIssueItem {
        val parsed = ParsedComicRun(
            seriesTitle = "Series",
            runKey = "series",
            issueNumber = number.toDouble(),
            rawIssueToken = number.toString(),
            issueLabel = label,
        )
        return RunIssueItem(
            comic = ComicEntity(
                id = number.toLong(),
                title = "Series #$number",
                localFilePath = "C:/comics/$number.cbz",
                coverImagePath = "",
                format = "CBZ",
                pageCount = 20,
                readingDirection = ReadingDirection.LTR,
                processingStatus = ProcessingStatus.READY,
            ),
            parsed = parsed,
        )
    }

    @Test
    fun findsMissingIssuesBetweenExistingOnes() {
        val missing = ComicRunGrouper.findMissingIssueLabels(listOf(issue(1), issue(2), issue(4)))
        assertEquals(listOf("#3"), missing)
    }

    @Test
    fun capsMissingIssueList() {
        val missing = ComicRunGrouper.findMissingIssueLabels(
            listOf(issue(1), issue(2), issue(4), issue(7)),
            maxMissing = 4,
        )
        assertEquals(listOf("#3", "#5", "#6"), missing)
    }

    @Test
    fun consecutiveOrNonIntegerIssuesHaveNoGaps() {
        assertTrue(ComicRunGrouper.findMissingIssueLabels(listOf(issue(1), issue(2), issue(3))).isEmpty())
        val annual = issue(1).copy(parsed = issue(1).parsed.copy(issueNumber = 1.5, issueLabel = "Annual 1"))
        assertTrue(ComicRunGrouper.findMissingIssueLabels(listOf(issue(1), annual, issue(2))).isEmpty())
    }
}
