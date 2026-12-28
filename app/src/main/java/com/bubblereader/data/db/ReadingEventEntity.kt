package com.bubblereader.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One page view, used for local reading statistics and achievements.
 * Deliberately has no foreign key to comics: reading history survives deletion of a comic
 * (so lifetime stats/achievements do not reset when a title is removed and re-imported).
 */
@Entity(
    tableName = "reading_events",
    indices = [Index(value = ["comicId"]), Index(value = ["timestamp"])]
)
data class ReadingEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val comicId: Long,
    val pageIndex: Int,
    val timestamp: Long = System.currentTimeMillis(),
)
