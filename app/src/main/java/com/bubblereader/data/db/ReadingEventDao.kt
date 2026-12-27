package com.bubblereader.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadingEventDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: ReadingEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<ReadingEventEntity>)

    @Query("SELECT * FROM reading_events ORDER BY timestamp ASC")
    fun observeAllEvents(): Flow<List<ReadingEventEntity>>

    @Query("SELECT * FROM reading_events ORDER BY timestamp ASC")
    suspend fun getAllEvents(): List<ReadingEventEntity>

    @Query("SELECT COUNT(*) FROM reading_events")
    suspend fun countEvents(): Int

    @Query("DELETE FROM reading_events")
    suspend fun deleteAllEvents()

    @Query("DELETE FROM reading_events WHERE comicId = :comicId")
    suspend fun deleteEventsForComic(comicId: Long)
}
