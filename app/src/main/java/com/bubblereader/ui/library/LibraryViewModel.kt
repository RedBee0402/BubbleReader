package com.bubblereader.ui.library

import android.app.Application
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bubblereader.BubbleReaderApplication
import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.ReadingDirection
import com.bubblereader.data.model.ReadingMode
import com.bubblereader.data.opds.OpdsDownload
import com.bubblereader.data.opds.OpdsFeed
import com.bubblereader.data.organization.EnrichmentProgress
import com.bubblereader.data.stats.ReadingStats
import com.bubblereader.data.stats.ReadingStatsCalculator
import com.bubblereader.worker.BatchImportProgress
import com.bubblereader.worker.ComicQueuePlanner
import com.bubblereader.worker.PendingComicImport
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

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BubbleReaderApplication
    private val comicRepository = app.comicRepository
    private val importManager = app.comicImportManager
    private val opdsClient = app.opdsClient

    val comics: StateFlow<List<ComicEntity>> = comicRepository
        .observeAllComics()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val readingEvents = comicRepository.observeReadingEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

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

    private val _opdsDownloadingTitle = MutableStateFlow<String?>(null)
    val opdsDownloadingTitle: StateFlow<String?> = _opdsDownloadingTitle.asStateFlow()

    val enrichmentProgress: StateFlow<EnrichmentProgress> = app.enrichmentManager.progress

    private var inspectJob: Job? = null

    private fun emitMessage(message: String) {
        _userMessages.trySend(message)
    }

    fun showMessage(message: String) {
        emitMessage(message)
    }

    /**
     * Checks comics against Wikipedia/OpenLibrary and stores story arcs + chronology.
     * [force] re-checks even already confirmed comics; otherwise only local/unconfirmed ones.
     */
    fun runEnrichment(force: Boolean = false) {
        if (app.enrichmentManager.progress.value.isRunning) return
        viewModelScope.launch {
            val result = app.enrichmentManager.enrichAll(
                force = force,
                retryNotFound = !force,
            )
            val summary = if (result.processed == 0) {
                "Все комиксы уже проверены. Нажмите «Заново», чтобы перепроверить всё."
            } else {
                buildString {
                    append("Проверка и организация: подтверждено ${result.verified}, частично ${result.partial}, не найдено ${result.notFound}")
                    if (result.errors > 0) append(", ошибок сети ${result.errors}")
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
                        ?: return@runCatching emptyList<Uri>()
                    val uris = ArrayList<Uri>()
                    val queue = ArrayDeque<DocumentFile>()
                    queue.add(root)
                    while (queue.isNotEmpty() && uris.size < MAX_FOLDER_FILES) {
                        val dir = queue.removeFirst()
                        val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
                        for (child in children) {
                            if (uris.size >= MAX_FOLDER_FILES) break
                            if (child.isDirectory) {
                                queue.add(child)
                            } else if (child.isFile && isSupportedArchiveName(child.name)) {
                                child.uri?.let { uris.add(it) }
                            }
                        }
                    }
                    uris
                }
            }
            val uris = result.getOrElse {
                emitMessage("Не удалось прочитать папку: ${it.message ?: "ошибка доступа"}")
                return@launch
            }
            if (uris.isEmpty()) {
                emitMessage("В выбранной папке не найдено файлов .cbz, .cbr или .pdf.")
                return@launch
            }
            val inspection = importManager.inspectPickedUris(uris)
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
            emitMessage("Удалено: «${comic.title}».")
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

    // ---------------------------------------------------------------------------------------
    // OPDS / Komga catalog
    // ---------------------------------------------------------------------------------------

    suspend fun fetchOpdsFeed(url: String, username: String?, password: String?): Result<OpdsFeed> {
        return runCatching { opdsClient.fetch(url, username, password) }
    }

    fun downloadOpdsEntry(
        download: OpdsDownload,
        title: String,
        username: String?,
        password: String?,
        onFinished: () -> Unit = {},
    ) {
        if (_opdsDownloadingTitle.value != null) return
        _opdsDownloadingTitle.value = title
        viewModelScope.launch {
            val result = runCatching {
                val dir = File(app.cacheDir, "opds_downloads")
                val file = opdsClient.download(download, title, username, password, dir)
                val format = download.format ?: "CBZ"
                importManager.importDownloadedFile(file, title, format)
                    .getOrThrow()
            }
            result.onSuccess {
                emitMessage("Скачано и добавлено в библиотеку: «$title».")
            }.onFailure {
                emitMessage("Не удалось скачать «$title»: ${it.message ?: "ошибка"}")
            }
            _opdsDownloadingTitle.value = null
            onFinished()
        }
    }

    companion object {
        private const val MAX_FOLDER_FILES = 400
    }
}
