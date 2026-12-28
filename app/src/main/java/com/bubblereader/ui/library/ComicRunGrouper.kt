package com.bubblereader.ui.library

import com.bubblereader.comic.NaturalSortComparator
import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.ProcessingStatus
import java.text.Normalizer
import java.util.Locale

object ComicRunGrouper {
    private val TRAILING_TAG_REGEX = Regex("""\s*(?:\([^)]*\)|\[[^\]]*\])\s*$""")
    private val TRAILING_OF_TOTAL_REGEX = Regex("""(?i)\s+of\s+\d+\s*$""")
    private val EXPLICIT_MARKER_REGEX = Regex(
        """(?i)^(.+?)[\s\-–—:,._]+(#\s*|no\.?\s*|issue\.?\s*|iss\.?\s*|ch(?:ap(?:ter)?)?\.?\s*|ep(?:isode)?\.?\s*|vol(?:ume)?\.?\s*|v(?=\d))(0*\d+(?:\.\d+)?)(?:\s*(?:of\s*\d+|[\-–—:]\s*.+))?$"""
    )
    private val BARE_NUMBER_REGEX = Regex("""^(.+?)[\s\-–—:,]+(0*\d+(?:\.\d+)?)$""")
    private val TRAILING_SEPARATORS_REGEX = Regex("""[\s\-–—:,._]+$""")
    private val MULTI_WHITESPACE_REGEX = Regex("""\s+""")
    private val KEY_NORMALIZE_REGEX = Regex("""[^\p{L}\p{N}]+""")

    fun parseTitle(title: String): ParsedComicRun? {
        val normalizedInput = MULTI_WHITESPACE_REGEX.replace(title.replace('_', ' '), " ").trim()
        if (normalizedInput.isBlank()) return null

        var stripped = normalizedInput
        while (true) {
            val next = TRAILING_TAG_REGEX.replace(stripped, "").trim()
            if (next == stripped || next.isBlank()) break
            stripped = next
        }

        val cleaned = TRAILING_OF_TOTAL_REGEX.replace(stripped, "").trim()
        if (cleaned.isBlank()) return null

        EXPLICIT_MARKER_REGEX.matchEntire(cleaned)?.let { match ->
            val rawSeries = cleanSeriesTitle(match.groupValues[1])
            val rawMarker = match.groupValues[2].trim()
            val numToken = match.groupValues[3]
            val numValue = numToken.toDoubleOrNull()
            if (rawSeries.isBlank() || numValue == null) return null
            val runKey = normalizeRunKey(rawSeries)
            if (runKey.isBlank()) return null
            return ParsedComicRun(
                seriesTitle = rawSeries,
                runKey = runKey,
                issueNumber = numValue,
                rawIssueToken = numToken,
                issueLabel = formatIssueLabel(rawMarker, numToken)
            )
        }

        BARE_NUMBER_REGEX.matchEntire(cleaned)?.let { match ->
            val rawSeries = cleanSeriesTitle(match.groupValues[1])
            val numToken = match.groupValues[2]
            val numValue = numToken.toDoubleOrNull()
            if (rawSeries.isNotBlank() && numValue != null && !isLikelyStandaloneYear(numToken, numValue)) {
                val runKey = normalizeRunKey(rawSeries)
                if (runKey.isNotBlank()) {
                    return ParsedComicRun(
                        seriesTitle = rawSeries,
                        runKey = runKey,
                        issueNumber = numValue,
                        rawIssueToken = numToken,
                        issueLabel = "#$numToken"
                    )
                }
            }
        }

        return null
    }

    /** Builds a run entry from stored metadata/folder series and issue number. */
    fun parseFromMetadata(comic: ComicEntity): ParsedComicRun? {
        val series = comic.seriesName.trim()
        if (series.isBlank()) return null
        val number = comic.issueNumber.takeIf { it > 0.0 } ?: return null
        val runKey = normalizeRunKey(series)
        if (runKey.isBlank()) return null
        val token = if (number % 1.0 == 0.0) {
            number.toInt().toString()
        } else {
            number.toString().trimEnd('0').trimEnd('.')
        }
        return ParsedComicRun(
            seriesTitle = series,
            runKey = runKey,
            issueNumber = number,
            rawIssueToken = token,
            issueLabel = "#$token",
        )
    }

