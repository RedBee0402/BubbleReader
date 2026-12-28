package com.bubblereader.ui.library

import com.bubblereader.data.db.ComicEntity
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Self-organizing shelf: comics with a verified/local story arc are grouped into arc stacks
 * ordered by publication chronology; every other comic falls back to series/run grouping.
 */
object StoryArcGrouper {

    fun organize(comics: List<ComicEntity>): List<LibraryShelfEntry> {
        if (comics.isEmpty()) return emptyList()
        val (withArc, withoutArc) = comics.partition { it.storyArc.isNotBlank() && it.storyArcKey.isNotBlank() }

        val arcEntries = withArc
            .groupBy { it.storyArcKey }
            .map { (key, grouped) ->
                val sorted = grouped.sortedWith(chronologyComparator)
                val startYear = grouped.map { it.arcStartYear }.filter { it > 0 }.minOrNull()
                    ?: grouped.map { it.chronologyYear }.filter { it > 0 }.minOrNull()
                    ?: 0
                val startMonth = grouped
                    .filter { it.arcStartYear == startYear || it.arcStartYear == 0 }
                    .map { it.arcStartMonth.takeIf { m -> m > 0 } ?: it.chronologyMonth }
                    .filter { it > 0 }
                    .minOrNull() ?: 0
                val seriesNames = sorted.map { resolveSeriesName(it) }.filter { it.isNotBlank() }.distinct()
                val seriesLabel = when {
                    seriesNames.isEmpty() -> ""
                    seriesNames.size == 1 -> seriesNames.first()
                    seriesNames.size == 2 -> seriesNames.joinToString(", ")
                    else -> "${seriesNames.first()} +${seriesNames.size - 1}"
                }
                val ranges = grouped.mapNotNull { arcIssueRange(it) }
                LibraryShelfEntry.Arc(
                    arcKey = key,
                    title = sorted.first().storyArc,
                    seriesLabel = seriesLabel,
                    startYear = startYear,
                    startMonth = startMonth,
                    issues = sorted.map { comic ->
                        ArcIssueItem(
                            comic = comic,
                            seriesName = resolveSeriesName(comic),
                            issueLabel = buildIssueLabel(comic),
                            chronologyYear = comic.chronologyYear,
                            chronologyMonth = comic.chronologyMonth,
                        )
                    },
                    issueRangeStart = ranges.minOfOrNull { it.first } ?: 0,
                    issueRangeEnd = ranges.maxOfOrNull { it.second } ?: 0,
                )
            }

        val localEntries = ComicRunGrouper.groupAndSort(withoutArc)
        return (arcEntries + localEntries).sortedWith { a, b ->
            val (yearA, monthA) = anchor(a)
            val (yearB, monthB) = anchor(b)
            val unknownA = if (yearA > 0) 0 else 1
            val unknownB = if (yearB > 0) 0 else 1
            if (unknownA != unknownB) return@sortedWith unknownA.compareTo(unknownB)
            if (yearA != yearB) return@sortedWith yearA.compareTo(yearB)
            if (monthA != monthB) return@sortedWith monthA.compareTo(monthB)
            val titleCompare = a.sortTitle.lowercase(Locale.ROOT).compareTo(b.sortTitle.lowercase(Locale.ROOT))
            if (titleCompare != 0) titleCompare else a.stableKey.compareTo(b.stableKey)
        }
    }

    fun resolveSeriesName(comic: ComicEntity): String {
        if (comic.seriesName.isNotBlank()) return comic.seriesName
        return ComicRunGrouper.parseTitle(comic.title)?.seriesTitle?.takeIf { it.isNotBlank() } ?: comic.title
    }

    fun buildIssueLabel(comic: ComicEntity): String {
        ComicRunGrouper.parseTitle(comic.title)?.issueLabel?.takeIf { it.isNotBlank() }?.let { return it }
        val number = comic.issueNumber
        if (number <= 0.0) return ""
        val formatted = if (number % 1.0 == 0.0) {
            number.roundToInt().toString()
        } else {
            number.toString().trimEnd('0').trimEnd('.')
        }
        return "#$formatted"
    }

    /**
     * Inclusive issue range of the whole story arc as confirmed by the open-source infobox
     * (e.g. #129–138). Returns null when the source did not provide a range, so the app never
     * invents "missing" issues for unverified arcs.
     */
    private fun arcIssueRange(comic: ComicEntity): Pair<Int, Int>? {
        val start = comic.arcIssueRangeStart
        val end = comic.arcIssueRangeEnd
        return if (start > 0 && end >= start) start to end else null
    }

