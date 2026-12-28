package com.bubblereader.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ComicEntity::class,
        BubbleEntity::class,
        ChapterEntity::class,
        ReadingEventEntity::class,
        DeletedComicEntity::class,
        UnlockedAchievementEntity::class,
    ],
    version = 9,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class BubbleReaderDatabase : RoomDatabase() {

    abstract fun comicDao(): ComicDao

    abstract fun bubbleDao(): BubbleDao

    abstract fun chapterDao(): ChapterDao

    abstract fun readingEventDao(): ReadingEventDao

    abstract fun deletedComicDao(): DeletedComicDao

    abstract fun achievementDao(): AchievementDao

    companion object {
        @Volatile
        private var instance: BubbleReaderDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE comics ADD COLUMN readingMode TEXT NOT NULL DEFAULT 'PAGED'")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE comics ADD COLUMN isCompleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE comics SET isCompleted = 1 WHERE pageCount > 1 AND lastReadPage >= pageCount - 1")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE comics ADD COLUMN bubbleSortVersion INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE comics ADD COLUMN chaptersScanned INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chapters` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`comicId` INTEGER NOT NULL, " +
                        "`chapterIndex` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`startPage` INTEGER NOT NULL, " +
                        "`endPage` INTEGER NOT NULL, " +
                        "`source` TEXT NOT NULL, " +
                        "FOREIGN KEY(`comicId`) REFERENCES `comics`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE" +
                        ")"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_chapters_comicId_startPage` ON `chapters` (`comicId`, `startPage`)"
                )
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE comics ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reading_events` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`comicId` INTEGER NOT NULL, " +
                        "`pageIndex` INTEGER NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`comicId`) REFERENCES `comics`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE" +
                        ")"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reading_events_comicId` ON `reading_events` (`comicId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reading_events_timestamp` ON `reading_events` (`timestamp`)"
                )
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE comics ADD COLUMN seriesName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE comics ADD COLUMN issueNumber REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE comics ADD COLUMN storyArc TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE comics ADD COLUMN storyArcKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE comics ADD COLUMN arcStartYear INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE comics ADD COLUMN arcStartMonth INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE comics ADD COLUMN chronologyYear INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE comics ADD COLUMN chronologyMonth INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE comics ADD COLUMN metadataStatus TEXT NOT NULL DEFAULT 'LOCAL'")
                db.execSQL("ALTER TABLE comics ADD COLUMN metadataSource TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE comics ADD COLUMN metadataNote TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE comics ADD COLUMN metadataCheckedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE comics ADD COLUMN arcIssueRangeStart INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE comics ADD COLUMN arcIssueRangeEnd INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE comics ADD COLUMN contentHash TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `deleted_comics` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`contentHash` TEXT NOT NULL, " +
                        "`normalizedTitle` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`seriesName` TEXT NOT NULL, " +
                        "`issueNumber` REAL NOT NULL, " +
                        "`storyArc` TEXT NOT NULL, " +
                        "`storyArcKey` TEXT NOT NULL, " +
                        "`arcStartYear` INTEGER NOT NULL, " +
                        "`arcStartMonth` INTEGER NOT NULL, " +
                        "`chronologyYear` INTEGER NOT NULL, " +
                        "`chronologyMonth` INTEGER NOT NULL, " +
                        "`lastReadPage` INTEGER NOT NULL, " +
                        "`pageCount` INTEGER NOT NULL, " +
                        "`isCompleted` INTEGER NOT NULL, " +
                        "`isFavorite` INTEGER NOT NULL, " +
                        "`wasRead` INTEGER NOT NULL, " +
                        "`deletedAt` INTEGER NOT NULL, " +
                        "`restoreCount` INTEGER NOT NULL" +
                        ")"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_deleted_comics_contentHash` ON `deleted_comics` (`contentHash`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_deleted_comics_normalizedTitle` ON `deleted_comics` (`normalizedTitle`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `unlocked_achievements` (" +
                        "`id` TEXT NOT NULL, " +
                        "`unlockedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`)" +
                        ")"
                )
                // Reading history must survive deletion of a comic: rebuild reading_events without FK.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reading_events_new` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`comicId` INTEGER NOT NULL, " +
                        "`pageIndex` INTEGER NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL" +
                        ")"
                )
                db.execSQL(
                    "INSERT INTO `reading_events_new` (`id`, `comicId`, `pageIndex`, `timestamp`) " +
                        "SELECT `id`, `comicId`, `pageIndex`, `timestamp` FROM `reading_events`"
                )
                db.execSQL("DROP TABLE `reading_events`")
                db.execSQL("ALTER TABLE `reading_events_new` RENAME TO `reading_events`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reading_events_comicId` ON `reading_events` (`comicId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reading_events_timestamp` ON `reading_events` (`timestamp`)"
                )
            }
        }

        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE comics ADD COLUMN sourceFolderPath TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE deleted_comics ADD COLUMN sourceFolderPath TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): BubbleReaderDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BubbleReaderDatabase::class.java,
                    "bubble_reader.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9
                    )
                    .build()
                    .also { instance = it }
            }
        }
    }
}
