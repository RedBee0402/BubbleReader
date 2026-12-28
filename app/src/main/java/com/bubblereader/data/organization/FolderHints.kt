package com.bubblereader.data.organization

/**
 * Folder structure captured during recursive folder import, e.g. "Marvel/Uncanny X-Men/Dark Phoenix Saga".
 * The hierarchy is used as a local hint for series/story-arc detection, so collections that are
 * already sorted into folders stay grouped even before/without external metadata.
 */
data class ComicFolderHints(
    val arcHint: String = "",
    val seriesHint: String = "",
    val meaningfulSegments: List<String> = emptyList(),
)

object FolderHints {

    private val PATH_SPLIT = Regex("""[/\\]+""")
    private val VOLUME_OR_CHAPTER = Regex(
        """^(?:vol|volume|v|том|выпуск|issue|часть|part|book|книга|сборник|omnibus|омнибус|chapter|ch|глава|эпизод|episode|ep)\.?\s*\d*$"""
    )

    /** Generic containers / publishers that must never become a story-arc or series hint. */
    private val GENERIC_FOLDERS: Set<String> = setOf(
        "marvel", "marvel comics", "marvel legacy", "dc", "dc comics", "detective comics",
        "image", "image comics", "dark horse", "dark horse comics", "boom", "boom studios",
        "idw", "idw publishing", "dynamite", "dynamite entertainment", "valiant", "valiant comics",
        "vertigo", "wildstorm", "oni press", "avatar", "avatar press", "titan", "titan comics",
        "bubble", "bubble comics", "марвел", "марвел комикс", "дс", "дс комикс", "имаж", "дарк хорс",
        "комикс", "комиксы", "comic", "comics", "comic books", "comic book", "библиотека", "library",
        "коллекция", "collection", "загрузки", "downloads", "download", "разное", "misc", "sorted",
        "отсортировано", "разобранное", "новое", "new", "архив", "archive", "чтение", "reading",
        "панель", "panel", "my drive", "google drive", "onedrive", "dropbox", "мои диски", "диск",
        "drive", "книги", "books", "зарубежные", "русские", "russian", "english", "перевод", "переводы",
        "translations", "fan", "фан", "panelreader", "bubblereader",
    )

    private val DECADE_TOKENS = setOf("s", "е", "х", "ые", "годы", "год", "г", "гг")

    fun normalizePath(raw: String): String {
        return raw.split(PATH_SPLIT)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("/")
            .take(512)
    }

    fun joinPath(parent: String, child: String?): String {
        val left = parent.trim().trim('/', '\\')
        val right = child?.trim()?.trim('/', '\\').orEmpty()
        return listOf(left, right).filter { it.isNotEmpty() }.joinToString("/")
    }

    fun splitPath(path: String): List<String> =
        path.split(PATH_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }

    /** True when a folder name is meaningful for series/arc inference (not a container, year or volume). */
    fun isMeaningfulSegment(raw: String): Boolean {
        val norm = OrganizationText.normalize(raw)
        if (norm.length < 2) return false
        if (norm in GENERIC_FOLDERS) return false
        if (VOLUME_OR_CHAPTER.matches(norm)) return false
        val tokens = norm.split(' ')
        // Years, issue numbers, "80-е", "1980-1990", "Vol 1" etc.
        if (tokens.all { it.all(Char::isDigit) }) return false
        if (tokens.all { token -> token.all(Char::isDigit) || token in DECADE_TOKENS }) return false
        return true
    }

    /**
     * Derives hints from the folder path. [knownSeries] is the series already parsed from
     * ComicInfo.xml or the file name; folder segments that merely repeat it (including
     * shortened franchise folders like "X-Men" for "Uncanny X-Men") are ignored.
     */
    fun parse(folderPath: String, knownSeries: String = ""): ComicFolderHints {
        val segments = splitPath(folderPath)
        if (segments.isEmpty()) return ComicFolderHints()
        val knownNorm = OrganizationText.normalize(knownSeries)
        val meaningful = ArrayList<String>()
        for (segment in segments) {
            if (!isMeaningfulSegment(segment)) continue
            val norm = OrganizationText.normalize(segment)
            if (knownNorm.isNotBlank() && isSeriesLikeSegment(norm, knownNorm)) continue
            if (meaningful.lastOrNull()?.let { OrganizationText.normalize(it) } == norm) continue
            meaningful.add(segment)
        }
        if (meaningful.isEmpty()) return ComicFolderHints()
        return if (knownNorm.isNotBlank()) {
            // The nearest remaining folder is a story-arc candidate; the series is already known.
            ComicFolderHints(
                arcHint = meaningful.last(),
                seriesHint = "",
                meaningfulSegments = meaningful,
            )
        } else if (meaningful.size >= 2) {
            // Deepest folder looks like an arc, the folder above it like the series.
            ComicFolderHints(
                arcHint = meaningful.last(),
                seriesHint = meaningful[meaningful.size - 2],
                meaningfulSegments = meaningful,
            )
        } else {
            // A single folder without a series in the file name is most likely the series itself.
            ComicFolderHints(
                arcHint = "",
                seriesHint = meaningful.first(),
                meaningfulSegments = meaningful,
            )
        }
    }

    /** True when a folder arc candidate is actually the series/franchise name. */
    fun matchesSeries(folderHint: String, seriesName: String, seriesCandidateTitle: String = ""): Boolean {
        val hintNorm = OrganizationText.normalize(folderHint)
        if (hintNorm.isBlank()) return false
        return listOf(seriesName, seriesCandidateTitle)
            .map { OrganizationText.normalize(it) }
            .filter { it.isNotBlank() }
            .any { seriesNorm ->
                seriesNorm == hintNorm ||
                    " $seriesNorm ".contains(" $hintNorm ") ||
                    " $hintNorm ".contains(" $seriesNorm ")
            }
    }

    private fun isSeriesLikeSegment(folderNorm: String, knownSeriesNorm: String): Boolean {
        if (folderNorm == knownSeriesNorm) return true
        if (folderNorm.length >= 3 && " $knownSeriesNorm ".contains(" $folderNorm ")) return true
        if (knownSeriesNorm.length >= 3 && " $folderNorm ".contains(" $knownSeriesNorm ")) return true
        return false
    }
}