    fun issueNumberFor(comic: ComicEntity): Int? {
        val n = comic.issueNumber
        if (n > 0.0 && n % 1.0 == 0.0) return n.toInt()
        val label = buildIssueLabel(comic)
        return Regex("""#\s*(\d+)""").find(label)?.groupValues?.get(1)?.toIntOrNull()
    }

    /**
     * Issue numbers that belong to the verified arc range but are not present in the library.
     * Never blocks reading; used only for a soft "для полноты истории не хватает…" hint.
     */
    fun findMissingArcIssueNumbers(
        issues: List<ArcIssueItem>,
        issueRangeStart: Int,
        issueRangeEnd: Int,
        maxRange: Int = 100,
    ): List<Int> {
        if (issueRangeStart <= 0 || issueRangeEnd < issueRangeStart) return emptyList()
        if (issueRangeEnd - issueRangeStart > maxRange) return emptyList()
        val present = issues.mapNotNull { issueNumberFor(it.comic) }.toSet()
        return (issueRangeStart..issueRangeEnd).filter { it !in present }
    }

    fun formatMissingIssues(missing: List<String>, maxItems: Int = 6): String {
        if (missing.isEmpty()) return ""
        if (missing.size <= maxItems) return missing.joinToString(", ")
        return missing.take(maxItems).joinToString(", ") + " и ещё ${missing.size - maxItems}"
    }

    private val chronologyComparator: Comparator<ComicEntity> = Comparator { a, b ->
        val yearA = effectiveYear(a)
        val yearB = effectiveYear(b)
        val unknownA = if (yearA > 0) 0 else 1
        val unknownB = if (yearB > 0) 0 else 1
        if (unknownA != unknownB) return@Comparator unknownA.compareTo(unknownB)
        if (yearA != yearB) return@Comparator yearA.compareTo(yearB)
        val monthA = effectiveMonth(a)
        val monthB = effectiveMonth(b)
        if (monthA != monthB) return@Comparator monthA.compareTo(monthB)
        val numberA = if (a.issueNumber > 0.0) a.issueNumber else Double.MAX_VALUE
        val numberB = if (b.issueNumber > 0.0) b.issueNumber else Double.MAX_VALUE
        val numberCompare = numberA.compareTo(numberB)
        if (numberCompare != 0) return@Comparator numberCompare
        a.title.lowercase(Locale.ROOT).compareTo(b.title.lowercase(Locale.ROOT))
    }

    private fun effectiveYear(comic: ComicEntity): Int {
        return comic.chronologyYear.takeIf { it > 0 } ?: comic.arcStartYear.takeIf { it > 0 } ?: 0
    }

    private fun effectiveMonth(comic: ComicEntity): Int {
        return if (comic.chronologyYear > 0) {
            comic.chronologyMonth
        } else {
            comic.arcStartMonth
        }
    }

    private fun anchor(entry: LibraryShelfEntry): Pair<Int, Int> = when (entry) {
        is LibraryShelfEntry.Arc -> entry.startYear to entry.startMonth
        is LibraryShelfEntry.Single -> {
            val comic = entry.comic
            val year = effectiveYear(comic).takeIf { it > 0 }
                ?: parseYearFromTitle(comic.title)
            if (year != null && year > 0) year to effectiveMonth(comic) else 0 to 0
        }
        is LibraryShelfEntry.Run -> {
            val comics = entry.issues.map { it.comic }
            val dated = comics.filter { effectiveYear(it) > 0 || parseYearFromTitle(it.title) != null }
            if (dated.isEmpty()) {
                0 to 0
            } else {
                val best = dated.minWithOrNull(
                    compareBy<ComicEntity>(
                        { effectiveYear(it).takeIf { y -> y > 0 } ?: parseYearFromTitle(it.title) ?: Int.MAX_VALUE },
                        { effectiveMonth(it) },
                    )
                )
                val year = best?.let { effectiveYear(it).takeIf { y -> y > 0 } ?: parseYearFromTitle(it.title) } ?: 0
                year to (best?.let { effectiveMonth(it) } ?: 0)
            }
        }
    }

    private fun parseYearFromTitle(title: String): Int? {
        return Regex("""\b(19[3-9]\d|20[0-4]\d)\b""").find(title)?.value?.toIntOrNull()
    }
}
