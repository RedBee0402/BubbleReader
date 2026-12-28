package com.bubblereader.data.backup

import androidx.room.withTransaction
import com.bubblereader.data.db.BubbleReaderDatabase
import com.bubblereader.data.db.ChapterEntity
import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.db.ReadingEventEntity
import com.bubblereader.data.model.ProcessingStatus
import com.bubblereader.data.model.ReadingDirection
import com.bubblereader.data.model.ReadingMode
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackupRestoreResult(
    val restoredComics: Int,
    val skippedComics: Int,
    val restoredChapters: Int,
    val restoredEvents: Int,
)

/**
 * Offline JSON backup of library metadata, reading progress, chapters and statistics.
 * Comic files themselves are not copied; entries are matched by their local file path.
 */
class BackupManager(private val database: BubbleReaderDatabase) {
    private val comicDao = database.comicDao()
    private val chapterDao = database.chapterDao()
    private val eventDao = database.readingEventDao()

    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val comics = comicDao.getAllComicsOnce()
        val chapters = chapterDao.getAllChaptersOnce()
        val events = eventDao.getAllEvents()
        val root = JSONObject().apply {
            put("schema", SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("comics", JSONArray().apply { comics.forEach { put(it.toJson()) } })
            put("chapters", JSONArray().apply { chapters.forEach { put(it.toJson()) } })
            put("readingEvents", JSONArray().apply { events.forEach { put(it.toJson()) } })
        }
        root.toString(2)
    }

    suspend fun importJson(json: String): BackupRestoreResult = withContext(Dispatchers.IO) {
        val root = JSONObject(json)
        val schema = root.optInt("schema", 1)
        require(schema in 1..SCHEMA_VERSION) { "Неподдерживаемая версия резервной копии: $schema" }

        var restoredComics = 0
        var skippedComics = 0
        var restoredChapters = 0
        val idMap = HashMap<Long, Long>()

        val comicsArray = root.optJSONArray("comics") ?: JSONArray()
        for (i in 0 until comicsArray.length()) {
            val obj = comicsArray.optJSONObject(i) ?: continue
            val oldId = obj.optLong("id", -1L)
            val path = obj.optString("localFilePath")
            val existing = comicDao.getComicByFilePath(path)
            val file = if (path.isNotBlank()) File(path) else null
            val target = when {
                existing != null -> existing
                file != null && file.exists() -> {
                    // Same storage path on this device: recreate the library entry.
                    val created = ComicEntity(
                        title = obj.optString("title", file.nameWithoutExtension),
                        localFilePath = path,
                        coverImagePath = obj.optString("coverImagePath").takeIf { it.isNotBlank() && File(it).exists() }.orEmpty(),
                        format = obj.optString("format", "CBZ"),
                        pageCount = obj.optInt("pageCount", 1).coerceAtLeast(1),
                        readingDirection = enumOrDefault(obj.optString("readingDirection"), ReadingDirection.LTR),
                        readingMode = enumOrDefault(obj.optString("readingMode"), ReadingMode.PAGED),
                        processingStatus = ProcessingStatus.READY,
                        processedPages = obj.optInt("pageCount", 1).coerceAtLeast(1),
                        lastReadPage = 0,
                        isCompleted = false,
                        isFavorite = false,
                        chaptersScanned = false,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    )
                    val newId = comicDao.insertComic(created)
                    comicDao.getComicById(newId)
                }
                else -> null
            }
            if (target == null) {
                skippedComics++
                continue
            }
            val restoredIssueNumber = obj.optDouble("issueNumber", target.issueNumber)
                .takeIf { !it.isNaN() } ?: target.issueNumber
            val updated = target.copy(
                title = obj.optString("title", target.title).ifBlank { target.title },
                lastReadPage = obj.optInt("lastReadPage", target.lastReadPage)
                    .coerceIn(0, (target.pageCount - 1).coerceAtLeast(0)),
                isCompleted = obj.optBoolean("isCompleted", target.isCompleted),
                isFavorite = obj.optBoolean("isFavorite", target.isFavorite),
                readingDirection = enumOrDefault(obj.optString("readingDirection"), target.readingDirection),
                readingMode = enumOrDefault(obj.optString("readingMode"), target.readingMode),
                chaptersScanned = target.chaptersScanned || obj.optBoolean("chaptersScanned", false),
                seriesName = obj.optString("seriesName", target.seriesName),
                issueNumber = restoredIssueNumber,
                storyArc = obj.optString("storyArc", target.storyArc),
                storyArcKey = obj.optString("storyArcKey", target.storyArcKey),
                arcStartYear = obj.optInt("arcStartYear", target.arcStartYear),
                arcStartMonth = obj.optInt("arcStartMonth", target.arcStartMonth),
                arcIssueRangeStart = obj.optInt("arcIssueRangeStart", target.arcIssueRangeStart),
                arcIssueRangeEnd = obj.optInt("arcIssueRangeEnd", target.arcIssueRangeEnd),
                contentHash = obj.optString("contentHash", target.contentHash),
                sourceFolderPath = obj.optString("sourceFolderPath", target.sourceFolderPath),
                chronologyYear = obj.optInt("chronologyYear", target.chronologyYear),
                chronologyMonth = obj.optInt("chronologyMonth", target.chronologyMonth),
                metadataStatus = enumOrDefault(obj.optString("metadataStatus"), target.metadataStatus),
                metadataSource = obj.optString("metadataSource", target.metadataSource),
                metadataNote = obj.optString("metadataNote", target.metadataNote),
                metadataCheckedAt = obj.optLong("metadataCheckedAt", target.metadataCheckedAt),
            )
            comicDao.updateComic(updated)
            if (oldId >= 0L) idMap[oldId] = target.id
            restoredComics++
        }

        val chaptersArray = root.optJSONArray("chapters") ?: JSONArray()
        val chaptersByComic = HashMap<Long, MutableList<ChapterEntity>>()
        for (i in 0 until chaptersArray.length()) {
            val obj = chaptersArray.optJSONObject(i) ?: continue
            val mappedComicId = idMap[obj.optLong("comicId", -1L)] ?: continue
            chaptersByComic.getOrPut(mappedComicId) { ArrayList() }.add(
                ChapterEntity(
                    comicId = mappedComicId,
                    chapterIndex = obj.optInt("chapterIndex", 0),
                    title = obj.optString("title", "Глава"),
                    startPage = obj.optInt("startPage", 0).coerceAtLeast(0),
                    endPage = obj.optInt("endPage", 0).coerceAtLeast(0),
                    source = obj.optString("source", ChapterEntity.SOURCE_MANUAL),
                )
            )
        }
        chaptersByComic.forEach { (comicId, chapters) ->
            chapterDao.replaceChaptersForComic(comicId, chapters)
            restoredChapters += chapters.size
        }

        val eventsArray = root.optJSONArray("readingEvents") ?: JSONArray()
        val restoredEvents = ArrayList<ReadingEventEntity>()
        for (i in 0 until eventsArray.length()) {
            val obj = eventsArray.optJSONObject(i) ?: continue
            val mappedComicId = idMap[obj.optLong("comicId", -1L)] ?: continue
            restoredEvents.add(
                ReadingEventEntity(
                    comicId = mappedComicId,
                    pageIndex = obj.optInt("pageIndex", 0),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                )
            )
        }
        if (restoredEvents.isNotEmpty()) {
            database.withTransaction {
                eventDao.deleteAllEvents()
                eventDao.insertEvents(restoredEvents)
            }
        }
        BackupRestoreResult(
            restoredComics = restoredComics,
            skippedComics = skippedComics,
            restoredChapters = restoredChapters,
            restoredEvents = restoredEvents.size,
        )
    }

