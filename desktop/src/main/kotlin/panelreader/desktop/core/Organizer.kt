package panelreader.desktop.core

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

enum class SortMode(val label: String) {
    SERIES_AND_ARC("Серия / Сюжетная арка"),
    SERIES_ONLY("Только серия"),
    ARC_ONLY("Только история (или серия)");

    override fun toString(): String = label
}

enum class RenameMode(val label: String) {
    KEEP("Оставить исходное имя"),
    SERIES_ISSUE("Серия #Номер"),
    SERIES_ISSUE_TITLE("Серия #Номер — Название");

    override fun toString(): String = label
}

data class OrganizerOptions(
    val sourceDir: File,
    val targetDir: File = sourceDir,
    val onlineLookup: Boolean = true,
    val sortMode: SortMode = SortMode.SERIES_AND_ARC,
    val renameMode: RenameMode = RenameMode.SERIES_ISSUE,
    val copyInsteadOfMove: Boolean = false,
    val removeEmptyDirs: Boolean = true,
)

enum class PlannedAction { MOVE, COPY, SKIP_ALREADY_ORGANIZED, SKIP_DUPLICATE, ERROR }

enum class ExecutionStatus(val label: String) {
    PLANNED("Запланировано"),
    MOVED("Перемещено"),
    COPIED("Скопировано"),
    SKIPPED("Пропущено"),
    DUPLICATE("Дубликат"),
    ERROR("Ошибка"),
}

data class ScannedComic(
    val file: File,
    /**
     * Folder path relative to the selected source folder, e.g. "Marvel/Uncanny X-Men/Dark Phoenix Saga".
     * For files placed directly in the selected folder the folder's own name is used, so selecting
     * a folder named after an arc still gives a usable hint, while generic containers never leak in.
     */
    val folderPath: String,
    /** Folder path relative to the selected source folder (empty for files directly in it). */
    val relativeFolder: String,
    val metadata: ComicMetadata?,
)

data class PlanItem(
    val comic: ScannedComic,
    val query: EnrichmentQuery,
    val organization: OrganizationResult,
    val destination: File,
    val action: PlannedAction,
    val notes: List<String> = emptyList(),
    val error: String? = null,
) {
    val file: File get() = comic.file
}

data class OrganizerPlanResult(
    val items: List<PlanItem>,
    val missingIssues: Map<String, List<Int>> = emptyMap(),
    val cancelled: Boolean = false,
)

data class ExecutedItem(
    val plan: PlanItem,
    val status: ExecutionStatus,
    val finalDestination: File,
    val message: String = "",
)

data class RunSummary(
    val items: List<ExecutedItem>,
    val missingIssues: Map<String, List<Int>>,
    val undoManifestFile: File? = null,
    val reportCsvFile: File? = null,
    val reportJsonFile: File? = null,
    val cancelled: Boolean = false,
) {
    val moved: Int get() = items.count { it.status == ExecutionStatus.MOVED }
    val copied: Int get() = items.count { it.status == ExecutionStatus.COPIED }
    val skipped: Int get() = items.count { it.status == ExecutionStatus.SKIPPED }
    val duplicates: Int get() = items.count { it.status == ExecutionStatus.DUPLICATE }
    val errors: Int get() = items.count { it.status == ExecutionStatus.ERROR }
    val processed: Int get() = moved + copied
}

data class LookupResult(
    val arc: ArcCandidate? = null,
    val series: SeriesCandidate? = null,
    val openLibrary: OpenLibraryInfo? = null,
    /** Set only when every online service failed (no other source could be reached). */
    val networkError: String? = null,
    /** Non-fatal note, e.g. Wikipedia failed but OpenLibrary was reachable. */
    val warning: String? = null,
)

interface MetadataLookup {
    fun lookup(query: EnrichmentQuery): LookupResult
}

class OfflineMetadataLookup : MetadataLookup {
    override fun lookup(query: EnrichmentQuery): LookupResult = LookupResult()
}

/**
 * Wikipedia (EN/RU) + OpenLibrary lookup with an in-memory query cache.
 * A failure of one service never cancels the rest: if Wikipedia is unreachable (blocked, slow,
 * TLS/proxy problem), OpenLibrary is still queried, and vice versa.
 */
