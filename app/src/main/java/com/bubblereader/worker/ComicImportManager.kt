package com.bubblereader.worker

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.room.withTransaction
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.bubblereader.comic.CbrPageSource
import com.bubblereader.comic.ComicFormatDetector
import com.bubblereader.comic.ComicPageSourceFactory
import com.bubblereader.comic.NaturalSortComparator
import com.bubblereader.data.FileHash
import com.bubblereader.data.db.BubbleReaderDatabase
import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.MetadataStatus
import com.bubblereader.data.model.ProcessingStatus
import com.bubblereader.data.model.ReadingDirection
import com.bubblereader.data.model.ReadingMode
import com.bubblereader.data.organization.FolderHints
import com.bubblereader.data.organization.OrganizationText
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

data class RestoredComicNotice(
    val title: String,
    val previousPage: Int,
    val totalPages: Int,
    val wasCompleted: Boolean,
    val wasRead: Boolean,
    val wasFavorite: Boolean = false,
)

class ComicImportManager(
    context: Context,
    private val database: BubbleReaderDatabase,
) {
    private val appContext = context.applicationContext
    private val comicDao = database.comicDao()
    private val deletedComicDao = database.deletedComicDao()
    private val _restoredNotices = MutableSharedFlow<RestoredComicNotice>(extraBufferCapacity = 32)
    val restoredNotices: SharedFlow<RestoredComicNotice> = _restoredNotices.asSharedFlow()
    private val comicsDir = File(appContext.filesDir, "comics").apply { mkdirs() }
    private val coversDir = File(appContext.filesDir, "covers").apply { mkdirs() }
    private val workManager = WorkManager.getInstance(appContext)
    private val enqueueMutex = Mutex()
    private val lastCreatedTimestamp = AtomicLong(0L)
    private val updatedFolderPathCounter = java.util.concurrent.atomic.AtomicInteger(0)

    fun inspectPickedUri(uri: Uri, folderPath: String = ""): PendingComicImport? {
        val displayName = resolveDisplayName(uri) ?: "Без названия"
        val mimeType = runCatching { appContext.contentResolver.getType(uri) }.getOrNull().orEmpty()
        val format = ComicFormatDetector.detectFromMetadata(displayName, mimeType)
            ?: sniffFormatFromUri(uri)
            ?: return null
        val suggestedTitle = displayName
            .substringBeforeLast('.')
            .replace('_', ' ')
            .trim()
            .ifBlank { "Без названия" }
        return PendingComicImport(
            uri = uri,
            suggestedTitle = suggestedTitle,
            format = format,
            folderPath = FolderHints.normalizePath(folderPath),
        )
    }

    suspend fun inspectPickedUris(uris: List<Uri>): BatchUriInspection = withContext(Dispatchers.IO) {
        inspectItems(uris.distinct().map { PickedFolderComic(it, "") })
    }

    /** Inspects files discovered in a folder tree, preserving each file's relative folder path. */
    suspend fun inspectPickedFolderFiles(files: List<PickedFolderComic>): BatchUriInspection = withContext(Dispatchers.IO) {
        val unique = LinkedHashMap<Uri, PickedFolderComic>()
        files.forEach { unique.putIfAbsent(it.uri, it) }
        inspectItems(unique.values.toList())
    }

    private suspend fun inspectItems(files: List<PickedFolderComic>): BatchUriInspection {
        val valid = ArrayList<PendingComicImport>(files.size)
        var skipped = 0
        for (file in files) {
            val inspected = inspectPickedUri(file.uri, file.folderPath)
            if (inspected != null) {
                valid.add(inspected)
            } else {
                skipped++
            }
            yield()
        }
        valid.sortWith { a, b ->
            val folderCompare = a.folderPath.lowercase(Locale.ROOT).compareTo(b.folderPath.lowercase(Locale.ROOT))
            if (folderCompare != 0) folderCompare else NaturalSortComparator.compare(a.suggestedTitle, b.suggestedTitle)
        }
        return BatchUriInspection(validItems = valid, skippedCount = skipped)
    }

    suspend fun importComic(
        pending: PendingComicImport,
        title: String,
        readingDirection: ReadingDirection,
        readingMode: ReadingMode = ReadingMode.PAGED,
    ): Result<Long> = withContext(Dispatchers.IO) {
        val extension = extensionFor(pending.format)
        val fileId = UUID.randomUUID().toString()
        val destFile = File(comicsDir, "$fileId.$extension")
        val coverFile = File(coversDir, "$fileId.jpg")
        try {
            val inputStream = appContext.contentResolver.openInputStream(pending.uri)
                ?: throw IOException("Не удалось открыть выбранный файл.")
            inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 32768)
                    output.fd.sync()
                }
            }
            registerImportedFile(
                destFile = destFile,
                coverFile = coverFile,
                title = title.trim().ifBlank { pending.suggestedTitle },
                fallbackFormat = pending.format,
                readingDirection = readingDirection,
                readingMode = readingMode,
                folderPath = pending.folderPath,
            )
        } catch (ce: CancellationException) {
            cleanupFailedImport(destFile, coverFile)
            throw ce
        } catch (t: Throwable) {
            cleanupFailedImport(destFile, coverFile)
            Result.failure(t)
        }
    }

    private suspend fun registerImportedFile(
        destFile: File,
        coverFile: File,
        title: String,
        fallbackFormat: String,
        readingDirection: ReadingDirection,
        readingMode: ReadingMode,
        folderPath: String = "",
    ): Result<Long> {
        val actualFormat = ComicFormatDetector.detectFromFile(destFile) ?: fallbackFormat
        val pageCount = ComicPageSourceFactory.open(destFile, actualFormat, appContext.cacheDir).use { source ->
            val count = source.pageCount
            if (count <= 0) {
                throw IllegalArgumentException("В архиве нет читаемых страниц.")
            }
            val coverBitmap = source.decodePage(0, COVER_MAX_DIMENSION)
            if (coverBitmap != null) {
                try {
                    val compressed = FileOutputStream(coverFile).use { out ->
                        coverBitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                    }
                    if (!compressed) coverFile.delete()
                } finally {
                    if (!coverBitmap.isRecycled) coverBitmap.recycle()
                }
            }
            count
        }
        val contentHash = runCatching { FileHash.sha256(destFile) }.getOrDefault("")
        val normalizedFolderPath = FolderHints.normalizePath(folderPath)
        // Re-importing a file that is already in the library must not create a duplicate.
        // If it now comes from a folder tree, refresh the stored folder path and re-run
        // organization so the folder hierarchy is taken into account for the existing entry.
        if (contentHash.isNotBlank()) {
            val existingComic = comicDao.getComicByContentHash(contentHash)
            if (existingComic != null) {
                if (normalizedFolderPath.isNotBlank() && normalizedFolderPath != existingComic.sourceFolderPath) {
                    comicDao.updateComic(
                        existingComic.copy(
                            sourceFolderPath = normalizedFolderPath,
                            metadataStatus = MetadataStatus.LOCAL,
                            metadataSource = "",
                            metadataNote = "Структура папок обновлена — ожидает повторной проверки",
                            metadataCheckedAt = 0L,
                            storyArc = "",
                            storyArcKey = "",
                            arcStartYear = 0,
                            arcStartMonth = 0,
                            arcIssueRangeStart = 0,
                            arcIssueRangeEnd = 0,
                        )
                    )
                    updatedFolderPathCounter.incrementAndGet()
                    runCatching { ComicEnrichmentWorker.enqueue(appContext) }
                }
                cleanupFailedImport(destFile, coverFile)
                return Result.success(existingComic.id)
            }
        }
        val normalizedTitle = OrganizationText.normalize(title)
        // Recognise a previously deleted comic by file hash, with title+pageCount as a fallback.
        val tombstone = (if (contentHash.isNotBlank()) deletedComicDao.findByHash(contentHash) else null)
            ?: deletedComicDao.findByTitleAndPageCount(normalizedTitle, pageCount)
        val restoredPage = tombstone?.lastReadPage?.coerceIn(0, (pageCount - 1).coerceAtLeast(0)) ?: 0
        val restoredCompleted = tombstone?.isCompleted == true
        val entity = ComicEntity(
            title = title,
            localFilePath = destFile.absolutePath,
            coverImagePath = if (coverFile.exists() && coverFile.length() > 0L) coverFile.absolutePath else "",
            format = actualFormat,
            pageCount = pageCount,
            readingDirection = readingDirection,
            readingMode = readingMode,
            processingStatus = ProcessingStatus.QUEUED,
            processedPages = 0,
            estimatedSecondsRemaining = 1,
            lastReadPage = restoredPage,
            isCompleted = restoredCompleted,
            isFavorite = tombstone?.isFavorite == true,
            seriesName = tombstone?.seriesName.orEmpty(),
            issueNumber = tombstone?.issueNumber ?: 0.0,
            storyArc = tombstone?.storyArc.orEmpty(),
            storyArcKey = tombstone?.storyArcKey.orEmpty(),
            arcStartYear = tombstone?.arcStartYear ?: 0,
            arcStartMonth = tombstone?.arcStartMonth ?: 0,
            chronologyYear = tombstone?.chronologyYear ?: 0,
            chronologyMonth = tombstone?.chronologyMonth ?: 0,
            contentHash = contentHash,
            sourceFolderPath = normalizedFolderPath.ifBlank { tombstone?.sourceFolderPath.orEmpty() },
            createdAt = nextMonotonicTimestamp(),
        )
        val comicId = comicDao.insertComic(entity)
        if (tombstone != null) {
            if (tombstone.wasRead) {
                runCatching {
                    deletedComicDao.update(tombstone.copy(restoreCount = tombstone.restoreCount + 1))
                }
            }
            val notice = RestoredComicNotice(
                title = title,
                previousPage = restoredPage,
                totalPages = pageCount,
                wasCompleted = restoredCompleted,
                wasRead = tombstone.wasRead || restoredCompleted,
                wasFavorite = tombstone.isFavorite,
            )
            _restoredNotices.tryEmit(notice)
        }
        try {
            enqueueQueueProcessing()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Comic $comicId imported, but failed to enqueue background scan", t)
        }
        return Result.success(comicId)
    }

    private fun cleanupFailedImport(destFile: File, coverFile: File) {
        runCatching { CbrPageSource.clearCacheForFile(appContext.cacheDir, destFile) }
        destFile.delete()
        coverFile.delete()
    }

    private fun extensionFor(format: String): String = when (format.uppercase(Locale.ROOT)) {
        ComicFormatDetector.FORMAT_PDF -> "pdf"
        ComicFormatDetector.FORMAT_CBR -> "cbr"
        else -> "cbz"
    }

    suspend fun importComicsBatch(
        items: List<PendingComicImport>,
        readingDirection: ReadingDirection,
        readingMode: ReadingMode = ReadingMode.PAGED,
        singleTitleOverride: String? = null,
        onProgress: (BatchImportProgress) -> Unit = {},
    ): BatchImportResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) {
            return@withContext BatchImportResult(emptyList(), emptyList())
        }
        updatedFolderPathCounter.set(0)
        val importedIds = ArrayList<Long>(items.size)
        val failedTitles = ArrayList<String>()
        items.forEachIndexed { index, item ->
            val resolvedTitle = if (items.size == 1 && !singleTitleOverride.isNullOrBlank()) {
                singleTitleOverride
            } else {
                item.suggestedTitle
            }
            onProgress(BatchImportProgress(index + 1, items.size, resolvedTitle))
            importComic(item, resolvedTitle, readingDirection, readingMode)
                .onSuccess { importedIds.add(it) }
                .onFailure { failedTitles.add(resolvedTitle) }
            yield()
        }
        BatchImportResult(
            importedComicIds = importedIds,
            failedTitles = failedTitles,
            updatedFolderPaths = updatedFolderPathCounter.get(),
        )
    }

    suspend fun enqueueReindex(comicId: Long) = withContext(Dispatchers.IO) {
        ComicScanWorker.requestAbortComic(comicId)
        var enqueued = false
        database.withTransaction {
            val comic = comicDao.getComicById(comicId) ?: return@withTransaction
            comicDao.updateProgress(
                comicId = comicId,
                status = ProcessingStatus.QUEUED,
                processedPages = 0,
                estimatedSecondsRemaining = 1,
            )
            enqueued = true
        }
        if (enqueued) enqueueQueueProcessing()
    }

    fun cancelWork(comicId: Long) {
        ComicScanWorker.requestAbortComic(comicId)
    }

    suspend fun resumeQueueIfPending() = withContext(Dispatchers.IO) {
        val pendingCount = comicDao.countPendingComics()
        if (pendingCount <= 0) return@withContext
        enqueueMutex.withLock {
            if (!ComicQueuePlanner.hasScheduledOrActiveWork(readQueueWorkStates())) {
                enqueueSequentialQueueRequest()
            }
        }
    }

    private suspend fun enqueueQueueProcessing() {
        enqueueMutex.withLock {
            if (ComicQueuePlanner.shouldEnqueueQueueWork(readQueueWorkStates())) {
                enqueueSequentialQueueRequest()
            }
        }
    }

    private fun readQueueWorkStates(): List<WorkInfo.State> {
        return runCatching {
            workManager.getWorkInfosForUniqueWork(ComicScanWorker.QUEUE_WORK_NAME)
                .get()
                .map { it.state }
        }.getOrDefault(emptyList())
    }

    private fun enqueueSequentialQueueRequest() {
        val request = OneTimeWorkRequestBuilder<ComicScanWorker>()
            .addTag(ComicScanWorker.WORK_TAG_QUEUE)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 10L, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            ComicScanWorker.QUEUE_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }

    private fun nextMonotonicTimestamp(): Long {
        while (true) {
            val prev = lastCreatedTimestamp.get()
            val candidate = maxOf(System.currentTimeMillis(), prev + 1L)
            if (lastCreatedTimestamp.compareAndSet(prev, candidate)) {
                return candidate
            }
        }
    }

    private fun sniffFormatFromUri(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                val header = ByteArray(8)
                var totalRead = 0
                while (totalRead < header.size) {
                    val read = stream.read(header, totalRead, header.size - totalRead)
                    if (read <= 0) break
                    totalRead += read
                }
                if (totalRead >= 4) {
                    ComicFormatDetector.detectFromMagicBytes(header.copyOf(totalRead))
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun resolveDisplayName(uri: Uri): String? {
        val queriedName = runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                } else {
                    null
                }
            }
        }.getOrNull()
        return queriedName ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    companion object {
        private const val TAG = "ComicImportManager"
        private const val COVER_MAX_DIMENSION = 512
    }
}
