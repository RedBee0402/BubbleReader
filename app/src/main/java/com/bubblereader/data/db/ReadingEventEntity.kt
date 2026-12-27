package com.bubblereader.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** One page view, used for local reading statistics. */
@Entity(
    tableName = "reading_events",
    foreignKeys = [
        ForeignKey(
            entity = ComicEntity::class,
            parentColumns = ["id"],
            childColumns = ["comicId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["comicId"]), Index(value = ["timestamp"])]
)
data class ReadingEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val comicId: Long,
    val pageIndex: Int,
    val timestamp: Long = System.currentTimeMillis(),
)
