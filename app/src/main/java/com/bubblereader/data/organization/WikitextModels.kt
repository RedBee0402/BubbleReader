package com.bubblereader.data.organization

import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.ComicMetadata
import com.bubblereader.data.model.MetadataStatus
import com.bubblereader.ui.library.ComicRunGrouper
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

data class EnrichmentQuery(
    val seriesName: String,
    val issueNumber: Double?,
    val issueLabel: String,
    val issueTitle: String,
    val localArc: String,
    val localYear: Int?,
    val localMonth: Int?,
    val publisher: String = "",
)

data class WikiSearchPage(
    val title: String,
    val rank: Int,
    val wikitext: String,
    val categories: List<String>,
)

data class ArcCandidate(
    val title: String,
    val startYear: Int?,
    val startMonth: Int?,
    val endYear: Int?,
    val publisher: String,
    val issuesText: String,
    val sourceUrl: String,
    val score: Int,
    val issueRangeStart: Int = 0,
    val issueRangeEnd: Int = 0,
)

data class SeriesCandidate(
    val title: String,
    val startYear: Int?,
    val endYear: Int?,
    val publisher: String,
    val sourceUrl: String,
    val score: Int,
)

data class OpenLibraryInfo(
    val title: String,
    val year: Int?,
    val authors: List<String>,
    val sourceUrl: String,
)

data class OrganizationResult(
    val seriesName: String,
    val issueNumber: Double,
    val storyArc: String,
    val storyArcKey: String,
    val arcStartYear: Int,
    val arcStartMonth: Int,
    val arcIssueRangeStart: Int = 0,
    val arcIssueRangeEnd: Int = 0,
    val chronologyYear: Int,
    val chronologyMonth: Int,
    val status: MetadataStatus,
    val source: String,
    val note: String,
)

object OrganizationText {
    private val NON_WORD = Regex("""[^\p{L}\p{N}]+""")
    private val MULTISPACE = Regex("""\s+""")

    fun normalize(raw: String): String {
        val lower = raw.lowercase(Locale.ROOT).replace('ё', 'е').replace('Ё', 'е')
        val decomposed = runCatching { Normalizer.normalize(lower, Normalizer.Form.NFKD) }.getOrDefault(lower)
        val stripped = decomposed.replace(Regex("""\p{M}+"""), "")
        return NON_WORD.replace(stripped, " ").trim().replace(MULTISPACE, " ")
    }

    fun tokens(raw: String): List<String> = normalize(raw).split(' ').filter { it.isNotEmpty() }

    fun significantTokens(raw: String): List<String> {
        return tokens(raw).filter { it.length >= 3 && it !in STOP_WORDS }
    }

    fun tokenOverlap(a: String, b: String): Float {
        val left = significantTokens(a).toSet()
        val right = significantTokens(b).toSet()
        if (left.isEmpty() || right.isEmpty()) return 0f
        val common = left.intersect(right).size
        return common.toFloat() / minOf(left.size, right.size).toFloat()
    }

    fun arcKey(arcTitle: String, startYear: Int): String {
        val norm = normalize(arcTitle)
        if (norm.isBlank()) return ""
        return "$norm|${startYear.coerceAtLeast(0)}"
    }

    fun extractTitleHint(rawTitle: String, seriesName: String, parsedIssueLabel: String): String {
        var text = rawTitle
        if (seriesName.isNotBlank()) {
            val idx = text.lowercase(Locale.ROOT).indexOf(seriesName.lowercase(Locale.ROOT))
            if (idx >= 0) {
                text = text.removeRange(idx, idx + seriesName.length)
            }
        }
        parsedIssueLabel.takeIf { it.isNotBlank() }?.let { label ->
            val lower = text.lowercase(Locale.ROOT)
            val target = label.lowercase(Locale.ROOT)
            val idx = lower.indexOf(target)
            if (idx >= 0) text = text.removeRange(idx, idx + label.length)
        }
        text = ISSUE_TOKEN_REGEX.replace(text, " ")
        text = text.replace(Regex("""^[\s\-–—:.,()\[\]]+|[\s\-–—:.,()\[\]]+$"""), " ")
        text = text.replace(Regex("""\s+"""), " ").trim()
        val normalized = normalize(text)
        return if (normalized.isBlank() || normalized == normalize(seriesName)) "" else text
    }

