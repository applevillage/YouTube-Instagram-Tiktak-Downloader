package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.DownloadStatus
import com.example.domain.model.MediaPlatform
import com.example.domain.model.MediaStreamKind

@Entity(tableName = "downloads")
data class DownloadRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val systemDownloadId: Long,
  val title: String,
  val author: String,
  val platform: MediaPlatform,
  val qualityLabel: String,
  val formatExt: String,
  val mimeType: String,
  val kind: MediaStreamKind,
  val sourceUrl: String,
  val thumbnailUrl: String?,
  val fileName: String,
  val localUri: String?,
  val bytesDownloaded: Long = 0L,
  val totalBytes: Long = -1L,
  val status: DownloadStatus = DownloadStatus.QUEUED,
  val cloudDocId: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
)
