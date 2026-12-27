package com.bubblereader.data.stats

import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.db.ReadingEventEntity
import com.bubblereader.ui.library.ComicRunGrouper
import java.time.Instant
import java.time.ZoneId

data class ReadingStats(
    val totalPages: Int = 0,
    val activeDays: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val pagesToday: Int = 0,
    val topSeries: List<Pair<String, Int>> = emptyList(),
    val topComics: List<Pair<String, Int>> = emptyList(),
    /** Pages per local epoch day. */
    val dailyCounts: Map<Long, Int> = emptyMap(),
    val firstEventDay: Long? = null,
    val lastEventDay: Long? = null,
)

/** Pure aggregation of locally stored page-view events. */
object ReadingStatsCalculator {

    fun epochDay(timestamp: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        return Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate().toEpochDay()
    }

    fun compute(
        events: List<ReadingEventEntity>,
        comicsById: Map<Long, ComicEntity>,
        todayEpochDay: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ReadingStats {
        if (events.isEmpty()) return ReadingStats()

        val daily = HashMap<Long, Int>()
        val byComic = HashMap<Long, Int>()
        events.forEach { event ->
            val day = epochDay(event.timestamp, zone)
            daily[day] = (daily[day] ?: 0) + 1
            byComic[event.comicId] = (byComic[event.comicId] ?: 0) + 1
        }

        val sortedDays = daily.keys.sorted()
        var longest = 0
        var run = 0
        var previous: Long? = null
        for (day in sortedDays) {
            run = if (previous != null && day == previous + 1L) run + 1 else 1
            if (run > longest) longest = run
            previous = day
        }

        // A streak stays alive until the end of today; if today has no reading yet,
        // count back from yesterday so the streak is not shown as lost mid-day.
        var streakStartDay = todayEpochDay
        if ((daily[todayEpochDay] ?: 0) == 0 && (daily[todayEpochDay - 1] ?: 0) > 0) {
            streakStartDay = todayEpochDay - 1
        }
        var current = 0
        var cursor = streakStartDay
        while ((daily[cursor] ?: 0) > 0) {
            current++
            cursor--
        }

        val seriesCounts = HashMap<String, Int>()
        byComic.forEach { (comicId, pages) ->
            val comic = comicsById[comicId] ?: return@forEach
            val series = ComicRunGrouper.parseTitle(comic.title)?.seriesTitle?.takeIf { it.isNotBlank() }
                ?: comic.title
            seriesCounts[series] = (seriesCounts[series] ?: 0) + pages
        }
        val topSeries = seriesCounts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
            .take(5)
            .map { it.key to it.value }
        val topComics = byComic.entries
            .mapNotNull { (comicId, pages) -> comicsById[comicId]?.let { it.title to pages } }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.lowercase() })
            .take(5)

        return ReadingStats(
            totalPages = events.size,
            activeDays = daily.size,
            currentStreak = current,
            longestStreak = longest,
            pagesToday = daily[todayEpochDay] ?: 0,
            topSeries = topSeries,
            topComics = topComics,
            dailyCounts = daily,
            firstEventDay = sortedDays.firstOrNull(),
            lastEventDay = sortedDays.lastOrNull(),
        )
    }
}
