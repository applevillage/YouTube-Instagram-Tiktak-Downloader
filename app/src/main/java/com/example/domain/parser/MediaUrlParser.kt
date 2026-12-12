package com.example.domain.parser

import com.example.domain.model.MediaContentType
import com.example.domain.model.MediaPlatform
import com.example.domain.model.ParsedMediaUrl
import java.net.URI
import java.net.URLDecoder

object MediaUrlParser {

  private val urlRegex = Regex("""https?://[^\s<>"'\)\]]+""", RegexOption.IGNORE_CASE)
  private val youtubeIdRegex = Regex("""^[A-Za-z0-9_-]{11}$""")

  fun extractFirstSupportedUrl(rawText: String?): ParsedMediaUrl? {
    if (rawText.isNullOrBlank()) return null
    val candidates = urlRegex.findAll(rawText).map { cleanTrailingPunctuation(it.value) }.toList()
    for (candidate in candidates) {
      parseUrl(candidate)?.let {
        return it
      }
    }
    return parseUrl(rawText.trim())
  }

  fun parseUrl(input: String): ParsedMediaUrl? {
    val trimmed = cleanTrailingPunctuation(input.trim())
    if (!trimmed.startsWith("http://", ignoreCase = true) &&
      !trimmed.startsWith("https://", ignoreCase = true)
    ) {
      return null
    }
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
    val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null

    return when {
      isYouTubeHost(host) -> parseYouTubeUri(trimmed, uri, host)
      isInstagramHost(host) -> parseInstagramUri(trimmed, uri)
      else -> null
    }
  }

  private fun isYouTubeHost(host: String): Boolean {
    return host == "youtube.com" ||
      host == "m.youtube.com" ||
      host == "music.youtube.com" ||
      host == "youtu.be" ||
      host == "youtube-nocookie.com"
  }

  private fun isInstagramHost(host: String): Boolean {
    return host == "instagram.com" || host == "m.instagram.com" || host == "instagr.am"
  }

  private fun parseYouTubeUri(rawUrl: String, uri: URI, host: String): ParsedMediaUrl? {
    val segments = (uri.path ?: "").split('/').filter { it.isNotBlank() }
    var videoId: String? = null
    var contentType = MediaContentType.VIDEO

    if (host == "youtu.be") {
      videoId = segments.firstOrNull()
    } else if (segments.isNotEmpty()) {
      when (segments[0].lowercase()) {
        "watch" -> videoId = queryParam(uri.rawQuery, "v")
        "shorts" -> {
          videoId = segments.getOrNull(1)
          contentType = MediaContentType.SHORTS
        }
        "live",
        "embed",
        "v" -> videoId = segments.getOrNull(1)
      }
    }
    if (videoId.isNullOrBlank()) {
      videoId = queryParam(uri.rawQuery, "v")
    }
    val validId = videoId?.takeIf { youtubeIdRegex.matches(it) } ?: return null
    val normalized =
      if (contentType == MediaContentType.SHORTS) {
        "https://www.youtube.com/shorts/$validId"
      } else {
        "https://www.youtube.com/watch?v=$validId"
      }

    return ParsedMediaUrl(
      rawUrl = rawUrl,
      normalizedUrl = normalized,
      platform = MediaPlatform.YOUTUBE,
      contentType = contentType,
      mediaId = validId,
    )
  }

  private fun parseInstagramUri(rawUrl: String, uri: URI): ParsedMediaUrl? {
    val segments = (uri.path ?: "").split('/').filter { it.isNotBlank() }
    if (segments.isEmpty()) return null

    val first = segments[0].lowercase()
    return when {
      first == "reel" || first == "reels" -> {
        val code = segments.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
        ParsedMediaUrl(
          rawUrl = rawUrl,
          normalizedUrl = "https://www.instagram.com/reel/$code/",
          platform = MediaPlatform.INSTAGRAM,
          contentType = MediaContentType.REEL,
          mediaId = code,
        )
      }
      first == "p" -> {
        val code = segments.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
        ParsedMediaUrl(
          rawUrl = rawUrl,
          normalizedUrl = "https://www.instagram.com/p/$code/",
          platform = MediaPlatform.INSTAGRAM,
          contentType = MediaContentType.POST,
          mediaId = code,
        )
      }
      first == "tv" -> {
        val code = segments.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
        ParsedMediaUrl(
          rawUrl = rawUrl,
          normalizedUrl = "https://www.instagram.com/tv/$code/",
          platform = MediaPlatform.INSTAGRAM,
          contentType = MediaContentType.VIDEO,
          mediaId = code,
        )
      }
      first == "stories" && segments.size >= 3 -> {
        val user = segments[1]
        val storyId = segments[2]
        ParsedMediaUrl(
          rawUrl = rawUrl,
          normalizedUrl = "https://www.instagram.com/stories/$user/$storyId/",
          platform = MediaPlatform.INSTAGRAM,
          contentType = MediaContentType.STORY,
          mediaId = "$user/$storyId",
        )
      }
      else -> null
    }
  }

  private fun queryParam(rawQuery: String?, key: String): String? {
    if (rawQuery.isNullOrBlank()) return null
    for (pair in rawQuery.split('&')) {
      val idx = pair.indexOf('=')
      if (idx <= 0) continue
      val paramKey = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrNull()
      if (paramKey == key) {
        return runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrNull()
      }
    }
    return null
  }

  private fun cleanTrailingPunctuation(url: String): String {
    return url.trimEnd('.', ',', ';', '!', '?', ')', ']', '"', '\'', '،', '؛')
  }
}
