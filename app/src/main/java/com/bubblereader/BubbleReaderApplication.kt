package com.bubblereader

import android.app.Application
import com.bubblereader.data.db.BubbleReaderDatabase
import com.bubblereader.data.organization.ComicMetadataEnricher
import com.bubblereader.data.repository.ComicRepository
import com.bubblereader.data.settings.AppPreferences
import com.bubblereader.data.update.UpdateManager
import com.bubblereader.worker.ComicEnrichmentWorker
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
            deletedComicDao = database.deletedComicDao(),
            achievementDao = database.achievementDao(),
            importManager = comicImportManager,
            cacheDir = cacheDir,
            database = database,
        )
    }

    val enrichmentManager: ComicMetadataEnricher by lazy {
        ComicMetadataEnricher(this, database)
    }

    val appPreferences: AppPreferences by lazy { AppPreferences(this) }

    val updateManager: UpdateManager by lazy { UpdateManager(this) }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            comicImportManager.resumeQueueIfPending()
        }
        if (appPreferences.autoOrganizeInBackground) {
            // Organize unchecked library entries now and keep a periodic background pass (every 6h).
            ComicEnrichmentWorker.enqueue(this)
            ComicEnrichmentWorker.syncPeriodicSchedule(this, enabled = true)
        } else {
            ComicEnrichmentWorker.syncPeriodicSchedule(this, enabled = false)
        }
    }
}