    fun parseMonth(raw: String?): Int? {
        val value = raw?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (value.isBlank()) return null
        val english = listOf(
            "january", "february", "march", "april", "may", "june",
            "july", "august", "september", "october", "november", "december"
        )
        english.forEachIndexed { index, name ->
            if (value.startsWith(name.take(3)) && (value.startsWith(name) || value.length <= 4)) return index + 1
        }
        val russian = listOf(
            "январ", "феврал", "март", "апрел", "ма", "июн",
            "июл", "август", "сентябр", "октябр", "ноябр", "декабр"
        )
        russian.forEachIndexed { index, stem ->
            if (index != 4 && value.startsWith(stem)) return index + 1
        }
        return MONTH_NUMBER_REGEX.find(value)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..12 }
    }

    fun parseYear(raw: String?): Int? {
        return YEAR_REGEX.find(raw.orEmpty())?.value?.toIntOrNull()?.takeIf { it in 1850..2100 }
    }

    fun parseAllYears(raw: String?): List<Int> {
        return YEAR_REGEX.findAll(raw.orEmpty()).mapNotNull { it.value.toIntOrNull()?.takeIf { y -> y in 1850..2100 } }.toList()
    }

    /** Extracts the inclusive issue range of a story arc from infobox text like "The Uncanny X-Men #129–138". */
    fun parseIssueRange(rawText: String?): Pair<Int, Int>? {
        val text = rawText.orEmpty()
        if (text.isBlank()) return null
        val range = Regex("""#?\s*(\d{1,4})\s*(?:[-–—−]|to|по)\s*#?\s*(\d{1,4})""", RegexOption.IGNORE_CASE)
            .find(text)
        if (range != null) {
            val from = range.groupValues[1].toIntOrNull() ?: 0
            val to = range.groupValues[2].toIntOrNull() ?: 0
            if (from in 1..999 && to >= from && to - from in 0..80) return from to to
        }
        val single = Regex("""#\s*(\d{1,4})\b""").find(text)
            ?: Regex("""(?:no\.?|issue|выпуск\w*)\s*(\d{1,4})\b""", RegexOption.IGNORE_CASE).find(text)
        val number = single?.groupValues?.get(1)?.toIntOrNull() ?: return null
        return if (number in 1..999) number to number else null
    }

    fun issueNumberInText(rawText: String, issueNumber: Double): Boolean {
        if (issueNumber <= 0.0) return false
        val normalizedNumber = if (issueNumber % 1.0 == 0.0) issueNumber.toInt().toString() else null
        if (normalizedNumber == null) {
            // Decimal issues (e.g. #1.5) are rare; look for the literal token.
            val literal = Regex("""(?<!\d)${Regex.escape(issueNumber.toString())}(?!\d)""")
            return literal.containsMatchIn(rawText)
        }
        val number = Regex.escape(normalizedNumber)
        val range = Regex("""#?\s*(\d{1,4})\s*(?:[-–—−]|to|по)\s*#?\s*(\d{1,4})""", RegexOption.IGNORE_CASE)
        for (match in range.findAll(rawText)) {
            val from = match.groupValues[1].toIntOrNull() ?: continue
            val to = match.groupValues[2].toIntOrNull() ?: continue
            if (from <= to && to - from in 0..120 && issueNumber.toInt() in from..to) return true
        }
        val single = Regex("""#\s*0*$number\b|(?:no\.?|issue|выпуск\w*)\s*0*$number\b""", RegexOption.IGNORE_CASE)
        return single.containsMatchIn(rawText)
    }

    private val ISSUE_TOKEN_REGEX = Regex(
        """(?i)\b(?:#\s*\d+(?:\.\d+)?|no\.?\s*\d+|issue\s*\d+|ch(?:apter)?\.?\s*\d+|выпуск\s*\d+|том\s*\d+)\b"""
    )
    private val YEAR_REGEX = Regex("""\b(18[5-9]\d|19\d{2}|20\d{2}|2100)\b""")
    private val MONTH_NUMBER_REGEX = Regex("""^\s*(1[0-2]|0?[1-9])(?:\s*[/.\-]\s*\d{1,4})?\s*$""")

    private val STOP_WORDS = setOf(
        "the", "and", "of", "in", "to", "a", "an", "for", "on", "at", "by", "from", "with", "comics", "comic",
        "book", "books", "story", "arc", "storyline", "storylines", "saga", "серия", "комикс", "комиксы", "арка",
        "история", "выпуск", "часть"
    )
}

