package com.yoink.downloader.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DownloadEntity::class, ProfileEntity::class, CommandTemplateEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class YoinkDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun profileDao(): ProfileDao
    abstract fun commandTemplateDao(): CommandTemplateDao

    companion object {
        @Volatile
        private var instance: YoinkDatabase? = null

        fun getInstance(context: Context): YoinkDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    YoinkDatabase::class.java,
                    "yoink.db",
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }

        suspend fun seedDefaultsIfEmpty(db: YoinkDatabase) {
            if (db.profileDao().count() == 0) {
                db.profileDao().insertAll(
                    listOf(
                        ProfileEntity(
                            name = "Balanced",
                            mediaKind = "VIDEO",
                            maxHeight = 1080,
                            container = "mp4",
                            embedMetadata = true,
                            embedThumbnail = true,
                            isBuiltIn = true,
                        ),
                        ProfileEntity(
                            name = "Best Quality",
                            mediaKind = "VIDEO",
                            maxHeight = null,
                            container = "mkv",
                            embedMetadata = true,
                            embedThumbnail = true,
                            isBuiltIn = true,
                        ),
                        ProfileEntity(
                            name = "Small Size",
                            mediaKind = "VIDEO",
                            maxHeight = 480,
                            container = "mp4",
                            embedMetadata = true,
                            embedThumbnail = false,
                            isBuiltIn = true,
                        ),
                        ProfileEntity(
                            name = "Audio Only (M4A)",
                            mediaKind = "AUDIO",
                            maxHeight = null,
                            container = "m4a",
                            embedMetadata = true,
                            embedThumbnail = true,
                            isBuiltIn = true,
                        ),
                        ProfileEntity(
                            name = "Audio Only (MP3)",
                            mediaKind = "AUDIO",
                            maxHeight = null,
                            container = "mp3",
                            embedMetadata = true,
                            embedThumbnail = true,
                            isBuiltIn = true,
                        ),
                    )
                )
            }

            if (db.commandTemplateDao().count() == 0) {
                db.commandTemplateDao().insertAll(
                    listOf(
                        CommandTemplateEntity(
                            name = "Best MP4 + Embedded Subs",
                            args = "--remux-video mp4 --write-sub --embed-subs --sub-langs en.*",
                            description = "Saves best quality remuxed as MP4 with English subtitles.",
                            isBuiltIn = true,
                        ),
                        CommandTemplateEntity(
                            name = "Audio + Metadata + Cover",
                            args = "--embed-metadata --embed-thumbnail --convert-thumbnails jpg",
                            description = "Embeds creator, title, and artwork into extracted audio.",
                            isBuiltIn = true,
                        ),
                        CommandTemplateEntity(
                            name = "Chapter Split Audio",
                            args = "--split-chapters --embed-metadata",
                            description = "Splits long videos or mixes into separate files by chapter.",
                            isBuiltIn = true,
                        ),
                        CommandTemplateEntity(
                            name = "Subtitles Only (SRT)",
                            args = "--skip-download --write-subs --write-auto-subs --sub-langs en.* --convert-subs srt",
                            description = "Downloads English subtitle files without the video stream.",
                            isBuiltIn = true,
                        ),
                    )
                )
            }
        }
    }
}
