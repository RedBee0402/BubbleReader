package com.bubblereader.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "unlocked_achievements")
data class UnlockedAchievementEntity(
    @PrimaryKey
    val id: String,
    val unlockedAt: Long = System.currentTimeMillis(),
)

@Dao
interface AchievementDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(achievements: List<UnlockedAchievementEntity>)

    @Query("SELECT * FROM unlocked_achievements")
    fun observeAll(): Flow<List<UnlockedAchievementEntity>>

    @Query("SELECT * FROM unlocked_achievements")
    suspend fun getAllOnce(): List<UnlockedAchievementEntity>

    @Query("DELETE FROM unlocked_achievements")
    suspend fun deleteAll()
}