object ComicOrganizationPlanner {

    fun buildQuery(comic: ComicEntity, metadata: ComicMetadata?): EnrichmentQuery {
        val parsed = ComicRunGrouper.parseTitle(comic.title)
        val seriesName = metadata?.series?.takeIf { it.isNotBlank() }
            ?: parsed?.seriesTitle?.takeIf { it.isNotBlank() }
            ?: comic.title.substringBefore(" #").trim().ifBlank { comic.title }
        val issueNumber = metadata?.number?.replace(',', '.')?.toDoubleOrNull()
            ?: parsed?.issueNumber
        val issueLabel = parsed?.issueLabel?.takeIf { it.isNotBlank() }
            ?: metadata?.number?.takeIf { it.isNotBlank() }?.let { "#$it" }
            ?: ""
        val titleHint = metadata?.title?.takeIf { it.isNotBlank() && !it.equals(comic.title, ignoreCase = true) }
            ?: OrganizationText.extractTitleHint(comic.title, seriesName, issueLabel)
        val coverDate = metadata?.coverDate.orEmpty()
        val coverYear = OrganizationText.parseYear(coverDate) ?: OrganizationText.parseYear(metadata?.year)
        val coverMonth = parseCoverMonth(coverDate)
        return EnrichmentQuery(
            seriesName = seriesName,
            issueNumber = issueNumber,
            issueLabel = issueLabel,
            issueTitle = titleHint,
            localArc = metadata?.storyArc?.trim().orEmpty(),
            localYear = coverYear,
            localMonth = coverMonth,
            publisher = metadata?.publisher.orEmpty(),
        )
    }

    private fun parseCoverMonth(coverDate: String): Int? {
        val match = Regex("""\b(?:18|19|20)\d{2}\s*[-/.]\s*(\d{1,2})\b""").find(coverDate) ?: return null
        return match.groupValues[1].toIntOrNull()?.takeIf { it in 1..12 }
    }

