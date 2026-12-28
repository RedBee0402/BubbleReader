package panelreader.desktop.core

enum class MetadataStatus(val label: String) {
    LOCAL("ожидает проверки"),
    VERIFIED("подтверждено"),
    PARTIAL("проверено частично"),
    NOT_FOUND("совпадений не найдено"),
    ERROR("нет связи с источником"),
}

/** Metadata from ComicInfo.xml inside a CBZ/CBR archive. */
data class ComicMetadata(
    val title: String = "",
    val series: String = "",
    val number: String = "",
    val writer: String = "",
    val penciller: String = "",
    val publisher: String = "",
    val year: String = "",
    val genre: String = "",
    val summary: String = "",
    val characters: List<String> = emptyList(),
    val notes: String = "",
    val pageCount: Int? = null,
    val storyArc: String = "",
    val coverDate: String = "",
) {
    val hasAnyContent: Boolean
        get() = title.isNotBlank() || series.isNotBlank() || writer.isNotBlank() ||
            penciller.isNotBlank() || publisher.isNotBlank() || summary.isNotBlank() ||
            characters.isNotEmpty() || notes.isNotBlank() || genre.isNotBlank() ||
            storyArc.isNotBlank() || coverDate.isNotBlank()
}

data class EnrichmentQuery(
    val seriesName: String,
    val issueNumber: Double?,
    val issueLabel: String,
    val issueTitle: String,
    val localArc: String,
    val localYear: Int?,
    val localMonth: Int?,
    val publisher: String = "",
    /** Folder-derived arc hint, e.g. "Dark Phoenix Saga" from ".../Dark Phoenix Saga/issue.cbz". */
    val folderArcHint: String = "",
    /** Folder-derived series hint, used only when neither ComicInfo.xml nor the file name has a series. */
    val folderSeriesHint: String = "",
    val folderPath: String = "",
    /** True when [seriesName] itself came from the folder structure (no local/metadata series). */
    val seriesFromFolder: Boolean = false,
) {
    /** Stable cache key for Wikipedia/OpenLibrary requests. */
    fun cacheKey(): String = listOf(
        seriesName, issueNumber?.toString().orEmpty(), issueLabel, issueTitle,
        localArc, localYear?.toString().orEmpty(), localMonth?.toString().orEmpty(),
        folderArcHint, folderPath,
    ).joinToString("|")
}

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
