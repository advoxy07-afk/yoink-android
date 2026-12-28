package com.yoink.downloader.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DownloadEntity::class,
        ProfileEntity::class,
        CommandTemplateEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        LyricsEntity::class,
        SearchHistoryEntity::class,
        SavedMediaEntity::class,
        QueueItemEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class YoinkDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun profileDao(): ProfileDao
    abstract fun commandTemplateDao(): CommandTemplateDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun savedMediaDao(): SavedMediaDao
    abstract fun queueDao(): QueueDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN lastPositionMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE downloads ADD COLUMN lastPlayedAt INTEGER")
                db.execSQL("ALTER TABLE downloads ADD COLUMN playCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlists (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        description TEXT NOT NULL,
                        coverArtworkUrl TEXT,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlist_items (
                        playlistId INTEGER NOT NULL,
                        downloadId TEXT NOT NULL,
                        position INTEGER NOT NULL,
                        addedAt INTEGER NOT NULL,
                        PRIMARY KEY(playlistId, downloadId)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS lyrics (
                        downloadId TEXT NOT NULL PRIMARY KEY,
                        syncedLrc TEXT,
                        plainText TEXT,
                        source TEXT NOT NULL,
                        offsetMs INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS search_history (
                        `query` TEXT NOT NULL PRIMARY KEY,
                        scope TEXT NOT NULL,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS saved_media (
                        id TEXT NOT NULL PRIMARY KEY,
                        itemType TEXT NOT NULL,
                        title TEXT NOT NULL,
                        subtitle TEXT NOT NULL,
                        artworkUrl TEXT,
                        durationSeconds INTEGER NOT NULL,
                        isFavorite INTEGER NOT NULL,
                        lastPositionMs INTEGER NOT NULL,
                        lastPlayedAt INTEGER,
                        savedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playback_queue (
                        position INTEGER NOT NULL PRIMARY KEY,
                        mediaId TEXT NOT NULL,
                        sourceType TEXT NOT NULL,
                        title TEXT NOT NULL,
                        subtitle TEXT NOT NULL,
                        artworkUrl TEXT,
                        durationSeconds INTEGER NOT NULL,
                        localPath TEXT,
                        videoId TEXT,
                        container TEXT NOT NULL,
                        isCurrent INTEGER NOT NULL,
                        savedPositionMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: YoinkDatabase? = null

        fun getInstance(context: Context): YoinkDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    YoinkDatabase::class.java,
                    "yoink.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }

        suspend fun seedDefaultsIfEmpty(db: YoinkDatabase) {
            if (db.profileDao().count() == 0) {
                db.profileDao().insertAll(
                    listOf(
                        ProfileEntity(name = "Balanced", mediaKind = "VIDEO", maxHeight = 1080, container = "mp4", embedMetadata = true, embedThumbnail = true, isBuiltIn = true),
                        ProfileEntity(name = "Best Quality", mediaKind = "VIDEO", maxHeight = null, container = "mkv", embedMetadata = true, embedThumbnail = true, isBuiltIn = true),
                        ProfileEntity(name = "Small Size", mediaKind = "VIDEO", maxHeight = 480, container = "mp4", embedMetadata = true, embedThumbnail = false, isBuiltIn = true),
                        ProfileEntity(name = "Audio Only (M4A)", mediaKind = "AUDIO", maxHeight = null, container = "m4a", embedMetadata = true, embedThumbnail = true, isBuiltIn = true),
                        ProfileEntity(name = "Audio Only (MP3)", mediaKind = "AUDIO", maxHeight = null, container = "mp3", embedMetadata = true, embedThumbnail = true, isBuiltIn = true),
                    )
                )
            }
            if (db.commandTemplateDao().count() == 0) {
                db.commandTemplateDao().insertAll(
                    listOf(
                        CommandTemplateEntity(name = "Best MP4 + Embedded Subs", args = "--remux-video mp4 --write-sub --embed-subs --sub-langs en.*", description = "Saves best quality remuxed as MP4 with English subtitles.", isBuiltIn = true),
                        CommandTemplateEntity(name = "Audio + Metadata + Cover", args = "--embed-metadata --embed-thumbnail --convert-thumbnails jpg", description = "Embeds creator, title, and artwork into extracted audio.", isBuiltIn = true),
                        CommandTemplateEntity(name = "Chapter Split Audio", args = "--split-chapters --embed-metadata", description = "Splits long videos or mixes into separate files by chapter.", isBuiltIn = true),
                        CommandTemplateEntity(name = "Subtitles Only (SRT)", args = "--skip-download --write-subs --write-auto-subs --sub-langs en.* --convert-subs srt", description = "Downloads English subtitle files without the video stream.", isBuiltIn = true),
                    )
                )
            }
        }
    }
}
