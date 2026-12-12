package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.domain.model.DownloadStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadRecordDao {

  @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
  fun observeAll(): Flow<List<DownloadRecordEntity>>

  @Query("SELECT * FROM downloads WHERE status IN ('QUEUED', 'RUNNING', 'PAUSED')")
  suspend fun getActiveDownloads(): List<DownloadRecordEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(record: DownloadRecordEntity): Long

  @Query(
    """
    UPDATE downloads
    SET status = :status,
        bytesDownloaded = :bytesDownloaded,
        totalBytes = :totalBytes,
        localUri = COALESCE(:localUri, localUri)
    WHERE id = :id
    """
  )
  suspend fun updateProgress(
    id: Long,
    status: DownloadStatus,
    bytesDownloaded: Long,
    totalBytes: Long,
    localUri: String?,
  )

  @Query("DELETE FROM downloads WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM downloads WHERE status IN ('COMPLETED', 'FAILED')")
  suspend fun clearFinished()
}
