package com.bubblereader.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Tombstone for a deleted comic: remembers what the file was and how far it was read,
 * so re-importing the same file can tell the reader "you already read this" and restore progress.
 */
@Entity(
    tableName = "deleted_comics",
    indices = [
        Index(value = ["contentHash"]),
        Index(value = ["normalizedTitle"]),
    ]
)
data class DeletedComicEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val contentHash: String,
    val normalizedTitle: String,
    val title: String,
    val seriesName: String = "",
    val issueNumber: Double = 0.0,
    val storyArc: String = "",
    val storyArcKey: String = "",
    val sourceFolderPath: String = "",
    val arcStartYear: Int = 0,
    val arcStartMonth: Int = 0,
    val chronologyYear: Int = 0,
    val chronologyMonth: Int = 0,
    val lastReadPage: Int = 0,
    val pageCount: Int = 0,
    val isCompleted: Boolean = false,
    val isFavorite: Boolean = false,
    val wasRead: Boolean = false,
    val deletedAt: Long = System.currentTimeMillis(),
    /** How many times this comic was re-imported after deletion. */
    val restoreCount: Int = 0,
)
