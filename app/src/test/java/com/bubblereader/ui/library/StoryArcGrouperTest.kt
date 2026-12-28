package com.bubblereader.ui.library

import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.MetadataStatus
import com.bubblereader.data.model.ProcessingStatus
import com.bubblereader.data.model.ReadingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryArcGrouperTest {
    private fun comic(
        id: Long,
        title: String,
        series: String = "",
        number: Double = 0.0,
        arc: String = "",
        arcKey: String = "",
        arcYear: Int = 0,
        chronoYear: Int = 0,
        chronoMonth: Int = 0,
        rangeStart: Int = 0,
        rangeEnd: Int = 0,
    ) = ComicEntity(
        id = id,
        title = title,
        localFilePath = "C:/comics/$id.cbz",
        coverImagePath = "",
        format = "CBZ",
        pageCount = 24,
        readingDirection = ReadingDirection.LTR,
        processingStatus = ProcessingStatus.READY,
        seriesName = series,
        issueNumber = number,
        storyArc = arc,
        storyArcKey = arcKey,
        arcStartYear = arcYear,
        arcIssueRangeStart = rangeStart,
        arcIssueRangeEnd = rangeEnd,
        chronologyYear = chronoYear,
        chronologyMonth = chronoMonth,
        metadataStatus = if (arc.isNotBlank()) MetadataStatus.VERIFIED else MetadataStatus.LOCAL,
    )

    @Test
    fun groupsIssuesByArcAndSortsChronologically() {
        val comics = listOf(
            comic(1, "Uncanny X-Men #130", "Uncanny X-Men", 130.0, "The Dark Phoenix Saga", "the dark phoenix saga|1980", 1980, 1980, 2),
            comic(2, "Uncanny X-Men #129", "Uncanny X-Men", 129.0, "The Dark Phoenix Saga", "the dark phoenix saga|1980", 1980, 1980, 1),
            comic(3, "Uncanny X-Men #141", "Uncanny X-Men", 141.0, "Days of Future Past", "days of future past|1981", 1981, 1981, 1),
            comic(4, "Uncanny X-Men #100", "Uncanny X-Men", 100.0),
            comic(5, "Uncanny X-Men #101", "Uncanny X-Men", 101.0),
        )
        val entries = StoryArcGrouper.organize(comics)
        assertEquals(3, entries.size)
        assertTrue(entries[0] is LibraryShelfEntry.Arc)
        assertTrue(entries[1] is LibraryShelfEntry.Arc)
        assertTrue(entries[2] is LibraryShelfEntry.Run)

        val phoenix = entries[0] as LibraryShelfEntry.Arc
        assertEquals("The Dark Phoenix Saga", phoenix.title)
        assertEquals(2, phoenix.totalCount)
        assertEquals(listOf(129.0, 130.0), phoenix.issues.map { it.comic.issueNumber })
        assertEquals(1980, phoenix.startYear)
        assertEquals(1, phoenix.startMonth)

        val future = entries[1] as LibraryShelfEntry.Arc
        assertEquals("Days of Future Past", future.title)
        assertEquals(1981, future.startYear)

        val run = entries[2] as LibraryShelfEntry.Run
        assertEquals(listOf(100.0, 101.0), run.issues.map { it.parsed.issueNumber })
    }

    @Test
    fun arcAcrossSeriesSharesSeriesLabel() {
        val comics = listOf(
            comic(1, "Amazing Spider-Man #1", "Amazing Spider-Man", 1.0, "Civil War", "civil war|2006", 2006, 2006, 7),
            comic(2, "X-Men #2", "X-Men", 2.0, "Civil War", "civil war|2006", 2006, 2006, 8),
        )
        val entries = StoryArcGrouper.organize(comics)
        val arc = entries.single() as LibraryShelfEntry.Arc
        assertEquals(2, arc.totalCount)
        assertEquals("Amazing Spider-Man, X-Men", arc.seriesLabel)
    }

    @Test
    fun arcReportsMissingIssuesFromConfirmedInfoboxRange() {
        val comics = listOf(
            comic(1, "Uncanny X-Men #129", "Uncanny X-Men", 129.0, "The Dark Phoenix Saga", "dark|1980", 1980, 1980, 1, rangeStart = 129, rangeEnd = 138),
            comic(2, "Uncanny X-Men #130", "Uncanny X-Men", 130.0, "The Dark Phoenix Saga", "dark|1980", 1980, 1980, 2, rangeStart = 129, rangeEnd = 138),
            comic(3, "Uncanny X-Men #138", "Uncanny X-Men", 138.0, "The Dark Phoenix Saga", "dark|1980", 1980, 1980, 10, rangeStart = 129, rangeEnd = 138),
        )
        val arc = StoryArcGrouper.organize(comics).single() as LibraryShelfEntry.Arc
        assertEquals("#129–#138", arc.issueRangeLabel)
        assertEquals((131..137).toList(), arc.missingIssueNumbers)
        assertEquals("#131", arc.missingIssues.first())
        assertEquals("#131, #132, #133, #134, #135, #136 и ещё 1", StoryArcGrouper.formatMissingIssues(arc.missingIssues))
        // Reading is never blocked: all three comics are still present and readable.
        assertEquals(3, arc.totalCount)
        assertTrue(arc.missingIssues.isNotEmpty())
    }

    @Test
    fun completeArcHasNoMissingIssues() {
        val comics = listOf(
            comic(1, "Uncanny X-Men #129", "Uncanny X-Men", 129.0, "The Dark Phoenix Saga", "dark|1980", 1980, 1980, 1, rangeStart = 129, rangeEnd = 130),
            comic(2, "Uncanny X-Men #130", "Uncanny X-Men", 130.0, "The Dark Phoenix Saga", "dark|1980", 1980, 1980, 2, rangeStart = 129, rangeEnd = 130),
        )
        val arc = StoryArcGrouper.organize(comics).single() as LibraryShelfEntry.Arc
        assertEquals("#129–#130", arc.issueRangeLabel)
        assertTrue(arc.missingIssues.isEmpty())
    }

    @Test
    fun arcWithoutConfirmedRangeNeverInventsMissingIssues() {
        val comics = listOf(
            comic(1, "Uncanny X-Men #129", "Uncanny X-Men", 129.0, "Some Arc", "some|1980", 1980, 1980, 1),
            comic(2, "Uncanny X-Men #135", "Uncanny X-Men", 135.0, "Some Arc", "some|1980", 1980, 1980, 2),
        )
        val arc = StoryArcGrouper.organize(comics).single() as LibraryShelfEntry.Arc
        assertEquals("", arc.issueRangeLabel)
        assertTrue(arc.missingIssues.isEmpty())
    }

    @Test
    fun runGroupsByMetadataOrFolderSeriesWhenFileNamesAreJustNumbers() {
        val comics = listOf(
            comic(1, "001", series = "Uncanny X-Men", number = 1.0),
            comic(2, "002", series = "Uncanny X-Men", number = 2.0),
        )
        val entries = StoryArcGrouper.organize(comics)
        val run = entries.single() as LibraryShelfEntry.Run
        assertEquals("Uncanny X-Men", run.title)
        assertEquals(listOf("#1", "#2"), run.issues.map { it.parsed.issueLabel })
        assertEquals(listOf(1.0, 2.0), run.issues.map { it.parsed.issueNumber })
    }

    @Test
    fun datedUnassignedSeriesAreOrderedAmongArcs() {
        val comics = listOf(
            comic(1, "Old Series #1", "Old Series", 1.0, chronoYear = 1975, chronoMonth = 3),
            comic(2, "New Arc #1", "New Series", 1.0, "New Arc", "new arc|1990", 1990, 1990, 5),
        )
        val entries = StoryArcGrouper.organize(comics)
        assertTrue(entries[0] is LibraryShelfEntry.Single)
        assertTrue(entries[1] is LibraryShelfEntry.Arc)
    }
}
