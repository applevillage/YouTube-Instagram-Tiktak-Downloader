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
      isAparatHost(host) -> parseAparatUri(trimmed, uri)
      isTikTokHost(host) -> parseTikTokUri(trimmed, uri, host)
      isTwitterXHost(host) -> parseTwitterXUri(trimmed, uri)
      isPinterestHost(host) -> parsePinterestUri(trimmed, uri, host)
      isRubikaHost(host) -> parseRubikaUri(trimmed, uri)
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

  private fun isAparatHost(host: String): Boolean {
    return host == "aparat.com" || host == "m.aparat.com"
  }

  private fun isTikTokHost(host: String): Boolean {
    return host == "tiktok.com" ||
      host == "m.tiktok.com" ||
      host == "vm.tiktok.com" ||
      host == "vt.tiktok.com"
  }

  private fun isTwitterXHost(host: String): Boolean {
    return host == "x.com" ||
      host == "mobile.x.com" ||
      host == "twitter.com" ||
      host == "mobile.twitter.com" ||
      host == "m.twitter.com" ||
      host == "fxtwitter.com" ||
      host == "vxtwitter.com" ||
      host == "fixvx.com" ||
      host == "fixupx.com" ||
      host == "twittpr.com"
  }

  private fun isPinterestHost(host: String): Boolean {
    return host == "pin.it" ||
      host == "pinterest.com" ||
      host.endsWith(".pinterest.com") ||
      host.startsWith("pinterest.")
  }

  private fun isRubikaHost(host: String): Boolean {
    return host == "rubika.ir" ||
      host == "m.rubika.ir" ||
      host == "web.rubika.ir" ||
      host == "rubino.ir" ||
      host == "m.rubino.ir"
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
    if (first == "share") {
      val typeSegment = segments.getOrNull(1)?.lowercase()
      val code =
        when (typeSegment) {
          "reel",
          "reels",
          "p",
          "tv" -> segments.getOrNull(2)
          else -> segments.getOrNull(1)
        }?.takeIf { it.isNotBlank() } ?: return null

      val contentType =
        when (typeSegment) {
          "reel",
          "reels" -> MediaContentType.REEL
          "tv" -> MediaContentType.VIDEO
          else -> MediaContentType.POST
        }
      val normalized =
        when (typeSegment) {
          "reel",
          "reels",
          "p",
          "tv" -> "https://www.instagram.com/share/$typeSegment/$code/"
          else -> "https://www.instagram.com/share/$code/"
        }
      return ParsedMediaUrl(
        rawUrl = rawUrl,
        normalizedUrl = normalized,
        platform = MediaPlatform.INSTAGRAM,
        contentType = contentType,
        mediaId = code,
      )
    }

    if (first == "stories" && segments.size >= 3) {
      val user = segments[1]
      val storyId = segments[2]
      return ParsedMediaUrl(
        rawUrl = rawUrl,
        normalizedUrl = "https://www.instagram.com/stories/$user/$storyId/",
        platform = MediaPlatform.INSTAGRAM,
        contentType = MediaContentType.STORY,
        mediaId = "$user/$storyId",
      )
    }

    val typeIdx =
      segments.indexOfFirst {
        val lower = it.lowercase()
        lower == "reel" || lower == "reels" || lower == "p" || lower == "tv"
      }
    if (typeIdx < 0 || typeIdx + 1 >= segments.size) return null

    val typeKey = segments[typeIdx].lowercase()
    val code = segments[typeIdx + 1].takeIf { it.isNotBlank() } ?: return null
    return when (typeKey) {
      "reel",
      "reels" ->
        ParsedMediaUrl(
          rawUrl = rawUrl,
          normalizedUrl = "https://www.instagram.com/reel/$code/",
          platform = MediaPlatform.INSTAGRAM,
          contentType = MediaContentType.REEL,
          mediaId = code,
        )
      "p" ->
        ParsedMediaUrl(
          rawUrl = rawUrl,
          normalizedUrl = "https://www.instagram.com/p/$code/",
          platform = MediaPlatform.INSTAGRAM,
          contentType = MediaContentType.POST,
          mediaId = code,
        )
      "tv" ->
        ParsedMediaUrl(
          rawUrl = rawUrl,
          normalizedUrl = "https://www.instagram.com/tv/$code/",
          platform = MediaPlatform.INSTAGRAM,
          contentType = MediaContentType.VIDEO,
          mediaId = code,
        )
      else -> null
    }
  }

  private fun parseAparatUri(rawUrl: String, uri: URI): ParsedMediaUrl? {
    val segments = (uri.path ?: "").split('/').filter { it.isNotBlank() }
    val vIdx = segments.indexOfFirst { it.equals("v", ignoreCase = true) }
    val embedIdx = segments.indexOfFirst { it.equals("embed", ignoreCase = true) }
    val hashIdx = segments.indexOfFirst { it.equals("videohash", ignoreCase = true) }

    val videoHash =
      when {
        hashIdx >= 0 && hashIdx + 1 < segments.size -> segments[hashIdx + 1]
        vIdx >= 0 && vIdx + 1 < segments.size -> segments[vIdx + 1]
        embedIdx >= 0 && embedIdx + 1 < segments.size -> segments[embedIdx + 1]
        else -> queryParam(uri.rawQuery, "videohash")
      }?.takeIf { it.matches(Regex("""^[A-Za-z0-9_-]{4,24}$""")) } ?: return null

    return ParsedMediaUrl(
      rawUrl = rawUrl,
      normalizedUrl = "https://www.aparat.com/v/$videoHash",
      platform = MediaPlatform.APARAT,
      contentType = MediaContentType.VIDEO,
      mediaId = videoHash,
    )
  }

  private fun parseTikTokUri(rawUrl: String, uri: URI, host: String): ParsedMediaUrl? {
    val segments = (uri.path ?: "").split('/').filter { it.isNotBlank() }
    if (segments.isEmpty()) return null

    if (host == "vm.tiktok.com" || host == "vt.tiktok.com") {
      val code = segments[0].takeIf { it.isNotBlank() } ?: return null
      return ParsedMediaUrl(
        rawUrl = rawUrl,
        normalizedUrl = "https://$host/$code",
        platform = MediaPlatform.TIKTOK,
        contentType = MediaContentType.VIDEO,
        mediaId = code,
      )
    }

    val mediaIdx =
      segments.indexOfFirst {
        it.equals("video", ignoreCase = true) || it.equals("photo", ignoreCase = true)
      }
    if (mediaIdx >= 0 && mediaIdx + 1 < segments.size) {
      val isPhoto = segments[mediaIdx].equals("photo", ignoreCase = true)
      val videoId =
        segments[mediaIdx + 1].takeIf { it.matches(Regex("""^\d{6,25}$""")) } ?: return null
      val userSegment = segments.firstOrNull { it.startsWith("@") }
      val kindSegment = if (isPhoto) "photo" else "video"
      val normalized =
        if (userSegment != null) "https://www.tiktok.com/$userSegment/$kindSegment/$videoId"
        else "https://www.tiktok.com/$kindSegment/$videoId"
      return ParsedMediaUrl(
        rawUrl = rawUrl,
        normalizedUrl = normalized,
        platform = MediaPlatform.TIKTOK,
        contentType = if (isPhoto) MediaContentType.CAROUSEL else MediaContentType.VIDEO,
        mediaId = videoId,
      )
    }

    if (segments[0].equals("t", ignoreCase = true) && segments.size >= 2) {
      val code = segments[1]
      return ParsedMediaUrl(
        rawUrl = rawUrl,
        normalizedUrl = "https://www.tiktok.com/t/$code",
        platform = MediaPlatform.TIKTOK,
        contentType = MediaContentType.VIDEO,
        mediaId = code,
      )
    }

    if (segments[0].equals("v", ignoreCase = true) && segments.size >= 2) {
      val videoId = segments[1].removeSuffix(".html").takeIf { it.isNotBlank() } ?: return null
      return ParsedMediaUrl(
        rawUrl = rawUrl,
        normalizedUrl = "https://www.tiktok.com/v/$videoId.html",
        platform = MediaPlatform.TIKTOK,
        contentType = MediaContentType.VIDEO,
        mediaId = videoId,
      )
    }

    return null
  }

  private fun parseTwitterXUri(rawUrl: String, uri: URI): ParsedMediaUrl? {
    val segments = (uri.path ?: "").split('/').filter { it.isNotBlank() }
    val statusIdx =
      segments.indexOfFirst {
        it.equals("status", ignoreCase = true) || it.equals("statuses", ignoreCase = true)
      }
    if (statusIdx < 0 || statusIdx + 1 >= segments.size) return null
    val statusId =
      segments[statusIdx + 1].takeIf { it.matches(Regex("""^\d{5,25}$""")) } ?: return null
    val handle =
      if (statusIdx >= 1 && segments[statusIdx - 1] != "i" && segments[statusIdx - 1] != "web") {
        segments[statusIdx - 1]
      } else {
        "i"
      }
    return ParsedMediaUrl(
      rawUrl = rawUrl,
      normalizedUrl = "https://x.com/$handle/status/$statusId",
      platform = MediaPlatform.TWITTER_X,
      contentType = MediaContentType.POST,
      mediaId = statusId,
    )
  }

  private fun parsePinterestUri(rawUrl: String, uri: URI, host: String): ParsedMediaUrl? {
    val segments = (uri.path ?: "").split('/').filter { it.isNotBlank() }
    if (segments.isEmpty()) return null

    if (host == "pin.it") {
      val code = segments[0].takeIf { it.isNotBlank() } ?: return null
      return ParsedMediaUrl(
        rawUrl = rawUrl,
        normalizedUrl = "https://pin.it/$code",
        platform = MediaPlatform.PINTEREST,
        contentType = MediaContentType.PIN,
        mediaId = code,
      )
    }

    val pinIdx = segments.indexOfFirst { it.equals("pin", ignoreCase = true) }
    if (pinIdx >= 0 && pinIdx + 1 < segments.size) {
      val pinId = segments[pinIdx + 1].takeIf { it.isNotBlank() } ?: return null
      return ParsedMediaUrl(
        rawUrl = rawUrl,
        normalizedUrl = "https://www.pinterest.com/pin/$pinId/",
        platform = MediaPlatform.PINTEREST,
        contentType = MediaContentType.PIN,
        mediaId = pinId,
      )
    }

    return null
  }

  private fun parseRubikaUri(rawUrl: String, uri: URI): ParsedMediaUrl? {
    val segments = (uri.path ?: "").split('/').filter { it.isNotBlank() }
    if (segments.size < 2) return null
    val postIdx = segments.indexOfFirst { it.equals("post", ignoreCase = true) }
    if (postIdx >= 0 && postIdx + 1 < segments.size) {
      val postId =
        segments[postIdx + 1].takeIf { it.matches(Regex("""^[A-Za-z0-9_-]{4,40}$""")) }
          ?: return null
      val isRubino = uri.host?.lowercase()?.contains("rubino") == true
      val baseHost = if (isRubino) "https://rubino.ir" else "https://rubika.ir"
      return ParsedMediaUrl(
        rawUrl = rawUrl,
        normalizedUrl = "$baseHost/post/$postId",
        platform = MediaPlatform.RUBIKA,
        contentType = MediaContentType.POST,
        mediaId = postId,
      )
    }

    // Channel/public post links like https://rubika.ir/<channel_handle>/<numeric_post_id>
    if (segments.size >= 2 && segments[1].matches(Regex("""^\d{2,20}$"""))) {
      val handle = segments[0]
      val msgId = segments[1]
      return ParsedMediaUrl(
        rawUrl = rawUrl,
        normalizedUrl = "https://rubika.ir/$handle/$msgId",
        platform = MediaPlatform.RUBIKA,
        contentType = MediaContentType.POST,
        mediaId = "${handle}_$msgId",
      )
    }

    return null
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