    /** Combines local data, the Wikipedia lookup and the OpenLibrary fallback into stored fields. */
    fun plan(
        query: EnrichmentQuery,
        arc: ArcCandidate?,
        series: SeriesCandidate?,
        openLibrary: OpenLibraryInfo?,
        networkFailed: Boolean,
    ): OrganizationResult {
        val localArc = query.localArc.trim()
        val resolvedArc = when {
            arc != null -> arc.title.trim()
            localArc.isNotBlank() -> localArc
            else -> ""
        }
        val arcStartYear = when {
            arc?.startYear != null && arc.startYear > 0 -> arc.startYear
            resolvedArc.isNotBlank() -> query.localYear ?: 0
            else -> 0
        }
        val arcStartMonth = if (arc != null && (arc.startYear == arcStartYear || arc.startYear == null)) {
            arc.startMonth ?: 0
        } else {
            0
        }
        val chronologyYear = query.localYear
            ?: arc?.startYear?.takeIf { it > 0 }
            ?: series?.startYear?.takeIf { it > 0 }
            ?: openLibrary?.year?.takeIf { it > 0 }
            ?: 0
        val chronologyMonth = query.localMonth
            ?: if (arcStartYear == chronologyYear) arcStartMonth.takeIf { it > 0 } ?: 0 else 0
        val seriesName = query.seriesName.ifBlank {
            series?.title?.takeIf { it.isNotBlank() } ?: ""
        }
        val arcKey = OrganizationText.arcKey(resolvedArc, arcStartYear)

        val status: MetadataStatus
        val source: String
        val note: String
        when {
            networkFailed -> {
                status = MetadataStatus.ERROR
                source = if (localArc.isNotBlank()) "ComicInfo.xml" else "—"
                note = "Открытые источники недоступны; применена локальная сортировка"
            }
            arc != null -> {
                status = MetadataStatus.VERIFIED
                source = buildString {
                    append("Wikipedia: ").append(arc.title)
                    if (localArc.isNotBlank()) append(" + ComicInfo.xml")
                }
                note = buildString {
                    if (arc.startYear != null) append("Арка подтверждена (${arc.startYear}")
                    if (arc.startYear != null && arcStartMonth > 0) append(", месяц $arcStartMonth")
                    if (arc.startYear != null) append(")")
                    if (arc.publisher.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(arc.publisher)
                    }
                    if (arc.issuesText.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(arc.issuesText.take(120))
                    }
                    if (isEmpty()) append("Сюжетная арка подтверждена по Википедии")
                }
            }
            localArc.isNotBlank() -> {
                status = MetadataStatus.PARTIAL
                source = if (series != null) "ComicInfo.xml + Wikipedia (серия)" else "ComicInfo.xml"
                note = buildString {
                    append("Арка указана в ComicInfo.xml")
                    if (series != null) append("; серия подтверждена: ${series.title}")
                    else append("; внешнее подтверждение арки не найдено")
                }
            }
            series != null -> {
                status = MetadataStatus.PARTIAL
                source = "Wikipedia: ${series.title}"
                note = buildString {
                    append("Серия подтверждена")
                    if (series.startYear != null) append(" (с ${series.startYear})")
                    if (series.publisher.isNotBlank()) append(" • ${series.publisher}")
                    append("; сюжетная арка не определена")
                }
            }
            openLibrary != null -> {
                status = MetadataStatus.PARTIAL
                source = "OpenLibrary: ${openLibrary.title}"
                note = "Найдено издание в OpenLibrary; сюжетная арка не подтверждена"
            }
            else -> {
                status = MetadataStatus.NOT_FOUND
                source = "—"
                note = "В открытых источниках совпадений не найдено; организовано по названию и номеру"
            }
        }
        return OrganizationResult(
            seriesName = seriesName,
            issueNumber = query.issueNumber ?: 0.0,
            storyArc = resolvedArc,
            storyArcKey = arcKey,
            arcStartYear = arcStartYear,
            arcStartMonth = arcStartMonth,
            arcIssueRangeStart = arc?.issueRangeStart?.takeIf { it > 0 } ?: 0,
            arcIssueRangeEnd = arc?.issueRangeEnd?.takeIf { it >= (arc?.issueRangeStart ?: 0) } ?: 0,
            chronologyYear = chronologyYear,
            chronologyMonth = chronologyMonth,
            status = status,
            source = source.take(160),
            note = note.take(360),
        )
    }
}

/** Scores Wikipedia pages and extracts the best story-arc and series candidates. */
object WikipediaPageMatcher {
    private val MONTH = OrganizationText

