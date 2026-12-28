package com.bubblereader.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.bubblereader.BubbleReaderApplication
import com.bubblereader.data.settings.AppPreferences
import java.util.concurrent.TimeUnit

/** Background metadata check: organizes imported comics by story arcs and chronology. */
class ComicEnrichmentWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BubbleReaderApplication ?: return Result.success()
        // Respect the in-app toggle even for jobs that were queued before it was turned off.
        if (!AppPreferences(applicationContext).autoOrganizeInBackground) return Result.success()
        val result = app.enrichmentManager.enrichAll(force = false, retryNotFound = false)
        return if (result.processed > 0 && result.errors == result.processed) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "panel_library_enrichment"
        const val PERIODIC_WORK_NAME = "panel_library_enrichment_periodic"
        private const val TAG = "panel_metadata_enrichment"

        private fun networkConstraints(): Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        /** Immediate one-time check (after imports, on app start or after enabling the setting). */
        fun enqueue(context: Context) {
            val appContext = context.applicationContext
            if (!AppPreferences(appContext).autoOrganizeInBackground) return
            val request = OneTimeWorkRequestBuilder<ComicEnrichmentWorker>()
                .setConstraints(networkConstraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
                .addTag(TAG)
                .build()
            runCatching {
                WorkManager.getInstance(appContext).enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    request,
                )
            }
        }

        /** Recurring background organization every 6 hours while the setting is enabled. */
        fun syncPeriodicSchedule(context: Context, enabled: Boolean) {
            val appContext = context.applicationContext
            val workManager = WorkManager.getInstance(appContext)
            runCatching {
                if (!enabled) {
                    workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
                    return@runCatching
                }
                val periodic = PeriodicWorkRequestBuilder<ComicEnrichmentWorker>(6L, TimeUnit.HOURS)
                    .setConstraints(networkConstraints())
                    .addTag(TAG)
                    .build()
                workManager.enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    periodic,
                )
            }
        }
    }
}
