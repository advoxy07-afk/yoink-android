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
