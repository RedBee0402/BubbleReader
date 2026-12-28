package com.bubblereader.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ComicEntity::class, BubbleEntity::class, ChapterEntity::class, ReadingEventEntity::class],
    version = 7,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class BubbleReaderDatabase : RoomDatabase() {

    abstract fun comicDao(): ComicDao

    abstract fun bubbleDao(): BubbleDao

    abstract fun chapterDao(): ChapterDao

    abstract fun readingEventDao(): ReadingEventDao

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
                        MIGRATION_6_7
                    )
                    .build()
                    .also { instance = it }
            }
        }
    }
}
