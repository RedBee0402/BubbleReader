package com.bubblereader.data.organization

import android.content.Context
import com.bubblereader.comic.ComicPageSourceFactory
import com.bubblereader.data.db.BubbleReaderDatabase
import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.ComicInfoParser
import com.bubblereader.data.model.ComicMetadata
import com.bubblereader.data.model.MetadataStatus
import com.bubblereader.data.model.ProcessingStatus
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class EnrichmentProgress(
    val isRunning: Boolean = false,
    val processed: Int = 0,
    val total: Int = 0,
    val currentTitle: String = "",
    val verified: Int = 0,
    val partial: Int = 0,
    val notFound: Int = 0,
    val errors: Int = 0,
) {
    val fraction: Float
        get() = if (total > 0) processed.toFloat() / total.toFloat() else 0f
}

data class EnrichmentResult(
    val processed: Int = 0,
    val verified: Int = 0,
    val partial: Int = 0,
    val notFound: Int = 0,
    val errors: Int = 0,
)

/**
 * Automatic library organization: checks every imported comic against ComicInfo.xml and
 * open sources (Wikipedia in English/Russian, OpenLibrary fallback), then stores the story
 * arc, series, issue number and chronology for self-organizing the shelf.
 */
class ComicMetadataEnricher(
    context: Context,
    private val database: BubbleReaderDatabase,
) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private val wikipedia = WikipediaClient()
    private val openLibrary = OpenLibraryClient()
    private val _progress = MutableStateFlow(EnrichmentProgress())
    val progress: StateFlow<EnrichmentProgress> = _progress.asStateFlow()
    private val runRequested = AtomicBoolean(false)

    suspend fun enrichAll(
        force: Boolean = false,
        retryNotFound: Boolean = false,
    ): EnrichmentResult = mutex.withLock {
        val comicDao = database.comicDao()
        val allComics = comicDao.getAllComicsOnce()
        val targets = allComics.filter { comic ->
            if (comic.processingStatus != ProcessingStatus.READY) return@filter false
            if (force) return@filter true
            when (comic.metadataStatus) {
                MetadataStatus.LOCAL, MetadataStatus.ERROR -> true
                MetadataStatus.NOT_FOUND -> retryNotFound
                MetadataStatus.VERIFIED, MetadataStatus.PARTIAL -> false
            }
        }.sortedBy { it.createdAt }

        if (targets.isEmpty()) {
            _progress.value = EnrichmentProgress()
            return@withLock EnrichmentResult()
        }

        _progress.value = EnrichmentProgress(
            isRunning = true,
            processed = 0,
            total = targets.size,
            currentTitle = targets.first().title,
        )

        var verified = 0
        var partial = 0
        var notFound = 0
        var errors = 0
        var processed = 0

        try {
            for (comic in targets) {
                _progress.value = _progress.value.copy(
                    currentTitle = comic.title,
                    processed = processed,
                )
                val result = processComic(comic)
                comicDao.updateComic(result.first)
                when (result.second) {
                    MetadataStatus.VERIFIED -> verified++
                    MetadataStatus.PARTIAL -> partial++
                    MetadataStatus.NOT_FOUND -> notFound++
                    MetadataStatus.ERROR -> errors++
                    MetadataStatus.LOCAL -> Unit
                }
                processed++
                _progress.value = EnrichmentProgress(
                    isRunning = true,
                    processed = processed,
                    total = targets.size,
                    currentTitle = comic.title,
                    verified = verified,
                    partial = partial,
                    notFound = notFound,
                    errors = errors,
                )
                delay(120L)
            }
        } finally {
            _progress.value = EnrichmentProgress()
        }

        EnrichmentResult(
            processed = processed,
            verified = verified,
            partial = partial,
            notFound = notFound,
            errors = errors,
        )
    }

    private suspend fun processComic(comic: ComicEntity): Pair<ComicEntity, MetadataStatus> {
        val metadata = readLocalMetadata(comic)
        val query = ComicOrganizationPlanner.buildQuery(comic, metadata)
        val outcome = try {
            wikipedia.lookup(query)
        } catch (t: Throwable) {
            WikiLookupOutcome(arc = null, series = null, language = "en", networkError = describeNetworkError(t))
        }
        val wikiFailed = outcome.networkError != null && outcome.arc == null && outcome.series == null
        // OpenLibrary is queried even when Wikipedia failed: one blocked/slow endpoint must not
        // turn a working internet connection into "нет связи с источником".
        val openLibraryOutcome = if (outcome.arc == null && outcome.series == null) {
            try {
                openLibrary.lookup(query)
            } catch (t: Throwable) {
                OpenLibraryLookupOutcome(error = describeNetworkError(t))
            }
        } else {
            OpenLibraryLookupOutcome()
        }
        val openLibraryInfo = openLibraryOutcome.info
        // Total network failure only if Wikipedia AND OpenLibrary both failed and found nothing.
        val networkFailed = wikiFailed && openLibraryInfo == null && openLibraryOutcome.error != null
        val plan = ComicOrganizationPlanner.plan(
            query = query,
            arc = outcome.arc,
            series = outcome.series,
            openLibrary = openLibraryInfo,
            networkFailed = networkFailed,
        )
        val errorNote = when {
            networkFailed ->
                " [Википедия: ${outcome.networkError}; OpenLibrary: ${openLibraryOutcome.error}]"
            wikiFailed && openLibraryInfo != null ->
                " [Википедия недоступна: ${outcome.networkError}; использован OpenLibrary]"
            wikiFailed && openLibraryOutcome.error == null ->
                " [Википедия недоступна: ${outcome.networkError}; OpenLibrary совпадений не дала]"
            openLibraryOutcome.error != null && openLibraryInfo == null ->
                " • OpenLibrary недоступен: ${openLibraryOutcome.error}"
            else -> ""
        }
        val updated = comic.copy(
            seriesName = plan.seriesName,
            issueNumber = plan.issueNumber,
            storyArc = plan.storyArc,
            storyArcKey = plan.storyArcKey,
            arcStartYear = plan.arcStartYear,
            arcStartMonth = plan.arcStartMonth,
            arcIssueRangeStart = plan.arcIssueRangeStart,
            arcIssueRangeEnd = plan.arcIssueRangeEnd,
            chronologyYear = plan.chronologyYear,
            chronologyMonth = plan.chronologyMonth,
            metadataStatus = plan.status,
            metadataSource = plan.source,
            metadataNote = (plan.note + errorNote).take(360),
            metadataCheckedAt = System.currentTimeMillis(),
        )
        return updated to plan.status
    }

    private suspend fun readLocalMetadata(comic: ComicEntity): ComicMetadata? = withContext(Dispatchers.IO) {
        if (comic.localFilePath.isBlank()) return@withContext null
        val file = File(comic.localFilePath)
        if (!file.exists()) return@withContext null
        runCatching {
            ComicPageSourceFactory.open(file, comic.format, appContext.cacheDir).use { source ->
                val xml = source.readComicInfoXml()
                ComicInfoParser.parse(xml)
            }
        }.getOrNull()
    }
}
