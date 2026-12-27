package com.bubblereader.data.stats

import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.db.ReadingEventEntity
import com.bubblereader.data.model.ProcessingStatus
import com.bubblereader.data.model.ReadingDirection
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingStatsCalculatorTest {
    private val zone = ZoneId.of("UTC")

    private fun ts(day: Long): Long = Instant.ofEpochSecond(day * 86400L + 3600L).toEpochMilli()

    private fun event(comicId: Long, day: Long) = ReadingEventEntity(
        comicId = comicId,
        pageIndex = 0,
        timestamp = ts(day),
    )

    private fun comic(id: Long, title: String) = ComicEntity(
        id = id,
        title = title,
        localFilePath = "C:/comics/$id.cbz",
        coverImagePath = "",
        format = "CBZ",
        pageCount = 20,
        readingDirection = ReadingDirection.LTR,
        processingStatus = ProcessingStatus.READY,
    )

    @Test
    fun computesTotalsAndStreaks() {
        val events = listOf(
            event(1, 100), event(1, 100),
            event(1, 99),
            event(1, 98), event(1, 98), event(1, 98),
            event(1, 96),
        )
        val stats = ReadingStatsCalculator.compute(events, mapOf(1L to comic(1, "One")), todayEpochDay = 100, zone = zone)

        assertEquals(7, stats.totalPages)
        assertEquals(4, stats.activeDays)
        assertEquals(2, stats.pagesToday)
        assertEquals(3, stats.currentStreak)
        assertEquals(3, stats.longestStreak)
    }

    @Test
    fun currentStreakSurvivesUntilEndOfToday() {
        val events = listOf(event(1, 99), event(1, 98), event(1, 95))
        val stats = ReadingStatsCalculator.compute(events, mapOf(1L to comic(1, "One")), todayEpochDay = 100, zone = zone)

        assertEquals(2, stats.currentStreak)
        assertEquals(2, stats.longestStreak)
        assertEquals(0, stats.pagesToday)
    }

    @Test
    fun groupsPagesBySeriesTitle() {
        val comics = mapOf(
            1L to comic(1, "My Series #1"),
            2L to comic(2, "My Series #2"),
            3L to comic(3, "Standalone Comic"),
        )
        val events = listOf(
            event(1, 100), event(1, 100),
            event(2, 100),
            event(3, 100), event(3, 100),
        )
        val stats = ReadingStatsCalculator.compute(events, comics, todayEpochDay = 100, zone = zone)

        assertEquals("My Series" to 3, stats.topSeries.first())
        assertEquals("Standalone Comic" to 2, stats.topSeries[1])
        assertEquals("My Series #1" to 2, stats.topComics.first())
    }

    @Test
    fun emptyEventsProduceEmptyStats() {
        val stats = ReadingStatsCalculator.compute(emptyList(), emptyMap(), todayEpochDay = 100, zone = zone)
        assertEquals(ReadingStats(), stats)
    }
}
