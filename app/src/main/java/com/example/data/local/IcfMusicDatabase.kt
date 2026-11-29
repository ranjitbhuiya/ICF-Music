package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FavoriteSongEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        PlayHistoryEntity::class,
        TransferHistoryEntity::class,
        LocalNotificationEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class IcfMusicDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun playHistoryDao(): PlayHistoryDao
    abstract fun transferHistoryDao(): TransferHistoryDao
    abstract fun notificationDao(): NotificationDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transfer_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `direction` TEXT NOT NULL,
                        `peerDeviceName` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `savedUri` TEXT,
                        `relativePath` TEXT,
                        `status` TEXT NOT NULL,
                        `timestampMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_notifications` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `imageUrl` TEXT NOT NULL,
                        `releaseVersion` TEXT NOT NULL,
                        `updateInfo` TEXT NOT NULL,
                        `updateUrl` TEXT NOT NULL,
                        `targetTopic` TEXT NOT NULL,
                        `deliveryStatus` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `receivedAtMs` INTEGER NOT NULL,
                        `isRead` INTEGER NOT NULL,
                        `isCleared` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: IcfMusicDatabase? = null

        fun getInstance(context: Context): IcfMusicDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    IcfMusicDatabase::class.java,
                    "icf_music_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
