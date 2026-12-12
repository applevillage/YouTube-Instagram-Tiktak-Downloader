package com.example.data.download

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.FileProvider
import com.example.data.local.DownloadRecordDao
import com.example.data.local.DownloadRecordEntity
import com.example.domain.model.DownloadOption
import com.example.domain.model.DownloadStatus
import com.example.domain.model.ExtractedMedia
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

class SystemDownloadRepository(
  private val context: Context,
  private val dao: DownloadRecordDao,
  private val scope: CoroutineScope,
  private val onCloudStatusUpdate: (suspend (cloudDocId: String, status: DownloadStatus) -> Unit)? =
    null,
) {
  private val downloadManager =
    context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

  private var pollingJob: Job? = null

  val downloadsFlow: Flow<List<DownloadRecordEntity>> = dao.observeAll()

  init {
    ensurePollingIfNeeded()
  }

  suspend fun enqueueDownload(
    media: ExtractedMedia,
    option: DownloadOption,
    wifiOnly: Boolean,
    cloudDocId: String? = null,
  ): Long {
    val sanitizedTitle =
      media.title
        .replace(Regex("""[\\/:*?"<>|\n\r]+"""), "_")
        .trim()
        .take(48)
        .ifBlank { "media_${System.currentTimeMillis()}" }
    val fileName =
      "${sanitizedTitle}_${option.qualityLabel}.${option.formatExt}".replace(" ", "_")

    val request =
      DownloadManager.Request(Uri.parse(option.url)).apply {
        setTitle(media.title)
        setDescription("دکتر دانلودر • ${option.qualityLabel}")
        setMimeType(option.mimeType)
        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        setAllowedOverMetered(!wifiOnly)
        setAllowedOverRoaming(!wifiOnly)
        option.headers.forEach { (key, value) -> addRequestHeader(key, value) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          setDestinationInExternalPublicDir(
            Environment.DIRECTORY_DOWNLOADS,
            "DrDownloader/$fileName",
          )
        } else {
          setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
        }
      }

    val systemId = downloadManager.enqueue(request)
    val entity =
      DownloadRecordEntity(
        systemDownloadId = systemId,
        title = media.title,
        author = media.author,
        platform = media.platform,
        qualityLabel = option.qualityLabel,
        formatExt = option.formatExt,
        mimeType = option.mimeType,
        kind = option.kind,
        sourceUrl = media.normalizedUrl,
        thumbnailUrl = media.thumbnailUrl,
        fileName = fileName,
        localUri = null,
        bytesDownloaded = 0L,
        totalBytes = option.sizeBytes ?: -1L,
        status = DownloadStatus.QUEUED,
        cloudDocId = cloudDocId,
      )
    val rowId = dao.insert(entity)
    ensurePollingIfNeeded()
    return rowId
  }

  fun ensurePollingIfNeeded() {
    if (pollingJob?.isActive == true) return
    pollingJob =
      scope.launch(Dispatchers.IO) {
        while (true) {
          val active = dao.getActiveDownloads()
          if (active.isEmpty()) break
          for (item in active) {
            syncRecordWithDownloadManager(item)
          }
          delay(650L)
        }
      }
  }

  private suspend fun syncRecordWithDownloadManager(item: DownloadRecordEntity) {
    val query = DownloadManager.Query().setFilterById(item.systemDownloadId)
    val cursor: Cursor? = runCatching { downloadManager.query(query) }.getOrNull()
    if (cursor == null) {
      dao.updateProgress(item.id, DownloadStatus.FAILED, item.bytesDownloaded, item.totalBytes, null)
      item.cloudDocId?.let { onCloudStatusUpdate?.invoke(it, DownloadStatus.FAILED) }
      return
    }
    cursor.use { c ->
      if (!c.moveToFirst()) {
        dao.updateProgress(
          item.id,
          DownloadStatus.FAILED,
          item.bytesDownloaded,
          item.totalBytes,
          null,
        )
        item.cloudDocId?.let { onCloudStatusUpdate?.invoke(it, DownloadStatus.FAILED) }
        return
      }
      val statusIdx = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
      val downloadedIdx = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
      val totalIdx = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
      val uriIdx = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)

      val rawStatus = if (statusIdx >= 0) c.getInt(statusIdx) else DownloadManager.STATUS_FAILED
      val downloaded = if (downloadedIdx >= 0) c.getLong(downloadedIdx) else 0L
      val total = if (totalIdx >= 0) c.getLong(totalIdx) else item.totalBytes
      val rawLocalUri = if (uriIdx >= 0) c.getString(uriIdx) else null

      val mappedStatus =
        when (rawStatus) {
          DownloadManager.STATUS_PENDING -> DownloadStatus.QUEUED
          DownloadManager.STATUS_RUNNING -> DownloadStatus.RUNNING
          DownloadManager.STATUS_PAUSED -> DownloadStatus.PAUSED
          DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus.COMPLETED
          else -> DownloadStatus.FAILED
        }

      dao.updateProgress(
        id = item.id,
        status = mappedStatus,
        bytesDownloaded = downloaded,
        totalBytes = total,
        localUri = rawLocalUri,
      )

      if (mappedStatus != item.status &&
        (mappedStatus == DownloadStatus.COMPLETED || mappedStatus == DownloadStatus.FAILED)
      ) {
        item.cloudDocId?.let { onCloudStatusUpdate?.invoke(it, mappedStatus) }
      }
    }
  }

  suspend fun cancelOrDelete(record: DownloadRecordEntity) {
    if (record.status == DownloadStatus.QUEUED ||
      record.status == DownloadStatus.RUNNING ||
      record.status == DownloadStatus.PAUSED
    ) {
      runCatching { downloadManager.remove(record.systemDownloadId) }
    }
    dao.deleteById(record.id)
  }

  suspend fun clearFinished() {
    dao.clearFinished()
  }

  fun openDownloadedFile(record: DownloadRecordEntity): Boolean {
    val contentUri = resolveShareableUri(record) ?: return false
    val intent =
      Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(contentUri, record.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return runCatching {
        context.startActivity(intent)
        true
      }
      .getOrDefault(false)
  }

  fun shareDownloadedFile(record: DownloadRecordEntity): Boolean {
    val contentUri = resolveShareableUri(record) ?: return false
    val shareIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = record.mimeType
        putExtra(Intent.EXTRA_STREAM, contentUri)
        putExtra(Intent.EXTRA_TEXT, record.title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    val chooser =
      Intent.createChooser(shareIntent, "اشتراک‌گذاری با").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return runCatching {
        context.startActivity(chooser)
        true
      }
      .getOrDefault(false)
  }

  private fun resolveShareableUri(record: DownloadRecordEntity): Uri? {
    runCatching { downloadManager.getUriForDownloadedFile(record.systemDownloadId) }
      .getOrNull()
      ?.let {
        return it
      }
    val rawUri = record.localUri ?: return null
    val parsed = Uri.parse(rawUri)
    if (parsed.scheme == "content") return parsed
    if (parsed.scheme == "file") {
      val path = parsed.path ?: return null
      val file = File(path)
      if (file.exists()) {
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
          }
          .getOrNull()
      }
    }
    return null
  }
}