    fun bestArc(
        query: EnrichmentQuery,
        pages: List<WikiSearchPage>,
        lang: String,
    ): ArcCandidate? {
        var best: ArcCandidate? = null
        for (page in pages) {
            if (isDisambiguation(page)) continue
            val infoboxes = WikiInfoboxParser.parse(page.wikitext)
            val arcInfobox = infoboxes.firstOrNull { it.isArcInfobox } ?: continue
            val title = arcInfobox.param("title", "название", "name").ifBlank {
                page.title.replace(Regex("""\s*\([^)]*\)\s*$"""), "").trim()
            }
            val displayTitle = page.title
                .replace(Regex("""\s*\((comics|comic book|story arc|сюжетная арка)\)\s*$""", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { title }
            val issuesText = arcInfobox.param("issues", "titles", "выпуски", "issue").ifBlank {
                arcInfobox.param("issues1", "issues2", "issues3")
            }
            val publisher = arcInfobox.param("publisher", "издатель")
            val startYear = OrganizationText.parseYear(arcInfobox.param("startyr", "start_year", "year", "даты", "dates", "date"))
                ?: OrganizationText.parseAllYears(arcInfobox.param("даты", "dates", "date")).firstOrNull()
            val endYear = OrganizationText.parseYear(arcInfobox.param("endyr", "end_year"))
                ?: OrganizationText.parseAllYears(arcInfobox.param("даты", "dates", "date")).getOrNull(1)
            val startMonth = OrganizationText.parseMonth(arcInfobox.param("startmo", "start_month"))
            val score = scoreArc(query, page, arcInfobox, displayTitle, title, issuesText, publisher, startYear)

            val issueRange = OrganizationText.parseIssueRange(issuesText)
            val candidate = ArcCandidate(
                title = displayTitle,
                startYear = startYear,
                startMonth = startMonth,
                endYear = endYear,
                publisher = publisher,
                issuesText = issuesText,
                sourceUrl = "https://$lang.wikipedia.org/wiki/${urlEncode(page.title)}",
                score = score,
                issueRangeStart = issueRange?.first ?: 0,
                issueRangeEnd = issueRange?.second ?: 0,
            )
            if (score >= ARC_MATCH_THRESHOLD && (best == null || candidate.score > best.score)) {
                best = candidate
            }
        }
        return best
    }

    fun bestSeries(
        query: EnrichmentQuery,
        pages: List<WikiSearchPage>,
        lang: String,
    ): SeriesCandidate? {
        var best: SeriesCandidate? = null
        for (page in pages) {
            if (isDisambiguation(page)) continue
            val infoboxes = WikiInfoboxParser.parse(page.wikitext)
            val seriesInfobox = infoboxes.firstOrNull { it.isSeriesInfobox } ?: continue
            val pageTitle = page.title.replace(Regex("""\s*\([^)]*\)\s*$"""), "").trim()
            val titleParam = seriesInfobox.param("title", "название")
            val normQuery = OrganizationText.normalize(query.seriesName)
            val normPage = OrganizationText.normalize(pageTitle)
            val normParam = OrganizationText.normalize(titleParam)
            var score = 0
            if (normQuery.isNotBlank() && (normPage == normQuery || normParam == normQuery)) {
                score += 10
            } else if (normQuery.length >= 4 && (normPage.startsWith("$normQuery ") || normPage.contains(" $normQuery"))) {
                score += 6
            } else if (normPage.length >= 4 && (normQuery.startsWith("$normPage ") || normQuery.contains(" $normPage"))) {
                score += 5
            } else {
                val queryTokens = OrganizationText.significantTokens(query.seriesName)
                val pageTokens = OrganizationText.significantTokens(pageTitle + " " + titleParam).toSet()
                if (queryTokens.isNotEmpty() && queryTokens.all { it in pageTokens }) score += 4 else continue
            }
            if (page.rank == 0) score += 3 else if (page.rank == 1) score += 1
            val startYear = OrganizationText.parseYear(seriesInfobox.param("startyr", "start_year", "date", "даты"))
            val endYear = OrganizationText.parseYear(seriesInfobox.param("endyr", "end_year", "last"))
            val publisher = seriesInfobox.param("publisher", "издатель")
            val candidate = SeriesCandidate(
                title = titleParam.ifBlank { pageTitle },
                startYear = startYear,
                endYear = endYear,
                publisher = publisher,
                sourceUrl = "https://$lang.wikipedia.org/wiki/${urlEncode(page.title)}",
                score = score,
            )
            if (best == null || candidate.score > best.score) best = candidate
        }
        return best
    }

    private fun scoreArc(
        query: EnrichmentQuery,
        page: WikiSearchPage,
        infobox: WikiInfobox,
        displayTitle: String,
        infoTitle: String,
        issuesText: String,
        publisher: String,
        startYear: Int?,
    ): Int {
        var score = 0
        val titleText = OrganizationText.normalize(page.title + " " + displayTitle + " " + infoTitle)
        if (query.localArc.isNotBlank()) {
            val normLocal = OrganizationText.normalize(query.localArc)
            if (normLocal.isNotBlank() && (titleText.contains(normLocal) || normLocal.contains(OrganizationText.normalize(displayTitle)))) {
                score += 8
            } else if (OrganizationText.tokenOverlap(query.localArc, page.title + " " + displayTitle) >= 0.65f) {
                score += 4
            }
        }
        if (query.issueTitle.isNotBlank() && OrganizationText.normalize(query.issueTitle).length >= 4) {
            val hay = OrganizationText.normalize(page.title + " " + displayTitle + " " + page.wikitext.take(2500))
            if (hay.contains(OrganizationText.normalize(query.issueTitle))) {
                score += 5
            } else if (OrganizationText.tokenOverlap(query.issueTitle, page.title + " " + displayTitle) >= 0.75f) {
                score += 3
            }
        }
        val seriesHay = OrganizationText.normalize(
            listOf(page.title, displayTitle, infoTitle, issuesText, publisher, page.wikitext.take(3500)).joinToString(" ")
        )
        val normSeries = OrganizationText.normalize(query.seriesName)
        val seriesMatched = when {
            normSeries.isBlank() -> false
            seriesHay.contains(normSeries) -> {
                score += 4
                true
            }
            else -> {
                val tokens = OrganizationText.significantTokens(query.seriesName)
                if (tokens.isNotEmpty() && tokens.all { seriesHay.contains(it) }) {
                    score += 3
                    true
                } else {
                    score -= 2
                    false
                }
            }
        }
        val issueNumber = query.issueNumber
        if (issueNumber != null && issueNumber > 0.0) {
            if (OrganizationText.issueNumberInText(issuesText, issueNumber)) {
                score += if (seriesMatched) 7 else 4
            } else if (OrganizationText.issueNumberInText(page.wikitext.take(6000), issueNumber)) {
                score += 2
            }
        }
        if (query.localYear != null && startYear != null && abs(query.localYear - startYear) <= 1) {
            score += 2
        }
        if (page.rank == 0) score += 2 else if (page.rank == 1) score += 1
        val categoryText = OrganizationText.normalize(page.categories.joinToString(" "))
        if (categoryText.contains("storyline") || categoryText.contains("story arc") || categoryText.contains("сюжетн")) {
            score += 2
        }
        return score
    }

    private fun isDisambiguation(page: WikiSearchPage): Boolean {
        val lowerTitle = page.title.lowercase(Locale.ROOT)
        if (lowerTitle.contains("(disambiguation)") || lowerTitle.contains("неоднозначност")) return true
        if (page.categories.any { it.lowercase(Locale.ROOT).contains("disambiguation") || it.lowercase(Locale.ROOT).contains("неоднозначност") }) return true
        val head = page.wikitext.take(1200).lowercase(Locale.ROOT)
        return head.contains("may refer to") || head.contains("может означать") || head.contains("может относиться")
    }

    private fun urlEncode(value: String): String {
        return java.net.URLEncoder.encode(value.replace(' ', '_'), "UTF-8").replace("+", "%20")
    }

    const val ARC_MATCH_THRESHOLD = 9
}