    private fun ComicEntity.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("localFilePath", localFilePath)
        put("coverImagePath", coverImagePath)
        put("format", format)
        put("pageCount", pageCount)
        put("readingDirection", readingDirection.name)
        put("readingMode", readingMode.name)
        put("lastReadPage", lastReadPage)
        put("isCompleted", isCompleted)
        put("isFavorite", isFavorite)
        put("seriesName", seriesName)
        put("issueNumber", issueNumber)
        put("storyArc", storyArc)
        put("storyArcKey", storyArcKey)
        put("arcStartYear", arcStartYear)
        put("arcStartMonth", arcStartMonth)
        put("arcIssueRangeStart", arcIssueRangeStart)
        put("arcIssueRangeEnd", arcIssueRangeEnd)
        put("contentHash", contentHash)
        put("sourceFolderPath", sourceFolderPath)
        put("chronologyYear", chronologyYear)
        put("chronologyMonth", chronologyMonth)
        put("metadataStatus", metadataStatus.name)
        put("metadataSource", metadataSource)
        put("metadataNote", metadataNote)
        put("metadataCheckedAt", metadataCheckedAt)
        put("chaptersScanned", chaptersScanned)
        put("createdAt", createdAt)
    }

    private fun ChapterEntity.toJson(): JSONObject = JSONObject().apply {
        put("comicId", comicId)
        put("chapterIndex", chapterIndex)
        put("title", title)
        put("startPage", startPage)
        put("endPage", endPage)
        put("source", source)
    }

    private fun ReadingEventEntity.toJson(): JSONObject = JSONObject().apply {
        put("comicId", comicId)
        put("pageIndex", pageIndex)
        put("timestamp", timestamp)
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, fallback: T): T {
        return enumValues<T>().firstOrNull { it.name == name } ?: fallback
    }

    companion object {
        const val SCHEMA_VERSION = 1
    }
}
