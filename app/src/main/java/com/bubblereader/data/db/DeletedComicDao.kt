package com.bubblereader.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DeletedComicDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tombstone: DeletedComicEntity): Long

    @Update
    suspend fun update(tombstone: DeletedComicEntity)

    @Query("SELECT * FROM deleted_comics WHERE contentHash = :hash AND contentHash != '' ORDER BY deletedAt DESC LIMIT 1")
    suspend fun findByHash(hash: String): DeletedComicEntity?

    @Query(
        "SELECT * FROM deleted_comics WHERE normalizedTitle = :normalizedTitle AND pageCount = :pageCount " +
            "ORDER BY deletedAt DESC LIMIT 1"
    )
    suspend fun findByTitleAndPageCount(normalizedTitle: String, pageCount: Int): DeletedComicEntity?

    @Query("SELECT * FROM deleted_comics ORDER BY deletedAt DESC")
    suspend fun getAllOnce(): List<DeletedComicEntity>

    @Query("SELECT * FROM deleted_comics ORDER BY deletedAt DESC")
    fun observeAll(): Flow<List<DeletedComicEntity>>

    @Query("SELECT COALESCE(SUM(restoreCount), 0) FROM deleted_comics")
    fun observeTotalRestoreCount(): Flow<Int>

    @Query("DELETE FROM deleted_comics WHERE id = :id")
    suspend fun deleteById(id: Long)
}