class OnlineMetadataLookup(
    private val wikipediaLookup: (EnrichmentQuery) -> WikiLookupOutcome = WikipediaClient()::lookup,
    private val openLibraryLookup: (EnrichmentQuery) -> OpenLibraryOutcome = OpenLibraryClient()::lookup,
) : MetadataLookup {
    private val cache = HashMap<String, LookupResult>()

    override fun lookup(query: EnrichmentQuery): LookupResult {
        val key = query.cacheKey()
        cache[key]?.let { return it }
        val outcome = runCatching { wikipediaLookup(query) }
            .getOrElse { WikiLookupOutcome(arc = null, series = null, language = "en", networkError = NetworkSupport.describeError(it)) }
        val wikiFound = outcome.arc != null || outcome.series != null
        val openLibraryOutcome = if (!wikiFound) {
            runCatching { openLibraryLookup(query) }
                .getOrElse { OpenLibraryOutcome(info = null, error = NetworkSupport.describeError(it)) }
        } else {
            OpenLibraryOutcome(info = null, error = null)
        }
        val openLibrary = openLibraryOutcome.info
        val errors = ArrayList<String>()
        if (outcome.networkError != null && !wikiFound) errors.add("Википедия: ${outcome.networkError}")
        if (openLibraryOutcome.error != null && openLibrary == null) errors.add("OpenLibrary: ${openLibraryOutcome.error}")
        // Total failure only when every service failed AND nothing was found.
        val everythingFailed = !wikiFound && openLibrary == null &&
            outcome.networkError != null && openLibraryOutcome.error != null
        val warning = if (!everythingFailed && errors.isNotEmpty()) errors.joinToString("; ") else null
        val result = LookupResult(
            arc = outcome.arc,
            series = outcome.series,
            openLibrary = openLibrary,
            networkError = if (everythingFailed) errors.joinToString("; ").ifBlank { "нет соединения" } else null,
            warning = warning,
        )
        cache[key] = result
        return result
    }
}

/**
 * Desktop comic organizer: scans archives, derives metadata (ComicInfo.xml, folder structure,
 * optionally Wikipedia/OpenLibrary) and plans/applies moving or copying files into
 * `Series / Story arc / Series #Issue.cbz` folders.
 */
