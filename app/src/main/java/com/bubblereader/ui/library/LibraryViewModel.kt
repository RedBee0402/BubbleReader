package com.bubblereader.ui.library

import android.app.Application
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bubblereader.BubbleReaderApplication
import com.bubblereader.BuildConfig
import com.bubblereader.data.achievements.AchievementInput
import com.bubblereader.data.achievements.Achievements
import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.db.DeletedComicEntity
import com.bubblereader.data.db.UnlockedAchievementEntity
import com.bubblereader.data.model.ReadingDirection
import com.bubblereader.data.model.ReadingMode
import com.bubblereader.data.organization.EnrichmentProgress
import com.bubblereader.data.organization.FolderHints
import com.bubblereader.data.stats.ReadingStats
import com.bubblereader.data.stats.ReadingStatsCalculator
import com.bubblereader.data.update.InstallResult
import com.bubblereader.data.update.UpdateInfo
import com.bubblereader.worker.BatchImportProgress
import com.bubblereader.worker.ComicEnrichmentWorker
import com.bubblereader.worker.ComicQueuePlanner
import com.bubblereader.worker.PendingComicImport
import com.bubblereader.worker.PickedFolderComic
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UpdateUiState(
    val checking: Boolean = false,
    val info: UpdateInfo? = null,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val downloadedFile: File? = null,
    val error: String? = null,
    val manual: Boolean = false,
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BubbleReaderApplication
    private val comicRepository = app.comicRepository
    private val importManager = app.comicImportManager
    private val updateManager = app.updateManager
    private val preferences = app.appPreferences

    val comics: StateFlow<List<ComicEntity>> = comicRepository
        .observeAllComics()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val readingEvents = comicRepository.observeReadingEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val deletedComics: StateFlow<List<DeletedComicEntity>> = comicRepository
        .observeDeletedComics()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val unlockedAchievements: StateFlow<List<UnlockedAchievementEntity>> = comicRepository
        .observeUnlockedAchievements()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val achievementInput: StateFlow<AchievementInput> = combine(comics, readingEvents, deletedComics) { comicsList, events, deleted ->
        Achievements.buildInput(events = events, comics = comicsList, deletedComics = deleted)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), AchievementInput())

    val stats: StateFlow<ReadingStats> = combine(comics, readingEvents) { comicsList, events ->
        ReadingStatsCalculator.compute(
            events = events,
            comicsById = comicsList.associateBy { it.id },
            todayEpochDay = LocalDate.now().toEpochDay(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), ReadingStats())

    private val _pendingImports = MutableStateFlow<List<PendingComicImport>>(emptyList())
    val pendingImports: StateFlow<List<PendingComicImport>> = _pendingImports.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _importProgress = MutableStateFlow<BatchImportProgress?>(null)
    val importProgress: StateFlow<BatchImportProgress?> = _importProgress.asStateFlow()

    private val _userMessages = Channel<String>(Channel.BUFFERED)
    val userMessages: Flow<String> = _userMessages.receiveAsFlow()

    val enrichmentProgress: StateFlow<EnrichmentProgress> = app.enrichmentManager.progress

    private val _updateState = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _backgroundOrganizationEnabled = MutableStateFlow(preferences.autoOrganizeInBackground)
    val backgroundOrganizationEnabled: StateFlow<Boolean> = _backgroundOrganizationEnabled.asStateFlow()

    private var inspectJob: Job? = null
    private var updateCheckJob: Job? = null
    private var manualEnrichmentRunning: Boolean = false

    init {
        viewModelScope.launch {
            importManager.restoredNotices.collect { notice ->
                if (notice.wasRead) {
                    val progress = if (notice.wasCompleted) {
                        "прочитан полностью"
                    } else {
                        val page = (notice.previousPage + 1).coerceAtMost(notice.totalPages.coerceAtLeast(1))
                        "прогресс восстановлен: стр. $page из ${notice.totalPages.coerceAtLeast(1)}"
                    }
                    emitMessage("Ранее прочитанный комикс «${notice.title}» добавлен снова — $progress.")
                } else {
                    val extra = if (notice.wasFavorite) "избранное восстановлено." else "запись восстановлена."
                    emitMessage("Комикс «${notice.title}» уже был в библиотеке — $extra")
                }
            }
        }
        // Evaluate achievements whenever reading history, library or tombstones change
        // (works even while the user is inside the reader).
        viewModelScope.launch {
            combine(
                comicRepository.observeAllComics(),
                comicRepository.observeReadingEvents(),
                comicRepository.observeDeletedComics(),
                comicRepository.observeUnlockedAchievements(),
            ) { comicsList, events, deleted, unlocked ->
                AchievementSnapshot(comicsList, events, deleted, unlocked)
            }.collect { snapshot ->
                val input = Achievements.buildInput(
                    events = snapshot.events,
                    comics = snapshot.comics,
                    deletedComics = snapshot.deleted,
                )
                val unlockedIds = snapshot.unlocked.map { it.id }.toSet()
                val newlyUnlocked = Achievements.evaluate(input).filterNot { it in unlockedIds }
                if (newlyUnlocked.isNotEmpty()) {
                    comicRepository.unlockAchievements(newlyUnlocked)
                    val titles = newlyUnlocked.mapNotNull { Achievements.byId[it]?.title }
                    if (titles.isNotEmpty()) {
                        val message = if (titles.size <= 3) {
                            "🏆 Открыты достижения: " + titles.joinToString(", ") { "«$it»" }
                        } else {
                            "🏆 Открыто достижений: ${titles.size} — загляните в раздел «Достижения» на полке."
                        }
                        emitMessage(message)
                    }
                }
            }
        }
        // Non-blocking hint after background organization discovers incomplete story arcs.
        viewModelScope.launch {
            var wasRunning = false
            app.enrichmentManager.progress.collect { progress ->
                if (wasRunning && !progress.isRunning && !manualEnrichmentRunning) {
                    val incomplete = StoryArcGrouper.organize(comics.value)
                        .filterIsInstance<LibraryShelfEntry.Arc>()
                        .filter { it.missingIssues.isNotEmpty() }
                    if (incomplete.isNotEmpty()) {
                        val sample = incomplete.take(2).joinToString("; ") { arc ->
                            "«${arc.title}» — не хватает ${StoryArcGrouper.formatMissingIssues(arc.missingIssues, maxItems = 3)}"
                        }
                        emitMessage(
                            "Автоорганизация: в ${incomplete.size} историях(ях) не хватает выпусков ($sample). " +
                                "Это не мешает чтению — подсказки есть на карточках."
                        )
                    }
                }
                wasRunning = progress.isRunning
            }
        }
        // Silent update check on start (throttled to once per 6 hours).
        if (preferences.autoCheckUpdates) {
            val elapsed = System.currentTimeMillis() - preferences.lastUpdateCheckAt
            if (elapsed > UPDATE_CHECK_INTERVAL_MS) {
                checkForUpdate(manual = false)
            }
        }
    }

    private data class AchievementSnapshot(
        val comics: List<ComicEntity>,
        val events: List<com.bubblereader.data.db.ReadingEventEntity>,
        val deleted: List<DeletedComicEntity>,
        val unlocked: List<UnlockedAchievementEntity>,
    )

    private fun emitMessage(message: String) {
        _userMessages.trySend(message)
    }

    fun showMessage(message: String) {
        emitMessage(message)
    }

    // ---------------------------------------------------------------------------------------
    // Background organization
    // ---------------------------------------------------------------------------------------

    fun setBackgroundOrganizationEnabled(enabled: Boolean) {
        preferences.autoOrganizeInBackground = enabled
        _backgroundOrganizationEnabled.value = enabled
        if (enabled) {
            ComicEnrichmentWorker.enqueue(app)
            ComicEnrichmentWorker.syncPeriodicSchedule(app, enabled = true)
            emitMessage("Фоновая автоорганизация включена: проверка после импорта и каждые 6 часов.")
        } else {
            ComicEnrichmentWorker.syncPeriodicSchedule(app, enabled = false)
            emitMessage("Фоновая автоорганизация выключена. Ручная проверка остаётся доступной.")
        }
    }

    // ---------------------------------------------------------------------------------------
    // In-app updates (GitHub Releases)
    // ---------------------------------------------------------------------------------------

    fun checkForUpdate(manual: Boolean) {
        val state = _updateState.value
        if (state.checking || state.downloading) return
        if (updateCheckJob?.isActive == true) return
        _updateState.value = state.copy(checking = true, error = null, manual = manual)
        updateCheckJob = viewModelScope.launch {
            val result = runCatching { updateManager.checkLatest(BuildConfig.VERSION_NAME) }
            preferences.lastUpdateCheckAt = System.currentTimeMillis()
            result.onSuccess { info ->
                if (info != null) {
                    val previous = _updateState.value
                    val sameRelease = previous.info?.tag == info.tag
                    _updateState.value = previous.copy(
                        checking = false,
                        info = info,
                        downloadedFile = if (sameRelease) previous.downloadedFile else null,
                        progress = if (sameRelease) previous.progress else 0f,
                        error = null,
                    )
                    if (!manual && preferences.lastNotifiedUpdateTag != info.tag) {
                        preferences.lastNotifiedUpdateTag = info.tag
                        emitMessage("Доступно обновление «Панель ${info.version}» — откройте «Ещё → Проверить обновления».")
                    } else if (manual) {
                        emitMessage("Доступно обновление «Панель ${info.version}».")
                    }
                } else {
                    _updateState.value = _updateState.value.copy(
                        checking = false,
                        info = null,
                        downloadedFile = null,
                        progress = 0f,
                        error = null,
                    )
                    if (manual) {
                        emitMessage("У вас последняя версия «Панель ${BuildConfig.VERSION_NAME}».")
                    }
                }
            }.onFailure { error ->
                _updateState.value = _updateState.value.copy(
                    checking = false,
                    error = error.message ?: "ошибка сети",
                )
                if (manual) {
                    emitMessage("Не удалось проверить обновления: ${error.message ?: "ошибка сети"}")
                }
            }
        }
    }

    fun downloadUpdate() {
        val state = _updateState.value
        val info = state.info ?: return
        if (state.downloading || state.checking) return
        _updateState.value = state.copy(downloading = true, progress = 0f, error = null)
        viewModelScope.launch {
            runCatching {
                updateManager.downloadApk(info) { progress ->
                    _updateState.value = _updateState.value.copy(progress = progress.coerceIn(0f, 1f))
                }
            }.onSuccess { file ->
                _updateState.value = _updateState.value.copy(
                    downloading = false,
                    progress = 1f,
                    downloadedFile = file,
                    error = null,
                )
            }.onFailure { error ->
                _updateState.value = _updateState.value.copy(
                    downloading = false,
                    progress = 0f,
                    error = error.message ?: "Не удалось скачать обновление.",
                )
            }
        }
    }

    fun installUpdate() {
        val file = _updateState.value.downloadedFile ?: return
        when (val result = updateManager.installApk(file)) {
            InstallResult.Started -> {
                _updateState.value = _updateState.value.copy(error = null)
                emitMessage("Установщик запущен — подтвердите обновление.")
            }
            InstallResult.PermissionRequired -> {
                emitMessage("Разрешите установку из этого приложения в открывшихся настройках и нажмите «Установить» ещё раз.")
            }
            is InstallResult.Failed -> {
                _updateState.value = _updateState.value.copy(error = result.message)
            }
        }
    }

    fun openUpdatePage() {
        val url = _updateState.value.info?.pageUrl?.takeIf { it.isNotBlank() } ?: return
        runCatching {
            app.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /**
     * Checks comics against Wikipedia/OpenLibrary and stores story arcs + chronology.
     * [force] re-checks even already confirmed comics; otherwise only local/unconfirmed ones.
     */
    fun runEnrichment(force: Boolean = false) {
        if (app.enrichmentManager.progress.value.isRunning) return
        manualEnrichmentRunning = true
        viewModelScope.launch {
            val result = try {
                app.enrichmentManager.enrichAll(
                    force = force,
                    retryNotFound = !force,
                )
            } finally {
                manualEnrichmentRunning = false
            }
            val incompleteArcs = StoryArcGrouper.organize(comics.value)
                .filterIsInstance<LibraryShelfEntry.Arc>()
                .count { it.missingIssues.isNotEmpty() }
            val summary = if (result.processed == 0) {
                "Все комиксы уже проверены. Нажмите «Проверить всё заново», чтобы перепроверить всё."
            } else {
                buildString {
                    append("Проверка и организация: подтверждено ${result.verified}, частично ${result.partial}, не найдено ${result.notFound}")
                    if (result.errors > 0) append(", ошибок сети ${result.errors}")
                    if (incompleteArcs > 0) append(". Неполных историй: $incompleteArcs — подсказки на карточках")
                    append(".")
                }
            }
            emitMessage(summary)
        }
    }

    fun onComicFilesPicked(uris: List<Uri>) {
        if (uris.isEmpty() || _isImporting.value || inspectJob?.isActive == true) return
        inspectJob = viewModelScope.launch {
            val inspection = importManager.inspectPickedUris(uris)
            if (_isImporting.value) return@launch
            if (inspection.validItems.isEmpty()) {
                emitMessage("Поддерживаются файлы .cbz, .cbr и .pdf.")
            } else {
                _pendingImports.value = inspection.validItems
                if (inspection.skippedCount > 0) {
                    emitMessage("Пропущено неподдерживаемых файлов: ${inspection.skippedCount}.")
                }
            }
        }
    }

    /** Recursively scans a folder picked through the system tree picker (local or cloud provider). */
    fun onFolderPicked(treeUri: Uri) {
        if (_isImporting.value || inspectJob?.isActive == true) return
        inspectJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val root = DocumentFile.fromTreeUri(app, treeUri)
                        ?: return@runCatching emptyList<PickedFolderComic>()
                    val rootName = runCatching { root.name }.getOrNull()?.trim().orEmpty()
                    val files = ArrayList<PickedFolderComic>()
                    // Each queue item carries its relative folder path, so a collection that is already
                    // sorted into folders ("Marvel/X-Men/Dark Phoenix Saga/...") keeps that structure.
                    val queue = ArrayDeque<Pair<DocumentFile, String>>()
                    queue.add(root to FolderHints.normalizePath(rootName))
                    // No artificial cap: scan the whole selected tree and import every comic found.
                    while (queue.isNotEmpty()) {
                        val (dir, folderPath) = queue.removeFirst()
                        val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
                        for (child in children) {
                            if (child.isDirectory) {
                                queue.add(child to FolderHints.joinPath(folderPath, child.name))
                            } else if (child.isFile && isSupportedArchiveName(child.name)) {
                                child.uri?.let { files.add(PickedFolderComic(it, folderPath)) }
                            }
                        }
                    }
                    files
                }
            }
            val files = result.getOrElse {
                emitMessage("Не удалось прочитать папку: ${it.message ?: "ошибка доступа"}")
                return@launch
            }
            if (files.isEmpty()) {
                emitMessage("В выбранной папке не найдено файлов .cbz, .cbr или .pdf.")
                return@launch
            }
            val inspection = importManager.inspectPickedFolderFiles(files)
            if (inspection.validItems.isEmpty()) {
                emitMessage("В папке не найдено поддерживаемых комиксов.")
            } else {
                _pendingImports.value = inspection.validItems
                if (inspection.skippedCount > 0) {
                    emitMessage("Пропущено файлов: ${inspection.skippedCount}.")
                }
            }
        }
    }

    private fun isSupportedArchiveName(name: String?): Boolean {
        val lower = name?.lowercase() ?: return false
        return lower.endsWith(".cbz") || lower.endsWith(".cbr") || lower.endsWith(".pdf") ||
            lower.endsWith(".zip") || lower.endsWith(".rar")
    }

    fun removePendingImport(item: PendingComicImport) {
        if (_isImporting.value) return
        _pendingImports.value = _pendingImports.value.filterNot { it.uri == item.uri }
    }

    fun dismissImportDialog() {
        if (!_isImporting.value) _pendingImports.value = emptyList()
    }

    fun confirmBatchImport(
        singleTitleOverride: String?,
        readingDirection: ReadingDirection,
        readingMode: ReadingMode = ReadingMode.PAGED,
    ) {
        val items = _pendingImports.value
        if (items.isEmpty() || _isImporting.value) return
        _isImporting.value = true
        val initialTitle = if (items.size == 1 && !singleTitleOverride.isNullOrBlank()) {
            singleTitleOverride
        } else {
            items.first().suggestedTitle
        }
        _importProgress.value = BatchImportProgress(1, items.size, initialTitle)
        viewModelScope.launch {
            try {
                val result = importManager.importComicsBatch(
                    items = items,
                    readingDirection = readingDirection,
                    readingMode = readingMode,
                    singleTitleOverride = singleTitleOverride,
                    onProgress = { progress -> _importProgress.value = progress },
                )
                _pendingImports.value = emptyList()
                val parts = ArrayList<String>()
                if (result.importedComicIds.isNotEmpty()) parts.add("Добавлено: ${result.importedComicIds.size}")
                if (result.updatedFolderPaths > 0) parts.add("Обновлено по папкам: ${result.updatedFolderPaths}")
                if (result.failedTitles.isNotEmpty()) parts.add("Ошибок: ${result.failedTitles.size}")
                emitMessage(parts.joinToString(" • ").ifBlank { "Импорт завершён." })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitMessage(e.message ?: "Не удалось импортировать комиксы.")
            } finally {
                _isImporting.value = false
                _importProgress.value = null
            }
        }
    }

    fun toggleFavorite(comic: ComicEntity) {
        val next = !comic.isFavorite
        viewModelScope.launch {
            comicRepository.setFavorite(comic.id, next)
        }
    }

    fun toggleReadingDirection(comic: ComicEntity) {
        val next = if (comic.readingDirection == ReadingDirection.LTR) ReadingDirection.RTL else ReadingDirection.LTR
        viewModelScope.launch {
            comicRepository.updateReadingDirection(comic.id, next)
            emitMessage(if (next == ReadingDirection.RTL) "Направление: манга (справа налево)." else "Направление: западные комиксы (слева направо).")
        }
    }

    fun toggleReadingMode(comic: ComicEntity) {
        val next = when (comic.readingMode) {
            ReadingMode.PAGED -> ReadingMode.VERTICAL
            ReadingMode.VERTICAL -> ReadingMode.WEBTOON
            ReadingMode.WEBTOON -> ReadingMode.PAGED
        }
        viewModelScope.launch {
            comicRepository.updateReadingMode(comic.id, next)
            val label = when (next) {
                ReadingMode.PAGED -> "постраничный"
                ReadingMode.VERTICAL -> "вертикальный"
                ReadingMode.WEBTOON -> "вебтун"
            }
            emitMessage("Режим чтения: $label.")
        }
    }

    fun setReadingMode(comic: ComicEntity, mode: ReadingMode) {
        viewModelScope.launch { comicRepository.updateReadingMode(comic.id, mode) }
    }

    fun toggleComicCompleted(comic: ComicEntity) {
        val nextCompleted = !comic.isCompleted
        val resetPage = !nextCompleted && comic.pageCount > 0 && comic.lastReadPage >= comic.pageCount - 1
        viewModelScope.launch {
            comicRepository.setComicCompleted(comic.id, nextCompleted, resetPage)
            emitMessage(
                if (nextCompleted) "Отмечено как прочитанное: «${comic.title}»."
                else "Отмечено как непрочитанное: «${comic.title}»."
            )
        }
    }

    fun setRunCompleted(runTitle: String, comics: List<ComicEntity>, isCompleted: Boolean) {
        if (comics.isEmpty()) return
        viewModelScope.launch {
            comicRepository.setComicsCompleted(comics.map { it.id }, isCompleted)
            emitMessage(
                if (isCompleted) "Все выпуски «$runTitle» отмечены прочитанными."
                else "Все выпуски «$runTitle» отмечены непрочитанными."
            )
        }
    }

    fun reindexComic(comicId: Long) {
        viewModelScope.launch {
            comicRepository.reindexComic(comicId)
            emitMessage("Комикс поставлен в очередь сканирования.")
        }
    }

    fun deleteComic(comic: ComicEntity) {
        viewModelScope.launch {
            comicRepository.deleteComic(comic)
            emitMessage("Удалено: «${comic.title}». Прогресс сохранён — при повторной загрузке комикс будет узнан.")
        }
    }

    // ---------------------------------------------------------------------------------------
    // Backup / restore (SAF)
    // ---------------------------------------------------------------------------------------

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = comicRepository.exportBackupJson()
                    val stream = app.contentResolver.openOutputStream(uri, "wt")
                        ?: error("Не удалось открыть файл для записи")
                    stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
            }
            result.onSuccess { emitMessage("Резервная копия сохранена.") }
                .onFailure { emitMessage("Ошибка экспорта: ${it.message ?: "неизвестная ошибка"}") }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = app.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.reader(Charsets.UTF_8).readText()
                    } ?: error("Не удалось открыть файл")
                    comicRepository.importBackupJson(text)
                }
            }
            result.onSuccess { restored ->
                val skipped = if (restored.skippedComics > 0) ", пропущено: ${restored.skippedComics}" else ""
                emitMessage("Восстановлено комиксов: ${restored.restoredComics}$skipped • событий чтения: ${restored.restoredEvents}")
            }.onFailure {
                emitMessage("Ошибка импорта: ${it.message ?: "неизвестная ошибка"}")
            }
        }
    }

    companion object {
        private const val UPDATE_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
    }
}
