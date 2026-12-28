package com.bubblereader.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.bubblereader.data.model.MetadataStatus
import com.bubblereader.data.model.ProcessingStatus
import com.bubblereader.data.model.ReadingDirection
import com.bubblereader.data.model.ReadingMode

@Entity(tableName = "comics")
data class ComicEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val localFilePath: String,
    val coverImagePath: String,
    val format: String,
    val pageCount: Int,
    val readingDirection: ReadingDirection,
    val readingMode: ReadingMode = ReadingMode.PAGED,
    val processingStatus: ProcessingStatus,
    val processedPages: Int = 0,
    val estimatedSecondsRemaining: Int = 0,
    val lastReadPage: Int = 0,
    val isCompleted: Boolean = false,
    val isFavorite: Boolean = false,
    /** Canonical series name resolved from ComicInfo.xml or open sources. */
    val seriesName: String = "",
    /** Issue number within the series (0.0 when unknown, e.g. annuals or unnumbered). */
    val issueNumber: Double = 0.0,
    /** Story arc title confirmed by ComicInfo.xml or an open source. */
    val storyArc: String = "",
    /** Normalized arc key used to group all issues of the same story. */
    val storyArcKey: String = "",
    val arcStartYear: Int = 0,
    val arcStartMonth: Int = 0,
    /** Inclusive issue-number range of the whole story arc (0 when unknown). */
    val arcIssueRangeStart: Int = 0,
    val arcIssueRangeEnd: Int = 0,
    /** SHA-256 of the imported comic file; used to recognise re-imported deleted comics. */
    val contentHash: String = "",
    /** Relative folder path at import time, e.g. "Marvel/Uncanny X-Men/Dark Phoenix Saga". */
    val sourceFolderPath: String = "",
    val chronologyYear: Int = 0,
    val chronologyMonth: Int = 0,
    val metadataStatus: MetadataStatus = MetadataStatus.LOCAL,
    val metadataSource: String = "",
    val metadataNote: String = "",
    val metadataCheckedAt: Long = 0L,
    /** Kept for database compatibility with older BubbleReader installs. */
    val bubbleSortVersion: Int = 0,
    val chaptersScanned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
