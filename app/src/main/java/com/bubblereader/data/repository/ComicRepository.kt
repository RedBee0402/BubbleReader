package com.bubblereader.data.repository

import androidx.room.withTransaction
import com.bubblereader.comic.CbrPageSource
import com.bubblereader.comic.ComicPageSource
import com.bubblereader.comic.ComicPageSourceFactory
import com.bubblereader.data.FileHash
import com.bubblereader.data.backup.BackupManager
import com.bubblereader.data.backup.BackupRestoreResult
import com.bubblereader.data.db.AchievementDao
import com.bubblereader.data.db.BubbleReaderDatabase
import com.bubblereader.data.db.ChapterDao
import com.bubblereader.data.db.ChapterEntity
import com.bubblereader.data.db.ComicDao
import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.db.DeletedComicDao
import com.bubblereader.data.db.DeletedComicEntity
import com.bubblereader.data.db.ReadingEventDao
import com.bubblereader.data.db.ReadingEventEntity
import com.bubblereader.data.db.UnlockedAchievementEntity
import com.bubblereader.data.model.ReadingDirection
import com.bubblereader.data.model.ReadingMode
import com.bubblereader.data.organization.OrganizationText
import com.bubblereader.data.stats.ReadingStats
import com.bubblereader.data.stats.ReadingStatsCalculator
import com.bubblereader.detection.ChapterDetector
import com.bubblereader.worker.ComicImportManager
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ComicRepository(
    private val comicDao: ComicDao,
    private val chapterDao: ChapterDao,
    private val readingEventDao: ReadingEventDao,
    private val deletedComicDao: DeletedComicDao,
    private val achievementDao: AchievementDao,
    private val importManager: ComicImportManager,
    private val cacheDir: File,
    private val database: BubbleReaderDatabase,
) {
    private val comicLocks = ConcurrentHashMap<Long, Mutex>()
    private val chapterScanLocks = ConcurrentHashMap<Long, Mutex>()
    private val backupManager = BackupManager(database)

    private fun lockFor(comicId: Long): Mutex = comicLocks.computeIfAbsent(comicId) { Mutex() }
    private fun chapterScanLockFor(comicId: Long): Mutex = chapterScanLocks.computeIfAbsent(comicId) { Mutex() }

    fun observeAllComics(): Flow<List<ComicEntity>> = comicDao.observeAllComics()

    fun observeComic(comicId: Long): Flow<ComicEntity?> = comicDao.observeComic(comicId)

    fun observeChaptersForComic(comicId: Long): Flow<List<ChapterEntity>> =
        chapterDao.observeChaptersForComic(comicId)

    fun observeReadingEvents(): Flow<List<ReadingEventEntity>> = readingEventDao.observeAllEvents()

    fun observeDeletedComics(): Flow<List<DeletedComicEntity>> = deletedComicDao.observeAll()

    fun observeUnlockedAchievements(): Flow<List<UnlockedAchievementEntity>> = achievementDao.observeAll()

    suspend fun unlockAchievements(ids: List<String>) {
        if (ids.isEmpty()) return
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            achievementDao.insertAll(ids.map { UnlockedAchievementEntity(id = it, unlockedAt = now) })
        }
    }

    suspend fun updateLastReadPage(comicId: Long, pageIndex: Int) {
        withContext(Dispatchers.IO) { comicDao.updateLastReadPage(comicId, pageIndex) }
    }

    suspend fun setComicCompleted(
        comicId: Long,
        isCompleted: Boolean,
        resetPageIfUnread: Boolean = false,
    ) {
        withContext(Dispatchers.IO) {
            if (!isCompleted && resetPageIfUnread) {
                comicDao.updateCompletedAndPage(comicId, false, 0)
            } else {
                comicDao.updateCompleted(comicId, isCompleted)
            }
        }
    }

    suspend fun setComicsCompleted(comicIds: List<Long>, isCompleted: Boolean) {
        if (comicIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            database.withTransaction {
                comicIds.distinct().chunked(SQLITE_MAX_BIND_ARGS).forEach { chunk ->
                    if (isCompleted) {
                        comicDao.updateCompletedForComics(chunk, true)
                    } else {
                        comicDao.markComicsUnreadAndResetFinishedPages(chunk)
                    }
                }
            }
        }
    }

    suspend fun getComicById(comicId: Long): ComicEntity? = withContext(Dispatchers.IO) {
        comicDao.getComicById(comicId)
    }

    suspend fun updateReadingMode(comicId: Long, newMode: ReadingMode) {
        withContext(Dispatchers.IO) { comicDao.updateReadingMode(comicId, newMode) }
    }

    suspend fun updateReadingDirection(comicId: Long, newDirection: ReadingDirection) {
        withContext(Dispatchers.IO) { comicDao.updateReadingDirection(comicId, newDirection) }
    }

    suspend fun setFavorite(comicId: Long, isFavorite: Boolean) {
        withContext(Dispatchers.IO) { comicDao.updateFavorite(comicId, isFavorite) }
    }

    suspend fun recordReadingEvent(comicId: Long, pageIndex: Int) {
        withContext(Dispatchers.IO) {
            readingEventDao.insertEvent(
                ReadingEventEntity(comicId = comicId, pageIndex = pageIndex, timestamp = System.currentTimeMillis())
            )
        }
    }

    suspend fun getReadingStats(): ReadingStats = withContext(Dispatchers.IO) {
        val comics = comicDao.getAllComicsOnce().associateBy { it.id }
        val events = readingEventDao.getAllEvents()
        ReadingStatsCalculator.compute(
            events = events,
            comicsById = comics,
            todayEpochDay = LocalDate.now().toEpochDay(),
        )
    }

    suspend fun exportBackupJson(): String = backupManager.exportJson()

    suspend fun importBackupJson(json: String): BackupRestoreResult = backupManager.importJson(json)

    suspend fun scanChaptersForComic(
        comicId: Long,
        onProgress: ((scanned: Int, total: Int) -> Unit)? = null,
    ): Result<List<ChapterEntity>> = withContext(Dispatchers.IO) {
        chapterScanLockFor(comicId).withLock {
            try {
                val comic = comicDao.getComicById(comicId)
                    ?: return@withLock Result.success(emptyList())
                val source = openPageSourceOrNull(comic)
                    ?: return@withLock Result.failure(IllegalStateException("Не удалось открыть файл комикса"))

                val detected = try {
                    ChapterDetector.detect(
                        pageSource = source,
                        comicTitle = comic.title,
                        bubbleCountsByPage = emptyMap(),
                        onProgress = onProgress,
                    )
                } finally {
                    runCatching { source.close() }
                }

                val entities = detected.map { it.toEntity(comicId) }
                val saved = database.withTransaction {
                    if (comicDao.getComicById(comicId) == null) {
                        return@withTransaction emptyList()
                    }
                    chapterDao.replaceChaptersForComic(comicId, entities)
                    comicDao.updateChaptersScanned(comicId, true)
                    entities
                }
                Result.success(saved)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    suspend fun toggleChapterStartAtPage(
        comicId: Long,
        pageIndex: Int,
        totalPages: Int,
        customTitle: String? = null,
    ) = withContext(Dispatchers.IO) {
        if (totalPages <= 1 || pageIndex !in 1 until totalPages) return@withContext
        chapterScanLockFor(comicId).withLock {
            database.withTransaction {
                if (comicDao.getComicById(comicId) == null) return@withTransaction
                val current = chapterDao.getChaptersForComic(comicId)
                val existingStarts = if (current.isEmpty()) {
                    linkedMapOf(0 to "Глава 1")
                } else {
                    LinkedHashMap<Int, String>().apply {
                        for (c in current) {
                            put(c.startPage.coerceIn(0, totalPages - 1), c.title)
                        }
                        if (!containsKey(0)) put(0, "Глава 1")
                    }
                }

                if (existingStarts.containsKey(pageIndex)) {
                    existingStarts.remove(pageIndex)
                } else {
                    existingStarts[pageIndex] = customTitle?.trim().orEmpty()
                }

                val sortedStarts = existingStarts.entries.sortedBy { it.key }
                if (sortedStarts.size < 2) {
                    chapterDao.deleteChaptersForComic(comicId)
                } else {
                    var autoNum = 1
                    val updated = sortedStarts.mapIndexed { idx, (start, title) ->
                        val end = if (idx + 1 < sortedStarts.size) {
                            (sortedStarts[idx + 1].key - 1).coerceAtLeast(start)
                        } else {
                            totalPages - 1
                        }
                        val resolvedTitle = title.ifBlank { "Глава $autoNum" }
                        autoNum++
                        ChapterEntity(
                            comicId = comicId,
                            chapterIndex = idx,
                            title = resolvedTitle,
                            startPage = start,
                            endPage = end,
                            source = ChapterEntity.SOURCE_MANUAL,
                        )
                    }
                    chapterDao.replaceChaptersForComic(comicId, updated)
                }
                comicDao.updateChaptersScanned(comicId, true)
            }
        }
    }

    /** Reads ComicInfo.xml from the archive if present. Used by the offline "О комиксе" panel. */
    suspend fun readComicInfoXml(comic: ComicEntity): String? = withContext(Dispatchers.IO) {
        val source = openPageSourceOrNull(comic) ?: return@withContext null
        try {
            runCatching { source.readComicInfoXml() }.getOrNull()
        } finally {
            runCatching { source.close() }
        }
    }

    private fun openPageSourceOrNull(comic: ComicEntity?): ComicPageSource? {
        if (comic == null || comic.localFilePath.isBlank()) return null
        val file = File(comic.localFilePath)
        if (!file.exists()) return null
        return runCatching { ComicPageSourceFactory.open(file, comic.format, cacheDir) }.getOrNull()
    }

    suspend fun reindexComic(comicId: Long) {
        importManager.enqueueReindex(comicId)
    }

    suspend fun deleteComic(comic: ComicEntity) {
        withContext(Dispatchers.IO) {
            importManager.cancelWork(comic.id)
            lockFor(comic.id).withLock {
                // Remember the deleted comic (hash + reading progress) before removing the file,
                // so re-importing the same archive can recognise it as already read.
                val comicFile = comic.localFilePath.takeIf { it.isNotBlank() }?.let { File(it) }
                val hash = comic.contentHash.ifBlank {
                    comicFile?.takeIf { it.exists() }?.let { runCatching { FileHash.sha256(it) }.getOrDefault("") }.orEmpty()
                }
                val normalizedTitle = OrganizationText.normalize(comic.title)
                val existing = (if (hash.isNotBlank()) deletedComicDao.findByHash(hash) else null)
                    ?: deletedComicDao.findByTitleAndPageCount(normalizedTitle, comic.pageCount)
                val tombstone = (existing ?: DeletedComicEntity(
                    contentHash = hash,
                    normalizedTitle = normalizedTitle,
                    title = comic.title,
                )).copy(
                    contentHash = hash.ifBlank { existing?.contentHash.orEmpty() },
                    normalizedTitle = normalizedTitle,
                    title = comic.title,
                    seriesName = comic.seriesName,
                    issueNumber = comic.issueNumber,
                    storyArc = comic.storyArc,
                    storyArcKey = comic.storyArcKey,
                    sourceFolderPath = comic.sourceFolderPath,
                    arcStartYear = comic.arcStartYear,
                    arcStartMonth = comic.arcStartMonth,
                    chronologyYear = comic.chronologyYear,
                    chronologyMonth = comic.chronologyMonth,
                    lastReadPage = comic.lastReadPage,
                    pageCount = comic.pageCount,
                    isCompleted = comic.isCompleted,
                    isFavorite = comic.isFavorite,
                    wasRead = comic.isCompleted || comic.lastReadPage > 0,
                    deletedAt = System.currentTimeMillis(),
                )
                if (existing != null) {
                    deletedComicDao.update(tombstone)
                } else {
                    deletedComicDao.insert(tombstone)
                }
                comicDao.deleteComicById(comic.id)
                if (comic.localFilePath.isNotBlank()) {
                    runCatching { CbrPageSource.clearCacheForFile(cacheDir, File(comic.localFilePath)) }
                    runCatching { File(comic.localFilePath).delete() }
                }
                if (comic.coverImagePath.isNotBlank()) {
                    runCatching { File(comic.coverImagePath).delete() }
                }
            }
        }
    }

    companion object {
        private const val SQLITE_MAX_BIND_ARGS = 900
    }
}
