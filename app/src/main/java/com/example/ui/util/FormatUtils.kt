package com.example.ui.util

import java.util.Locale

fun formatFileSize(bytes: Long?): String {
  if (bytes == null || bytes <= 0L) return "حجم نامشخص"
  val kb = bytes / 1024.0
  val mb = kb / 1024.0
  val gb = mb / 1024.0
  return when {
    gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
    mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
    else -> String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
  }
}

fun formatDuration(seconds: Long?): String? {
  if (seconds == null || seconds <= 0L) return null
  val hrs = seconds / 3600
  val mins = (seconds % 3600) / 60
  val secs = seconds % 60
  return if (hrs > 0) {
    String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
  } else {
    String.format(Locale.US, "%02d:%02d", mins, secs)
  }
}
