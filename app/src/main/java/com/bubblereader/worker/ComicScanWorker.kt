package com.bubblereader.worker

import android.content.Context
import android.os.Process
import android.util.Log
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.bubblereader.comic.CbrPageSource
import com.bubblereader.comic.ComicPageSourceFactory
import com.bubblereader.data.FileHash
import com.bubblereader.data.db.BubbleReaderDatabase
import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.ProcessingStatus
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * Fast import queue worker: validates the archive, resolves the final page count and
 * marks the issue as READY. No ML inference happens here anymore; Guided View panels and
 * chapters are computed lazily when a comic is opened.
 */
class ComicScanWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
        queueMutex.withLock {
            val db = BubbleReaderDatabase.getInstance(applicationContext)
            val comicDao = db.comicDao()
            var processedAny = false
            try {
                while (!isStopped) {
                    val next = comicDao.getNextPendingComic() ?: break
                    processComic(db, next)
                    processedAny = true
                    yield()
                }
                if (processedAny) {
                    // Every newly scanned comic is checked against open sources in the background.
                    ComicEnrichmentWorker.enqueue(applicationContext)
                }
                Result.success()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Scan queue interrupted", t)
                Result.retry()
            } finally {
                currentlyProcessingComicId.set(-1L)
                requestedAbortComicId.set(-1L)
            }
        }
    }

    private suspend fun processComic(db: BubbleReaderDatabase, comic: ComicEntity) {
        val comicId = comic.id
        val file = File(comic.localFilePath)
        if (!file.exists()) {
            runCatching { CbrPageSource.clearCacheForFile(applicationContext.cacheDir, file) }
            db.withTransaction {
                if (db.comicDao().getComicById(comicId) != null) {
                    db.comicDao().updateProgress(
                        comicId = comicId,
                        status = ProcessingStatus.FAILED,
                        processedPages = 0,
                        estimatedSecondsRemaining = 0,
                    )
                }
            }
            return
        }

        currentlyProcessingComicId.set(comicId)
        requestedAbortComicId.compareAndSet(comicId, -1L)
        try {
            val claimed = db.withTransaction {
                val fresh = db.comicDao().getComicById(comicId) ?: return@withTransaction false
                if (fresh.processingStatus != ProcessingStatus.PROCESSING &&
                    fresh.processingStatus != ProcessingStatus.QUEUED
                ) {
                    return@withTransaction false
                }
                db.comicDao().updateProgress(
                    comicId = comicId,
                    status = ProcessingStatus.PROCESSING,
                    processedPages = 0,
                    estimatedSecondsRemaining = 1,
                )
                true
            }
            if (!claimed) return

            val pageCount = ComicPageSourceFactory.open(file, comic.format, applicationContext.cacheDir).use { source ->
                source.pageCount
            }
            if (pageCount <= 0) {
                db.comicDao().updateProgress(comicId, ProcessingStatus.FAILED, 0, 0)
                return
            }
            val latest = db.comicDao().getComicById(comicId) ?: return
            val hash = latest.contentHash.ifBlank { runCatching { FileHash.sha256(file) }.getOrDefault("") }
            if (latest.pageCount != pageCount || (hash.isNotBlank() && latest.contentHash.isBlank())) {
                db.comicDao().updateComic(latest.copy(pageCount = pageCount, contentHash = hash))
            }
            db.comicDao().updateProgress(
                comicId = comicId,
                status = ProcessingStatus.READY,
                processedPages = pageCount,
                estimatedSecondsRemaining = 0,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to scan comic $comicId", t)
            runCatching {
                db.comicDao().updateProgress(comicId, ProcessingStatus.FAILED, 0, 0)
            }
        } finally {
            currentlyProcessingComicId.set(-1L)
            requestedAbortComicId.compareAndSet(comicId, -1L)
        }
    }

    companion object {
        private const val TAG = "ComicScanWorker"
        const val QUEUE_WORK_NAME = "bubblereader_scan_queue"
        const val WORK_TAG_QUEUE = "bubblereader_scan"
        private val queueMutex = Mutex()
        val currentlyProcessingComicId = AtomicLong(-1L)
        val requestedAbortComicId = AtomicLong(-1L)

        fun requestAbortComic(comicId: Long) {
            if (currentlyProcessingComicId.get() == comicId) {
                requestedAbortComicId.set(comicId)
            }
        }
    }
}
