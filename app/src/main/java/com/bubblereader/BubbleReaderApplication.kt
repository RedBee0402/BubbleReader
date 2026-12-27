package com.bubblereader

import android.app.Application
import com.bubblereader.data.db.BubbleReaderDatabase
import com.bubblereader.data.opds.OpdsClient
import com.bubblereader.data.repository.ComicRepository
import com.bubblereader.worker.ComicImportManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BubbleReaderApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: BubbleReaderDatabase by lazy {
        BubbleReaderDatabase.getInstance(this)
    }

    val comicImportManager: ComicImportManager by lazy {
        ComicImportManager(this, database)
    }

    val comicRepository: ComicRepository by lazy {
        ComicRepository(
            comicDao = database.comicDao(),
            chapterDao = database.chapterDao(),
            readingEventDao = database.readingEventDao(),
            importManager = comicImportManager,
            cacheDir = cacheDir,
            database = database,
        )
    }

    val opdsClient: OpdsClient by lazy { OpdsClient() }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            comicImportManager.resumeQueueIfPending()
        }
    }
}
