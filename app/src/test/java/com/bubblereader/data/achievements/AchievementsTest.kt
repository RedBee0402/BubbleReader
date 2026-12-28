package com.bubblereader.data.achievements

import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.db.DeletedComicEntity
import com.bubblereader.data.db.ReadingEventEntity
import com.bubblereader.data.model.MetadataStatus
import com.bubblereader.data.model.ProcessingStatus
import com.bubblereader.data.model.ReadingDirection
import com.bubblereader.data.model.ReadingMode
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementsTest {

    private fun comic(
        id: Long,
        title: String,
        arc: String = "",
        arcKey: String = "",
        rangeStart: Int = 0,
        rangeEnd: Int = 0,
        issue: Double = 0.0,
        completed: Boolean = false,
        direction: ReadingDirection = ReadingDirection.LTR,
        mode: ReadingMode = ReadingMode.PAGED,
        favorite: Boolean = false,
        year: Int = 0,
        series: String = "",
    ) = ComicEntity(
        id = id,
        title = title,
        localFilePath = "C:/comics/$id.cbz",
        coverImagePath = "",
        format = "CBZ",
        pageCount = 24,
        readingDirection = direction,
        readingMode = mode,
        processingStatus = ProcessingStatus.READY,
        isCompleted = completed,
        isFavorite = favorite,
        seriesName = series,
        issueNumber = issue,
        storyArc = arc,
        storyArcKey = arcKey,
        arcStartYear = year,
        arcIssueRangeStart = rangeStart,
        arcIssueRangeEnd = rangeEnd,
        chronologyYear = year,
        metadataStatus = if (arc.isNotBlank()) MetadataStatus.VERIFIED else MetadataStatus.LOCAL,
    )

    @Test
    fun catalogHasExactlyFiftyUniqueAchievements() {
        assertEquals(50, Achievements.TOTAL_COUNT)
        assertEquals(50, Achievements.all.size)
        assertEquals(50, Achievements.all.map { it.id }.distinct().size)
        assertEquals(50, Achievements.byId.size)
        Achievements.all.forEach { def ->
            assertTrue("${def.id}: target", def.target > 0)
            assertTrue("${def.id}: title", def.title.isNotBlank())
            assertTrue("${def.id}: description", def.description.isNotBlank())
            assertTrue("${def.id}: icon", def.icon.isNotBlank())
        }
        assertEquals(AchievementCategory.entries.toSet(), Achievements.all.map { it.category }.toSet())
    }

    @Test
    fun evaluateUnlocksThresholdAchievementsOnly() {
        val input = AchievementInput(totalPages = 10, activeDays = 1, longestStreak = 1)
        val unlocked = Achievements.evaluate(input).toSet()
        assertTrue("first_page" in unlocked)
        assertTrue("pages_10" in unlocked)
        assertTrue("active_1" in unlocked)
        assertFalse("pages_50" in unlocked)
        assertFalse("streak_3" in unlocked)
        assertFalse("complete_1" in unlocked)
    }

    @Test
    fun evaluateStoryAndRestoreAchievements() {
        val input = AchievementInput(
            restoredComics = 1,
            arcComics = 5,
            verifiedComics = 10,
            fullyCompletedStories = 1,
            completedComics = 2,
        )
        val unlocked = Achievements.evaluate(input).toSet()
        assertTrue("restore_1" in unlocked)
        assertTrue("arc_1" in unlocked)
        assertTrue("arc_5" in unlocked)
        assertTrue("verified_10" in unlocked)
        assertTrue("story_complete_1" in unlocked)
        assertFalse("arc_25" in unlocked)
        assertFalse("story_complete_3" in unlocked)
    }

    @Test
    fun buildInputDerivesCollectionAndStoryStats() {
        val comics = listOf(
            comic(
                1, "X-Men #1", arc = "Dark Saga", arcKey = "dark", rangeStart = 1, rangeEnd = 4,
                issue = 1.0, completed = true, favorite = true, year = 1980, series = "X-Men",
            ),
            comic(
                2, "X-Men #2", arc = "Dark Saga", arcKey = "dark", rangeStart = 1, rangeEnd = 4,
                issue = 2.0, completed = true, direction = ReadingDirection.RTL, mode = ReadingMode.WEBTOON,
                year = 1980, series = "X-Men",
            ),
            comic(
                3, "Manga #1", direction = ReadingDirection.RTL, mode = ReadingMode.VERTICAL,
                year = 1990, series = "Manga",
            ),
        )
        val events = listOf(
            ReadingEventEntity(id = 1, comicId = 1, pageIndex = 0, timestamp = 1_700_000_000_000L),
            ReadingEventEntity(id = 2, comicId = 2, pageIndex = 0, timestamp = 1_700_000_001_000L),
            ReadingEventEntity(id = 3, comicId = 2, pageIndex = 1, timestamp = 1_700_000_002_000L),
            ReadingEventEntity(id = 4, comicId = 99, pageIndex = 0, timestamp = 1_700_000_003_000L),
        )
        val deleted = listOf(
            DeletedComicEntity(id = 1, contentHash = "h", normalizedTitle = "old", title = "Old", restoreCount = 2)
        )
        val input = Achievements.buildInput(events, comics, deleted, todayEpochDay = 20_000, zone = ZoneOffset.UTC)

        assertEquals(4, input.totalPages)
        assertEquals(2, input.completedComics)
        assertEquals(1, input.fullyCompletedStories)
        assertEquals(2, input.arcComics)
        assertEquals(2, input.verifiedComics)
        assertEquals(2, input.distinctDecades) // 1980s, 1990s
        assertEquals(2, input.distinctSeries) // X-Men, Manga
        assertEquals(2, input.rtlComics)
        assertEquals(1, input.ltrComics)
        assertEquals(3, input.distinctModes)
        assertEquals(1, input.favoriteComics)
        assertEquals(3, input.uniqueComicsRead) // includes events of a deleted comic
        assertEquals(2, input.restoredComics)
        assertEquals(3, input.libraryComics)
        assertEquals(2, input.maxPagesInOneComic)
        val unlocked = Achievements.evaluate(input).toSet()
        assertTrue(unlocked.containsAll(
            listOf("complete_1", "story_complete_1", "arc_1", "modes_3", "restore_1", "first_page", "active_1")
        ))
        assertFalse("unique_read_25" in unlocked)
        assertFalse("shelf_50" in unlocked)
        assertFalse("complete_5" in unlocked)
        assertFalse("arc_5" in unlocked)
    }

    @Test
    fun buildInputDetectsNightMorningAndWeekendReading() {
        // 2026-01-03 is a Saturday.
        val night = LocalDateTime.of(2026, 1, 3, 1, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        val morning = LocalDateTime.of(2026, 1, 3, 7, 15).toInstant(ZoneOffset.UTC).toEpochMilli()
        val events = listOf(
            ReadingEventEntity(id = 1, comicId = 1, pageIndex = 0, timestamp = night),
            ReadingEventEntity(id = 2, comicId = 1, pageIndex = 1, timestamp = morning),
        )
        val computed = Achievements.buildInput(events, emptyList(), emptyList(), todayEpochDay = 20_000, zone = ZoneOffset.UTC)
        assertEquals(1, computed.nightPages)
        assertEquals(1, computed.morningPages)
        assertEquals(1, computed.weekendDays)
        val unlocked = Achievements.evaluate(computed).toSet()
        assertTrue("night_reader" in unlocked)
        assertTrue("morning_reader" in unlocked)
        assertTrue("weekend_reader" in unlocked)
    }

    @Test
    fun progressIsCappedAtTarget() {
        val def = Achievements.byId.getValue("pages_10")
        val input = AchievementInput(totalPages = 37)
        assertEquals(37, Achievements.rawProgress(def, input))
        assertEquals(10, Achievements.progress(def, input))
    }
}