class ComicOrganizer(
    private val options: OrganizerOptions,
    private val lookup: MetadataLookup = if (options.onlineLookup) OnlineMetadataLookup() else OfflineMetadataLookup(),
) {
    private val sourceRoot = options.sourceDir.absoluteFile.normalize()
    private val targetRoot = options.targetDir.absoluteFile.normalize()
    private val hashCache = HashMap<String, String>()

    fun scanComics(
        progress: (done: Int, total: Int, label: String) -> Unit = { _, _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): List<ScannedComic> {
        require(sourceRoot.isDirectory) { "Исходная папка не найдена: ${sourceRoot.path}" }
        val files = sourceRoot.walkTopDown()
            .onEnter { dir -> dir.name != ".panel-organizer" && !dir.name.startsWith(".") }
            .filter { it.isFile && it.extension.lowercase() in ComicArchive.supportedExtensions && !it.name.startsWith(".") }
            .sortedBy { it.absolutePath.lowercase() }
            .toList()
        val result = ArrayList<ScannedComic>(files.size)
        files.forEachIndexed { index, file ->
            if (isCancelled()) return result
            progress(index, files.size, file.name)
            val parent = file.parentFile
            val relativeFolder = if (parent != null) {
                runCatching { parent.relativeTo(sourceRoot).path }.getOrDefault("").replace('\\', '/')
            } else ""
            val folderPath = FolderHints.normalizePath(
                if (relativeFolder.isBlank()) sourceRoot.name else relativeFolder
            )
            result.add(
                ScannedComic(
                    file = file,
                    folderPath = folderPath,
                    relativeFolder = relativeFolder.trim('/'),
                    metadata = runCatching { ComicArchive.readComicInfo(file) }.getOrNull(),
                )
            )
        }
        progress(files.size, files.size, "Сканирование завершено")
        return result
    }

    fun plan(
        progress: (done: Int, total: Int, label: String) -> Unit = { _, _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): OrganizerPlanResult {
        val comics = scanComics(progress, isCancelled)
        val items = ArrayList<PlanItem>(comics.size)
        val reservedDestinations = HashSet<String>()
        val total = comics.size

        comics.forEachIndexed { index, comic ->
            if (isCancelled()) return OrganizerPlanResult(items, missingIssuesFrom(items), cancelled = true)
            progress(index, total, comic.file.name)
            val titleStem = comic.file.nameWithoutExtension
            val query = ComicOrganizationPlanner.buildQuery(titleStem, comic.folderPath, comic.metadata)
            val lookupResult = if (options.onlineLookup) lookup.lookup(query) else LookupResult()
            val networkFailed = lookupResult.networkError != null &&
                lookupResult.arc == null && lookupResult.series == null
            val baseOrganization = ComicOrganizationPlanner.plan(
                query = query,
                arc = lookupResult.arc,
                series = lookupResult.series,
                openLibrary = lookupResult.openLibrary,
                networkFailed = networkFailed,
            )
            val organization = when {
                networkFailed && !lookupResult.networkError.isNullOrBlank() ->
                    baseOrganization.copy(note = "${baseOrganization.note} [${lookupResult.networkError}]".take(360))
                !networkFailed && !lookupResult.warning.isNullOrBlank() ->
                    baseOrganization.copy(note = "${baseOrganization.note} • ${lookupResult.warning}".take(360))
                else -> baseOrganization
            }
            val item = planDestination(comic, query, organization, reservedDestinations)
            items.add(item)
        }
        progress(total, total, "Планирование завершено")
        return OrganizerPlanResult(items = items, missingIssues = missingIssuesFrom(items), cancelled = false)
    }

    private fun planDestination(
        comic: ScannedComic,
        query: EnrichmentQuery,
        organization: OrganizationResult,
        reserved: HashSet<String>,
    ): PlanItem {
        return try {
            val notes = ArrayList<String>()
            val seriesName = organization.seriesName.ifBlank { query.seriesName }.ifBlank { comic.file.nameWithoutExtension }
            val dirs = ArrayList<String>()
            val seriesFolder = FileNames.sanitizeSegment(seriesName, "Без серии", 90)
            val arcFolder = FileNames.sanitizeSegment(organization.storyArc, "История", 90)
                .takeIf { organization.storyArc.isNotBlank() }
            when (options.sortMode) {
                SortMode.SERIES_AND_ARC -> {
                    dirs.add(seriesFolder)
                    if (arcFolder != null) dirs.add(arcFolder)
                }
                SortMode.SERIES_ONLY -> dirs.add(seriesFolder)
                SortMode.ARC_ONLY -> dirs.add(arcFolder ?: seriesFolder)
            }
            val destinationDir = File(targetRoot, dirs.joinToString(File.separator))

            val extension = comic.file.extension
            val keepName = options.renameMode == RenameMode.KEEP
            val baseName = if (keepName) {
                comic.file.nameWithoutExtension
            } else {
                buildNewBaseName(comic, query, organization, seriesName)
            }
            val fileName = if (keepName) comic.file.name else "$baseName.$extension"

            var destination = File(destinationDir, fileName).absoluteFile.normalize()
            val sourcePath = comic.file.absoluteFile.normalize()
            val action: PlannedAction

            if (samePath(destination, sourcePath)) {
                action = PlannedAction.SKIP_ALREADY_ORGANIZED
                notes.add("файл уже находится в нужной папке")
            } else if (destination.exists() && sameContent(comic.file, destination)) {
                action = PlannedAction.SKIP_DUPLICATE
                notes.add("в целевой папке уже есть идентичный файл")
            } else {
                if (destination.exists() || reserved.contains(pathKey(destination))) {
                    destination = FileNames.uniqueFile(
                        destinationDir,
                        baseName,
                        extension,
                        occupied = reserved,
                    ).absoluteFile.normalize()
                    notes.add("конфликт имён — добавлен порядковый номер")
                }
                action = if (options.copyInsteadOfMove) PlannedAction.COPY else PlannedAction.MOVE
                reserved.add(pathKey(destination))
            }
            PlanItem(
                comic = comic,
                query = query,
                organization = organization,
                destination = destination,
                action = action,
                notes = notes,
            )
        } catch (t: Throwable) {
            PlanItem(
                comic = comic,
                query = query,
                organization = organization,
                destination = comic.file,
                action = PlannedAction.ERROR,
                error = t.message ?: "ошибка планирования",
            )
        }
    }

    private fun buildNewBaseName(
        comic: ScannedComic,
        query: EnrichmentQuery,
        organization: OrganizationResult,
        seriesName: String,
    ): String {
        val seriesPart = FileNames.sanitizeSegment(seriesName, "Комикс", 100)
        val issuePart = when {
            organization.issueNumber > 0.0 -> OrganizationText.formatIssueLabel(organization.issueNumber)
            query.issueLabel.isNotBlank() -> query.issueLabel.trim()
            else -> ""
        }
        val base = listOf(seriesPart, issuePart).filter { it.isNotBlank() }.joinToString(" ")
        if (options.renameMode != RenameMode.SERIES_ISSUE_TITLE) return base
        val rawTitle = comic.metadata?.title?.trim().orEmpty().ifBlank { query.issueTitle.trim() }
        val cleanTitle = rawTitle
            .takeIf { it.isNotBlank() }
            ?.takeIf { !it.equals(seriesName, ignoreCase = true) }
            ?.takeIf { OrganizationText.normalize(it) != OrganizationText.normalize(seriesName) }
            ?.takeIf { !it.startsWith("#") }
            ?: return base
        val titlePart = FileNames.sanitizeSegment(cleanTitle, "", 70)
        return if (titlePart.isBlank()) base else "$base — $titlePart"
    }

    private fun missingIssuesFrom(items: List<PlanItem>): Map<String, List<Int>> {
        val grouped = LinkedHashMap<String, MutableList<PlanItem>>()
        items.forEach { item ->
            val key = item.organization.storyArcKey
            if (item.organization.storyArc.isNotBlank() && key.isNotBlank()) {
                grouped.getOrPut(key) { ArrayList() }.add(item)
            }
        }
        val missing = LinkedHashMap<String, List<Int>>()
        grouped.forEach { (_, group) ->
            val start = group.map { it.organization.arcIssueRangeStart }.filter { it > 0 }.minOrNull() ?: return@forEach
            val end = group.map { it.organization.arcIssueRangeEnd }.filter { it >= start }.maxOrNull() ?: return@forEach
            if (end - start > 100) return@forEach
            val present = group.mapNotNull { item ->
                val n = item.organization.issueNumber
                if (n > 0.0 && n % 1.0 == 0.0) n.toInt() else null
            }.toSet()
            val absent = (start..end).filter { it !in present }
            if (absent.isNotEmpty()) {
                missing[group.first().organization.storyArc] = absent
            }
        }
        return missing
    }

    fun apply(
        plan: OrganizerPlanResult,
        progress: (done: Int, total: Int, label: String) -> Unit = { _, _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): RunSummary {
        val items = ArrayList<ExecutedItem>(plan.items.size)
        val undoEntries = ArrayList<Pair<File, File>>()
        val total = plan.items.size
        if (!options.copyInsteadOfMove && plan.items.any { it.action == PlannedAction.MOVE }) {
            targetRoot.mkdirs()
        } else if (plan.items.any { it.action == PlannedAction.COPY }) {
            targetRoot.mkdirs()
        }
        var cancelled = false
        for ((index, planItem) in plan.items.withIndex()) {
            if (isCancelled()) {
                cancelled = true
                break
            }
            progress(index, total, planItem.file.name)
            val executed = when (planItem.action) {
                PlannedAction.SKIP_ALREADY_ORGANIZED -> ExecutedItem(
                    planItem, ExecutionStatus.SKIPPED, planItem.file, "уже на месте",
                )
                PlannedAction.SKIP_DUPLICATE -> ExecutedItem(
                    planItem, ExecutionStatus.DUPLICATE, planItem.destination, "идентичный файл уже есть в целевой папке",
                )
                PlannedAction.ERROR -> ExecutedItem(
                    planItem, ExecutionStatus.ERROR, planItem.file, planItem.error ?: "ошибка планирования",
                )
                PlannedAction.COPY -> executeCopy(planItem)
                PlannedAction.MOVE -> executeMove(planItem, undoEntries)
            }
            items.add(executed)
        }
        progress(total, total, "Готово")
        if (!cancelled && options.removeEmptyDirs && !options.copyInsteadOfMove) {
            removeEmptyDirectories()
        }
        // Reports are written even for partial runs (if anything was executed).
        val reportDir = File(targetRoot, ".panel-organizer")
        var undoFile: File? = null
        var csvFile: File? = null
        var jsonFile: File? = null
        runCatching {
            reportDir.mkdirs()
            val stamp = System.currentTimeMillis()
            csvFile = ReportWriter.writeCsv(File(reportDir, "report-$stamp.csv"), items, plan.missingIssues)
            jsonFile = ReportWriter.writeJson(File(reportDir, "report-$stamp.json"), items, plan.missingIssues)
            if (undoEntries.isNotEmpty()) {
                undoFile = ReportWriter.writeUndoManifest(
                    File(reportDir, "undo-$stamp.json"),
                    sourceRoot,
                    targetRoot,
                    undoEntries,
                )
            }
        }
        return RunSummary(
            items = items,
            missingIssues = plan.missingIssues,
            undoManifestFile = undoFile,
            reportCsvFile = csvFile,
            reportJsonFile = jsonFile,
            cancelled = cancelled,
        )
    }

    private fun executeCopy(planItem: PlanItem): ExecutedItem {
        return try {
            val dest = ensureFreeDestination(planItem.destination)
            dest.parentFile?.mkdirs()
            copyVerified(planItem.file, dest)
            ExecutedItem(planItem, ExecutionStatus.COPIED, dest, "скопировано")
        } catch (t: Throwable) {
            ExecutedItem(planItem, ExecutionStatus.ERROR, planItem.destination, t.message ?: "ошибка копирования")
        }
    }

    private fun executeMove(planItem: PlanItem, undoEntries: MutableList<Pair<File, File>>): ExecutedItem {
        return try {
            val source = planItem.file
            val dest = ensureFreeDestination(planItem.destination)
            dest.parentFile?.mkdirs()
            try {
                Files.move(source.toPath(), dest.toPath())
            } catch (_: IOException) {
                // Cross-volume move or locked path: copy + delete.
                copyVerified(source, dest)
                if (!source.delete()) {
                    dest.delete()
                    throw IOException("Не удалось удалить исходный файл после копирования")
                }
            }
            undoEntries.add(source.absoluteFile.normalize() to dest.absoluteFile.normalize())
            ExecutedItem(planItem, ExecutionStatus.MOVED, dest, "перемещено")
        } catch (t: Throwable) {
            ExecutedItem(planItem, ExecutionStatus.ERROR, planItem.destination, t.message ?: "ошибка перемещения")
        }
    }

    private fun ensureFreeDestination(desired: File): File {
        if (!desired.exists()) return desired
        return FileNames.uniqueFile(desired.parentFile, desired.nameWithoutExtension, desired.extension).absoluteFile.normalize()
    }

    private fun copyVerified(source: File, dest: File) {
        Files.copy(source.toPath(), dest.toPath(), StandardCopyOption.COPY_ATTRIBUTES)
        if (dest.length() != source.length()) {
            dest.delete()
            throw IOException("Размер скопированного файла не совпадает с исходным")
        }
    }

    private fun removeEmptyDirectories() {
        val keep = targetRoot.absolutePath.lowercase()
        sourceRoot.walkBottomUp()
            .onEnter { it.name != ".panel-organizer" }
            .filter { dir ->
                dir.isDirectory &&
                    !samePath(dir, sourceRoot) &&
                    !samePath(dir, targetRoot) &&
                    !dir.absolutePath.lowercase().startsWith("$keep${File.separator}") &&
                    dir.name != ".panel-organizer" &&
                    dir.listFiles()?.isEmpty() == true
            }
            .forEach { dir -> runCatching { dir.delete() } }
        // Also drop empty folders inside the target root if they are not target itself.
        if (targetRoot.isDirectory) {
            targetRoot.walkBottomUp()
                .onEnter { it.name != ".panel-organizer" }
                .filter { dir ->
                    dir.isDirectory && !samePath(dir, targetRoot) && dir.name != ".panel-organizer" &&
                        dir.listFiles()?.isEmpty() == true
                }
                .forEach { dir -> runCatching { dir.delete() } }
        }
    }

    private fun sameContent(a: File, b: File): Boolean {
        if (!a.isFile || !b.isFile) return false
        if (a.length() != b.length()) return false
        val hashA = hashCache.getOrPut(a.absolutePath.lowercase()) { ComicArchive.sha256(a) }
        val hashB = hashCache.getOrPut(b.absolutePath.lowercase()) { ComicArchive.sha256(b) }
        return hashA == hashB
    }

    private fun samePath(a: File, b: File): Boolean {
        val left = a.absoluteFile.normalize().path
        val right = b.absoluteFile.normalize().path
        return left.equals(right, ignoreCase = isWindows())
    }

    private fun pathKey(file: File): String = file.absoluteFile.normalize().path.lowercase()

    private fun isWindows(): Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("win")
}
