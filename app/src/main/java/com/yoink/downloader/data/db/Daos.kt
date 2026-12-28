package com.yoink.downloader.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' ORDER BY updatedAt DESC")
    fun observeCompleted(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' AND lastPlayedAt IS NOT NULL ORDER BY lastPlayedAt DESC LIMIT 20")
    fun observeRecentlyPlayed(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED', 'FETCHING', 'RUNNING')")
    suspend fun getUnfinished(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE url = :url AND formatLabel = :formatLabel AND status = 'COMPLETED' LIMIT 1")
    suspend fun findCompletedDuplicate(url: String, formatLabel: String): DownloadEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM downloads WHERE url = :url AND status = 'COMPLETED')")
    suspend fun hasCompletedForUrl(url: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Update
    suspend fun update(entity: DownloadEntity)

    @Query("UPDATE downloads SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE downloads SET title = :title WHERE id = :id")
    suspend fun rename(id: String, title: String)

    @Query("UPDATE downloads SET lastPositionMs = :positionMs, lastPlayedAt = :playedAt WHERE id = :id")
    suspend fun updatePlaybackPosition(id: String, positionMs: Long, playedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET playCount = playCount + 1, lastPlayedAt = :playedAt WHERE id = :id")
    suspend fun incrementPlayCount(id: String, playedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET status = :status, progress = :progress, statusLine = :line, etaSeconds = :eta, filePath = :filePath, fileSizeBytes = :fileSize, errorMessage = :error, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateProgress(
        id: String,
        status: String,
        progress: Float,
        line: String,
        eta: Long?,
        filePath: String?,
        fileSize: Long?,
        error: String?,
        updatedAt: Long = System.currentTimeMillis(),
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM downloads WHERE status = :status")
    suspend fun deleteByStatus(status: String)
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY isBuiltIn DESC, id ASC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(profiles: List<ProfileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)

    @Delete
    suspend fun delete(profile: ProfileEntity)
}

@Dao
interface CommandTemplateDao {
    @Query("SELECT * FROM command_templates ORDER BY isBuiltIn DESC, id ASC")
    fun observeAll(): Flow<List<CommandTemplateEntity>>

    @Query("SELECT COUNT(*) FROM command_templates")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(templates: List<CommandTemplateEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(template: CommandTemplateEntity)

    @Delete
    suspend fun delete(template: CommandTemplateEntity)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_items ORDER BY position ASC, addedAt ASC")
    fun observeAllItems(): Flow<List<PlaylistItemEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC, addedAt ASC")
    suspend fun getItemsForPlaylist(playlistId: Long): List<PlaylistItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun clearPlaylistItems(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: PlaylistItemEntity)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND downloadId = :downloadId")
    suspend fun removeItem(playlistId: Long, downloadId: String)

    @Query("UPDATE playlist_items SET position = :position WHERE playlistId = :playlistId AND downloadId = :downloadId")
    suspend fun updatePosition(playlistId: Long, downloadId: String, position: Int)
}

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE downloadId = :downloadId LIMIT 1")
    suspend fun getByDownloadId(downloadId: String): LyricsEntity?

    @Query("SELECT * FROM lyrics WHERE downloadId = :downloadId LIMIT 1")
    fun observeByDownloadId(downloadId: String): Flow<LyricsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(lyrics: LyricsEntity)

    @Query("UPDATE lyrics SET offsetMs = :offsetMs, updatedAt = :updatedAt WHERE downloadId = :downloadId")
    suspend fun updateOffset(downloadId: String, offsetMs: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM lyrics WHERE downloadId = :downloadId")
    suspend fun delete(downloadId: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY timestamp DESC LIMIT 20")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE `query` = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface SavedMediaDao {
    @Query("SELECT * FROM saved_media ORDER BY savedAt DESC")
    fun observeAll(): Flow<List<SavedMediaEntity>>

    @Query("SELECT * FROM saved_media WHERE lastPlayedAt IS NOT NULL ORDER BY lastPlayedAt DESC LIMIT 30")
    fun observeRecentlyPlayed(): Flow<List<SavedMediaEntity>>

    @Query("SELECT * FROM saved_media WHERE isFavorite = 1 ORDER BY savedAt DESC")
    fun observeFavorites(): Flow<List<SavedMediaEntity>>

    @Query("SELECT * FROM saved_media WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SavedMediaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SavedMediaEntity)

    @Query("UPDATE saved_media SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE saved_media SET lastPositionMs = :posMs, lastPlayedAt = :playedAt WHERE id = :id")
    suspend fun updatePlaybackPosition(id: String, posMs: Long, playedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM saved_media WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface QueueDao {
    @Query("SELECT * FROM playback_queue ORDER BY position ASC")
    suspend fun getAll(): List<QueueItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceAll(items: List<QueueItemEntity>)

    @Query("DELETE FROM playback_queue")
    suspend fun clear()
}