    fun groupAndSort(comics: List<ComicEntity>): List<LibraryShelfEntry> {
        if (comics.isEmpty()) return emptyList()

        val groupedByRunKey = LinkedHashMap<String, MutableList<Pair<ComicEntity, ParsedComicRun>>>()
        val ungrouped = ArrayList<ComicEntity>()

        for (comic in comics) {
            // Fall back to metadata/folder-resolved series + issue number when the file name
            // itself has no series/number (e.g. "001.cbz" inside "Uncanny X-Men/...").
            val parsed = parseTitle(comic.title) ?: parseFromMetadata(comic)
            if (parsed != null) {
                groupedByRunKey.getOrPut(parsed.runKey) { ArrayList() }.add(comic to parsed)
            } else {
                ungrouped.add(comic)
            }
        }

        val entries = ArrayList<LibraryShelfEntry>(groupedByRunKey.size + ungrouped.size)
        for (comic in ungrouped) {
            entries.add(LibraryShelfEntry.Single(comic))
        }

        for ((runKey, members) in groupedByRunKey) {
            if (members.size >= 2) {
                val sortedIssues = members
                    .sortedWith(
                        compareBy<Pair<ComicEntity, ParsedComicRun>> { it.second.issueNumber }
                            .thenComparator { a, b -> NaturalSortComparator.compare(a.first.title, b.first.title) }
                            .thenBy { it.first.createdAt }
                    )
                    .map { (comic, parsed) -> RunIssueItem(comic, parsed) }
                val displayTitle = sortedIssues.first().parsed.seriesTitle
                entries.add(LibraryShelfEntry.Run(runKey, displayTitle, sortedIssues))
            } else {
                entries.add(LibraryShelfEntry.Single(members.first().first))
            }
        }

        entries.sortWith { a, b ->
            val cmp = NaturalSortComparator.compare(a.sortTitle, b.sortTitle)
            if (cmp != 0) cmp else a.stableKey.compareTo(b.stableKey)
        }
        return entries
    }

    /** Lists missing whole-number issues between existing issues of a run (e.g. #1, #2, #4 → #3). */
    fun findMissingIssueLabels(issues: List<RunIssueItem>, maxMissing: Int = 4): List<String> {
        if (issues.size < 2) return emptyList()
        val sorted = issues.sortedBy { it.parsed.issueNumber }
        val missing = ArrayList<String>()
        for (i in 0 until sorted.size - 1) {
            val a = sorted[i].parsed.issueNumber
            val b = sorted[i + 1].parsed.issueNumber
            if (a % 1.0 != 0.0 || b % 1.0 != 0.0) continue
            val gap = (b - a).toInt() - 1
            if (gap <= 0 || gap > 12) continue
            for (n in (a.toInt() + 1)..(b.toInt() - 1)) {
                val label = sorted[i].parsed.issueLabel
                val prefix = label.substringBeforeLast(a.toInt().toString(), missingDelimiterValue = "#")
                missing.add("$prefix$n")
                if (missing.size >= maxMissing) return missing
            }
        }
        return missing
    }

    fun pickContinueReading(entries: List<LibraryShelfEntry>): ComicEntity? {
        val orderedReadyUnread = entries
            .flatMap { entry ->
                when (entry) {
                    is LibraryShelfEntry.Single -> listOf(entry.comic)
                    is LibraryShelfEntry.Run -> entry.issues.map { it.comic }
                    is LibraryShelfEntry.Arc -> entry.issues.map { it.comic }
                }
            }
            .filter { it.processingStatus == ProcessingStatus.READY && !it.isCompleted }

        return orderedReadyUnread.firstOrNull { it.lastReadPage > 0 }
            ?: orderedReadyUnread.firstOrNull()
    }

    private fun cleanSeriesTitle(raw: String): String {
        return MULTI_WHITESPACE_REGEX
            .replace(TRAILING_SEPARATORS_REGEX.replace(raw, ""), " ")
            .trim()
    }

    private fun normalizeRunKey(seriesTitle: String): String {
        val normalized = Normalizer.normalize(seriesTitle, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
        return KEY_NORMALIZE_REGEX
            .replace(normalized, " ")
            .trim()
    }

    private fun isLikelyStandaloneYear(token: String, value: Double): Boolean {
        if ('.' in token || token.startsWith('0')) return false
        val intVal = value.toInt()
        return token.length == 4 && intVal in 1930 until 2100
    }

    private fun formatIssueLabel(rawMarker: String, numToken: String): String {
        val m = rawMarker.lowercase(Locale.ROOT).trimEnd('.', ' ')
        return when {
            m == "#" || m == "no" || m == "issue" || m == "iss" -> "#$numToken"
            m.startsWith("ch") -> "Ch. $numToken"
            m.startsWith("ep") -> "Ep. $numToken"
            m.startsWith("vol") || m == "v" -> "Vol. $numToken"
            else -> "#$numToken"
        }
    }
}
