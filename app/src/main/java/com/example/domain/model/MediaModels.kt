package com.example.domain.model

enum class MediaPlatform {
  YOUTUBE,
  INSTAGRAM,
  APARAT,
  TIKTOK,
  TWITTER_X,
  PINTEREST,
  RUBIKA,
}

enum class MediaContentType {
  VIDEO,
  SHORTS,
  REEL,
  POST,
  CAROUSEL,
  STORY,
  PIN,
}

enum class MediaStreamKind {
  VIDEO_WITH_AUDIO,
  VIDEO_ONLY,
  AUDIO_ONLY,
  IMAGE,
}

enum class DetectionSource {
  SHARE_INTENT,
  CLIPBOARD_AUTO,
  MANUAL_PASTE,
}

enum class DownloadStatus {
  QUEUED,
  RUNNING,
  PAUSED,
  COMPLETED,
  FAILED,
}

data class DownloadOption(
  val id: String,
  val label: String,
  val qualityLabel: String,
  val formatExt: String,
  val mimeType: String,
  val kind: MediaStreamKind,
  val sizeBytes: Long? = null,
  val url: String,
  val bitrateKbps: Int? = null,
  val width: Int? = null,
  val height: Int? = null,
  val headers: Map<String, String> = emptyMap(),
)

data class ExtractedMedia(
  val originalUrl: String,
  val normalizedUrl: String,
  val platform: MediaPlatform,
  val contentType: MediaContentType,
  val title: String,
  val author: String,
  val thumbnailUrl: String?,
  val durationSeconds: Long? = null,
  val options: List<DownloadOption>,
  val warningNote: String? = null,
)

data class ParsedMediaUrl(
  val rawUrl: String,
  val normalizedUrl: String,
  val platform: MediaPlatform,
  val contentType: MediaContentType,
  val mediaId: String,
)
