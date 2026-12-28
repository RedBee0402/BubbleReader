package panelreader.desktop.core

import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

object ComicOrganizationPlanner {

    fun buildQuery(title: String, folderPath: String, metadata: ComicMetadata?): EnrichmentQuery {
        val parsed = TitleParser.parse(title)
        val metadataSeries = metadata?.series?.takeIf { it.isNotBlank() }
        val parsedSeries = parsed?.seriesTitle?.takeIf { it.isNotBlank() }
        val normalizedFolder = FolderHints.normalizePath(folderPath)
        val folderHints = FolderHints.parse(normalizedFolder, metadataSeries ?: parsedSeries.orEmpty())
        val seriesName = metadataSeries
            ?: parsedSeries
            ?: folderHints.seriesHint.takeIf { it.isNotBlank() }
            ?: title.substringBefore(" #").trim().ifBlank { title }
        val metadataNumber = metadata?.number?.replace(',', '.')?.toDoubleOrNull()
        val issueNumber = metadataNumber
            ?: parsed?.issueNumber
            ?: if (normalizedFolder.isNotBlank() || metadataSeries != null) {
                OrganizationText.extractBareIssueNumber(title)
            } else {
                null
            }
        val issueLabel = parsed?.issueLabel?.takeIf { it.isNotBlank() }
            ?: metadata?.number?.takeIf { it.isNotBlank() }?.let { "#$it" }
            ?: OrganizationText.formatIssueLabel(issueNumber ?: 0.0)
        val titleHint = metadata?.title?.takeIf { it.isNotBlank() && !it.equals(title, ignoreCase = true) }
            ?: OrganizationText.extractTitleHint(title, seriesName, issueLabel)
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
            folderArcHint = folderHints.arcHint,
            folderSeriesHint = folderHints.seriesHint,
            folderPath = normalizedFolder,
            seriesFromFolder = metadataSeries == null && parsedSeries == null && folderHints.seriesHint.isNotBlank(),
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
        val comicInfoArc = query.localArc.trim()
        val rawFolderArc = query.folderArcHint.trim()
        val folderArc = rawFolderArc.takeIf {
            it.isNotBlank() && !FolderHints.matchesSeries(it, query.seriesName, series?.title.orEmpty())
        }.orEmpty()
        val resolvedArc = when {
            arc != null -> arc.title.trim()
            comicInfoArc.isNotBlank() -> comicInfoArc
            folderArc.isNotBlank() -> folderArc
            else -> ""
        }
        val arcFromFolderOnly = arc == null && comicInfoArc.isBlank() && folderArc.isNotBlank()
        val arcStartYear = when {
            arc?.startYear != null && arc.startYear > 0 -> arc.startYear
            resolvedArc.isBlank() -> 0
            arcFromFolderOnly -> 0
            else -> query.localYear ?: 0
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
            series?.title?.takeIf { it.isNotBlank() }
                ?: query.folderSeriesHint.takeIf { it.isNotBlank() }
                ?: ""
        }
        val arcKey = when {
            resolvedArc.isBlank() -> ""
            arcFromFolderOnly -> OrganizationText.arcKey(folderArc, 0)
            else -> OrganizationText.arcKey(resolvedArc, arcStartYear)
        }

        val status: MetadataStatus
        val source: String
        val note: String
        when {
            networkFailed -> {
                status = MetadataStatus.ERROR
                source = buildList {
                    if (comicInfoArc.isNotBlank()) add("ComicInfo.xml")
                    if (folderArc.isNotBlank()) add("папка")
                }.joinToString(" + ").ifEmpty { "—" }
                note = buildString {
                    append("Открытые источники недоступны; применена локальная сортировка")
                    when {
                        folderArc.isNotBlank() -> append(" (история из папки: $folderArc)")
                        query.seriesFromFolder -> append(" (серия из папки: $seriesName)")
                    }
                }
            }
            arc != null -> {
                status = MetadataStatus.VERIFIED
                source = buildString {
                    append("Wikipedia: ").append(arc.title)
                    if (comicInfoArc.isNotBlank()) append(" + ComicInfo.xml")
                    if (folderArc.isNotBlank()) append(" + папка")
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
                    if (folderArc.isNotBlank() && OrganizationText.normalize(folderArc) != OrganizationText.normalize(arc.title)) {
                        append(" • подсказка из папки: $folderArc")
                    }
                }
            }
            comicInfoArc.isNotBlank() || folderArc.isNotBlank() -> {
                status = MetadataStatus.PARTIAL
                val localSource = when {
                    comicInfoArc.isNotBlank() && folderArc.isNotBlank() -> "ComicInfo.xml + папка"
                    comicInfoArc.isNotBlank() -> "ComicInfo.xml"
                    else -> "Папка"
                }
                source = if (series != null) "$localSource + Wikipedia (серия)" else localSource
                note = buildString {
                    if (comicInfoArc.isNotBlank()) append("Арка указана в ComicInfo.xml")
                    else append("Сюжетная арка взята из структуры папок")
                    if (folderArc.isNotBlank() && comicInfoArc.isNotBlank()) {
                        append(" (подсказка из папки: $folderArc)")
                    } else if (folderArc.isNotBlank() && query.folderPath.isNotBlank()) {
                        append(" (${query.folderPath})")
                    }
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
            query.seriesFromFolder -> {
                status = MetadataStatus.PARTIAL
                source = if (openLibrary != null) "Папка + OpenLibrary: ${openLibrary.title}" else "Папка"
                note = buildString {
                    append("Серия взята из структуры папок (${query.folderPath.ifBlank { seriesName }})")
                    if (openLibrary != null) append("; найдено издание в OpenLibrary")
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
        val arcHint = query.localArc.ifBlank { query.folderArcHint }
        val folderOnlyHint = query.localArc.isBlank() && query.folderArcHint.isNotBlank()
        if (arcHint.isNotBlank()) {
            val normLocal = OrganizationText.normalize(arcHint)
            val directWeight = if (folderOnlyHint) 5 else 8
            val overlapWeight = if (folderOnlyHint) 3 else 4
            if (normLocal.isNotBlank() && (titleText.contains(normLocal) || normLocal.contains(OrganizationText.normalize(displayTitle)))) {
                score += directWeight
            } else if (OrganizationText.tokenOverlap(arcHint, page.title + " " + displayTitle) >= 0.65f) {
                score += overlapWeight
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
            } else {
                if (OrganizationText.issueNumberInText(page.wikitext.take(6000), issueNumber)) {
                    score += 2
                }
                if (folderOnlyHint) {
                    val range = OrganizationText.parseIssueRange(issuesText)
                    if (range != null) {
                        val inside = issueNumber % 1.0 == 0.0 && issueNumber.toInt() in range.first..range.second
                        if (!inside) score -= 6
                    } else {
                        score -= 2
                    }
                }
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
        return URLEncoder.encode(value.replace(' ', '_'), "UTF-8").replace("+", "%20")
    }

    const val ARC_MATCH_THRESHOLD = 9
}
