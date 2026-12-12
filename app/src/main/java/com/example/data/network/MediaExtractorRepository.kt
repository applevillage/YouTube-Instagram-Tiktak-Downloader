package com.example.data.network

import com.example.domain.model.DownloadOption
import com.example.domain.model.ExtractedMedia
import com.example.domain.model.MediaContentType
import com.example.domain.model.MediaPlatform
import com.example.domain.model.MediaStreamKind
import com.example.domain.model.ParsedMediaUrl
import java.net.URLDecoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

sealed class ExtractionResult {
  data class Success(val media: ExtractedMedia) : ExtractionResult()

  data class Error(val message: String, val normalizedUrl: String) : ExtractionResult()
}

class MediaExtractorRepository(
  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()
) {

  suspend fun extract(parsed: ParsedMediaUrl): ExtractionResult =
    withContext(Dispatchers.IO) {
      runCatching {
          when (parsed.platform) {
            MediaPlatform.YOUTUBE -> extractYouTube(parsed)
            MediaPlatform.INSTAGRAM -> extractInstagram(parsed)
            MediaPlatform.APARAT -> SocialExtractors.extractAparat(client, parsed)
            MediaPlatform.TIKTOK -> SocialExtractors.extractTikTok(client, parsed)
            MediaPlatform.TWITTER_X -> SocialExtractors.extractTwitterX(client, parsed)
            MediaPlatform.PINTEREST -> SocialExtractors.extractPinterest(client, parsed)
            MediaPlatform.RUBIKA -> SocialExtractors.extractRubika(client, parsed)
          }
        }
        .getOrElse { throwable ->
          ExtractionResult.Error(
            message =
              "خطا در برقراری ارتباط یا دریافت اطلاعات لینک (${throwable.localizedMessage ?: "نامشخص"}).",
            normalizedUrl = parsed.normalizedUrl,
          )
        }
    }

  private fun extractYouTube(parsed: ParsedMediaUrl): ExtractionResult {
    val videoId = parsed.mediaId
    val oEmbed = fetchYouTubeOEmbed(parsed.normalizedUrl)
    var title = oEmbed?.optString("title")?.takeIf { it.isNotBlank() } ?: "ویدیوی یوتیوب ($videoId)"
    var author = oEmbed?.optString("author_name")?.takeIf { it.isNotBlank() } ?: "YouTube"
    var thumbnail =
      oEmbed?.optString("thumbnail_url")?.takeIf { it.isNotBlank() }
        ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
    var durationSeconds: Long? = null
    var playabilityReason: String? = null

    val collectedOptions = mutableListOf<DownloadOption>()

    // Try multiple InnerTube client contexts that return direct streaming URLs
    val clientProfiles =
      listOf(
        InnerTubeProfile(
          clientName = "ANDROID_VR",
          clientVersion = "1.60.19",
          userAgent =
            "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
          clientId = "28",
          osName = "Android",
          osVersion = "12L",
        ),
        InnerTubeProfile(
          clientName = "IOS",
          clientVersion = "19.29.1",
          userAgent =
            "com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X;)",
          clientId = "5",
          osName = "iPhone",
          osVersion = "17.5.1.21F90",
        ),
        InnerTubeProfile(
          clientName = "ANDROID",
          clientVersion = "19.29.37",
          userAgent =
            "com.google.android.youtube/19.29.37 (Linux; U; Android 14) gzip",
          clientId = "3",
          osName = "Android",
          osVersion = "14",
        ),
      )

    for (profile in clientProfiles) {
      val playerJson = fetchInnerTubePlayer(videoId, profile) ?: continue
      val videoDetails = playerJson.optJSONObject("videoDetails")
      if (videoDetails != null) {
        videoDetails.optString("title").takeIf { it.isNotBlank() }?.let { title = it }
        videoDetails.optString("author").takeIf { it.isNotBlank() }?.let { author = it }
        videoDetails.optString("lengthSeconds").toLongOrNull()?.let { durationSeconds = it }
        val thumbs = videoDetails.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        if (thumbs != null && thumbs.length() > 0) {
          thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")?.takeIf { it.isNotBlank() }?.let {
            thumbnail = it
          }
        }
      }

      val statusObj = playerJson.optJSONObject("playabilityStatus")
      val status = statusObj?.optString("status") ?: ""
      if (status != "OK" && status.isNotBlank()) {
        playabilityReason = statusObj?.optString("reason")?.takeIf { it.isNotBlank() } ?: status
      }

      val streamingData = playerJson.optJSONObject("streamingData")
      if (streamingData != null) {
        val parsedStreams = parseYouTubeStreamingData(streamingData, profile.userAgent)
        if (parsedStreams.isNotEmpty()) {
          collectedOptions.addAll(parsedStreams)
          break
        }
      }
    }

    // Fallback: fetch watch HTML and inspect ytInitialPlayerResponse
    if (collectedOptions.isEmpty()) {
      val watchPlayer = fetchYouTubeWatchHtmlPlayer(videoId)
      if (watchPlayer != null) {
        val videoDetails = watchPlayer.optJSONObject("videoDetails")
        if (videoDetails != null) {
          videoDetails.optString("title").takeIf { it.isNotBlank() }?.let { title = it }
          videoDetails.optString("author").takeIf { it.isNotBlank() }?.let { author = it }
          videoDetails.optString("lengthSeconds").toLongOrNull()?.let { durationSeconds = it }
        }
        val streamingData = watchPlayer.optJSONObject("streamingData")
        if (streamingData != null) {
          collectedOptions.addAll(parseYouTubeStreamingData(streamingData, DESKTOP_USER_AGENT))
        }
      }
    }

    val deduped = deduplicateAndSortOptions(collectedOptions)

    if (deduped.isEmpty()) {
      val reasonMsg =
        when {
          !playabilityReason.isNullOrBlank() ->
            "یوتیوب دسترسی مستقیم به استریم این ویدیو را محدود کرده است ($playabilityReason)."
          oEmbed != null ->
            "اطلاعات ویدیو «$title» دریافت شد، اما لینک مستقیم استریم بدون رمزنگاری برای این ویدیو از طرف یوتیوب در دسترس نبود."
          else -> "امکان دریافت اطلاعات این لینک از یوتیوب وجود نداشت. لطفاً از عمومی بودن ویدیو و اتصال اینترنت مطمئن شوید."
        }
      return ExtractionResult.Error(message = reasonMsg, normalizedUrl = parsed.normalizedUrl)
    }

    return ExtractionResult.Success(
      ExtractedMedia(
        originalUrl = parsed.rawUrl,
        normalizedUrl = parsed.normalizedUrl,
        platform = MediaPlatform.YOUTUBE,
        contentType = parsed.contentType,
        title = title,
        author = author,
        thumbnailUrl = thumbnail,
        durationSeconds = durationSeconds,
        options = deduped,
      )
    )
  }

  private fun fetchYouTubeOEmbed(normalizedUrl: String): JSONObject? {
    val url = "https://www.youtube.com/oembed?url=$normalizedUrl&format=json"
    val req = Request.Builder().url(url).header("User-Agent", DESKTOP_USER_AGENT).get().build()
    return runCatching {
        client.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) return null
          val body = resp.body?.string() ?: return null
          JSONObject(body)
        }
      }
      .getOrNull()
  }

  private fun fetchInnerTubePlayer(videoId: String, profile: InnerTubeProfile): JSONObject? {
    val payload =
      JSONObject().apply {
        put(
          "context",
          JSONObject().apply {
            put(
              "client",
              JSONObject().apply {
                put("clientName", profile.clientName)
                put("clientVersion", profile.clientVersion)
                put("osName", profile.osName)
                put("osVersion", profile.osVersion)
                put("hl", "en")
                put("gl", "US")
              },
            )
          },
        )
        put("videoId", videoId)
        put("contentCheckOk", true)
        put("racyCheckOk", true)
      }

    val req =
      Request.Builder()
        .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
        .header("User-Agent", profile.userAgent)
        .header("X-YouTube-Client-Name", profile.clientId)
        .header("X-YouTube-Client-Version", profile.clientVersion)
        .header("Origin", "https://www.youtube.com")
        .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()

    return runCatching {
        client.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) return null
          val body = resp.body?.string() ?: return null
          JSONObject(body)
        }
      }
      .getOrNull()
  }

  private fun fetchYouTubeWatchHtmlPlayer(videoId: String): JSONObject? {
    val req =
      Request.Builder()
        .url("https://www.youtube.com/watch?v=$videoId&bpctr=9999999999&has_verified=1")
        .header("User-Agent", DESKTOP_USER_AGENT)
        .header("Accept-Language", "en-US,en;q=0.9")
        .get()
        .build()

    val html =
      runCatching {
          client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string()
          }
        }
        .getOrNull() ?: return null

    val marker = "var ytInitialPlayerResponse = "
    val startIdx = html.indexOf(marker)
    if (startIdx == -1) return null
    val jsonStart = startIdx + marker.length
    val extractedJson = extractBalancedJson(html, jsonStart) ?: return null
    return runCatching { JSONObject(extractedJson) }.getOrNull()
  }

  private fun parseYouTubeStreamingData(
    streamingData: JSONObject,
    userAgent: String,
  ): List<DownloadOption> {
    val result = mutableListOf<DownloadOption>()
    val headers = mapOf("User-Agent" to userAgent)

    fun processArray(array: JSONArray?, isMuxed: Boolean) {
      if (array == null) return
      for (i in 0 until array.length()) {
        val item = array.optJSONObject(i) ?: continue
        val directUrl = item.optString("url").takeIf { it.isNotBlank() } ?: continue
        val itag = item.optInt("itag", i)
        val mime = item.optString("mimeType").lowercase()
        val qualityLabel = item.optString("qualityLabel").takeIf { it.isNotBlank() }
        val width = item.optInt("width", 0).takeIf { it > 0 }
        val height = item.optInt("height", 0).takeIf { it > 0 }
        val bitrate = item.optInt("bitrate", 0).takeIf { it > 0 }?.div(1000)
        val sizeBytes = item.optString("contentLength").toLongOrNull()

        val isAudio = mime.startsWith("audio/")
        val isMp4 = mime.contains("mp4")
        val isWebm = mime.contains("webm")

        if (!isAudio && !isMp4 && !isWebm) continue

        val ext =
          when {
            isAudio && mime.contains("mp4") -> "m4a"
            isAudio && isWebm -> "webm"
            isMp4 -> "mp4"
            else -> "webm"
          }

        val cleanMime = mime.substringBefore(";").ifBlank { if (isAudio) "audio/mp4" else "video/mp4" }

        val kind =
          when {
            isAudio -> MediaStreamKind.AUDIO_ONLY
            isMuxed -> MediaStreamKind.VIDEO_WITH_AUDIO
            else -> MediaStreamKind.VIDEO_ONLY
          }

        val label =
          when (kind) {
            MediaStreamKind.VIDEO_WITH_AUDIO ->
              "${qualityLabel ?: "${height ?: 360}p"} • ${ext.uppercase()}"
            MediaStreamKind.VIDEO_ONLY ->
              "${qualityLabel ?: "${height ?: 720}p"} • ${ext.uppercase()} (بدون صدا)"
            MediaStreamKind.AUDIO_ONLY ->
              "صوت ${bitrate?.let { "${it}kbps" } ?: "باکیفیت"} • ${ext.uppercase()}"
            MediaStreamKind.IMAGE -> "تصویر"
          }

        result.add(
          DownloadOption(
            id = "yt_${itag}_${kind.name}",
            label = label,
            qualityLabel = qualityLabel ?: bitrate?.let { "${it}kbps" } ?: ext.uppercase(),
            formatExt = ext,
            mimeType = cleanMime,
            kind = kind,
            sizeBytes = sizeBytes,
            url = directUrl,
            bitrateKbps = bitrate,
            width = width,
            height = height,
            headers = headers,
          )
        )
      }
    }

    processArray(streamingData.optJSONArray("formats"), isMuxed = true)
    processArray(streamingData.optJSONArray("adaptiveFormats"), isMuxed = false)
    return result
  }

  private fun extractInstagram(parsed: ParsedMediaUrl): ExtractionResult {
    val shortcode = parsed.mediaId.substringBefore("/")
    var title: String? = null
    var author: String? = null
    var thumbnail: String? = null
    val options = mutableListOf<DownloadOption>()

    // Strategy 1: Instagram public embed/captioned endpoint (rich JSON & media URLs)
    if (parsed.contentType != MediaContentType.STORY) {
      val embedUrl = "https://www.instagram.com/p/$shortcode/embed/captioned/"
      val embedHtml = fetchHtml(embedUrl, DESKTOP_USER_AGENT)
      if (embedHtml != null) {
        parseInstagramEmbedHtml(embedHtml, options).let { meta ->
          if (meta.title != null) title = meta.title
          if (meta.author != null) author = meta.author
          if (meta.thumbnail != null) thumbnail = meta.thumbnail
        }
      }
    }

    // Strategy 2: Direct page HTML OpenGraph + inline JSON fallback
    if (options.isEmpty()) {
      val pageHtml = fetchHtml(parsed.normalizedUrl, MOBILE_USER_AGENT) ?: fetchHtml(parsed.normalizedUrl, DESKTOP_USER_AGENT)
      if (pageHtml != null) {
        parseInstagramPageHtml(pageHtml, options).let { meta ->
          if (title.isNullOrBlank() && meta.title != null) title = meta.title
          if (author.isNullOrBlank() && meta.author != null) author = meta.author
          if (thumbnail.isNullOrBlank() && meta.thumbnail != null) thumbnail = meta.thumbnail
        }
      }
    }

    // Strategy 3: Instagram ?__a=1&__d=dis public JSON endpoint fallback
    if (options.isEmpty() && parsed.contentType != MediaContentType.STORY) {
      val jsonUrl = "https://www.instagram.com/p/$shortcode/?__a=1&__d=dis"
      fetchJsonWithHeaders(jsonUrl)?.let { json ->
        parseInstagramApiJson(json, options).let { meta ->
          if (title.isNullOrBlank() && meta.title != null) title = meta.title
          if (author.isNullOrBlank() && meta.author != null) author = meta.author
          if (thumbnail.isNullOrBlank() && meta.thumbnail != null) thumbnail = meta.thumbnail
        }
      }
    }

    val deduped = deduplicateInstagramOptions(options)

    if (deduped.isEmpty()) {
      return ExtractionResult.Error(
        message =
          "این محتوای اینستاگرام خصوصی است یا اینستاگرام دسترسی مستقیم بدون ورود به حساب را برای آن محدود کرده است.",
        normalizedUrl = parsed.normalizedUrl,
      )
    }

    // Resolve content lengths for top options if missing (fast HEAD check, max 4 items)
    val enriched =
      deduped.mapIndexed { index, opt ->
        if (opt.sizeBytes == null && index < 4) {
          opt.copy(sizeBytes = fetchContentLength(opt.url, opt.headers))
        } else {
          opt
        }
      }

    val resolvedType =
      when {
        enriched.count { it.kind == MediaStreamKind.IMAGE || it.kind == MediaStreamKind.VIDEO_WITH_AUDIO } > 1 &&
          parsed.contentType == MediaContentType.POST -> MediaContentType.CAROUSEL
        else -> parsed.contentType
      }

    return ExtractionResult.Success(
      ExtractedMedia(
        originalUrl = parsed.rawUrl,
        normalizedUrl = parsed.normalizedUrl,
        platform = MediaPlatform.INSTAGRAM,
        contentType = resolvedType,
        title = title?.takeIf { it.isNotBlank() } ?: "پست اینستاگرام ($shortcode)",
        author = author?.takeIf { it.isNotBlank() } ?: "@instagram",
        thumbnailUrl = thumbnail ?: enriched.firstOrNull { it.kind == MediaStreamKind.IMAGE }?.url,
        durationSeconds = null,
        options = enriched,
      )
    )
  }

  private data class InstagramMeta(
    val title: String? = null,
    val author: String? = null,
    val thumbnail: String? = null,
  )

  private fun parseInstagramEmbedHtml(
    html: String,
    outOptions: MutableList<DownloadOption>,
  ): InstagramMeta {
    var title: String? = null
    var author: String? = null
    var thumbnail: String? = null

    // Extract username
    Regex("""class="UsernameText"[^>]*>([^<]+)<""").find(html)?.groupValues?.getOrNull(1)?.let {
      author = "@${it.trim()}"
    }
    // Extract caption
    Regex("""class="Caption"[^>]*>.*?</a>\s*(.*?)</div>""", setOf(RegexOption.DOT_MATCHES_ALL))
      .find(html)
      ?.groupValues
      ?.getOrNull(1)
      ?.let { raw ->
        val cleaned = raw.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
        if (cleaned.isNotBlank()) title = decodeHtmlEntities(cleaned).take(140)
      }

    // Extract video_url occurrences in embedded JS/JSON
    val videoRegex = Regex(""""video_url"\s*:\s*"([^"]+)"""")
    videoRegex.findAll(html).forEachIndexed { idx, match ->
      val cleanUrl = unescapeJsonUrl(match.groupValues[1])
      if (cleanUrl.startsWith("http")) {
        outOptions.add(
          DownloadOption(
            id = "ig_vid_$idx",
            label = if (idx == 0) "ویدیوی اصلی باکیفیت • MP4" else "ویدیوی اسلاید ${idx + 1} • MP4",
            qualityLabel = "HD",
            formatExt = "mp4",
            mimeType = "video/mp4",
            kind = MediaStreamKind.VIDEO_WITH_AUDIO,
            url = cleanUrl,
            headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
          )
        )
      }
    }

    // Extract display_url or EmbeddedMediaImage
    val displayUrlRegex = Regex(""""display_url"\s*:\s*"([^"]+)"""")
    displayUrlRegex.findAll(html).forEachIndexed { idx, match ->
      val cleanUrl = unescapeJsonUrl(match.groupValues[1])
      if (cleanUrl.startsWith("http")) {
        if (thumbnail == null) thumbnail = cleanUrl
        if (outOptions.none { it.kind == MediaStreamKind.VIDEO_WITH_AUDIO } || idx > 0) {
          outOptions.add(
            DownloadOption(
              id = "ig_img_$idx",
              label = if (idx == 0) "تصویر اصلی باکیفیت • JPG" else "تصویر اسلاید ${idx + 1} • JPG",
              qualityLabel = "HD",
              formatExt = "jpg",
              mimeType = "image/jpeg",
              kind = MediaStreamKind.IMAGE,
              url = cleanUrl,
              headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
            )
          )
        }
      }
    }

    if (thumbnail == null) {
      Regex("""class="EmbeddedMediaImage"[^>]*src="([^"]+)"""")
        .find(html)
        ?.groupValues
        ?.getOrNull(1)
        ?.let { src ->
          val clean = decodeHtmlEntities(src)
          thumbnail = clean
          if (outOptions.isEmpty()) {
            outOptions.add(
              DownloadOption(
                id = "ig_embed_img",
                label = "تصویر پست • JPG",
                qualityLabel = "HD",
                formatExt = "jpg",
                mimeType = "image/jpeg",
                kind = MediaStreamKind.IMAGE,
                url = clean,
                headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
              )
            )
          }
        }
    }

    return InstagramMeta(title = title, author = author, thumbnail = thumbnail)
  }

  private fun parseInstagramPageHtml(
    html: String,
    outOptions: MutableList<DownloadOption>,
  ): InstagramMeta {
    val ogTitle = extractMetaContent(html, "og:title")
    val ogDesc = extractMetaContent(html, "og:description")
    val ogImage = extractMetaContent(html, "og:image")
    val ogVideo =
      extractMetaContent(html, "og:video") ?: extractMetaContent(html, "og:video:secure_url")

    if (!ogVideo.isNullOrBlank()) {
      outOptions.add(
        DownloadOption(
          id = "ig_og_video",
          label = "ویدیوی اصلی • MP4",
          qualityLabel = "HD",
          formatExt = "mp4",
          mimeType = "video/mp4",
          kind = MediaStreamKind.VIDEO_WITH_AUDIO,
          url = ogVideo,
          headers = mapOf("User-Agent" to MOBILE_USER_AGENT),
        )
      )
    }

    // Scan JSON video_versions / video_url
    Regex(""""video_url"\s*:\s*"([^"]+)"""").findAll(html).forEachIndexed { idx, m ->
      val url = unescapeJsonUrl(m.groupValues[1])
      if (url.startsWith("http")) {
        outOptions.add(
          DownloadOption(
            id = "ig_page_vid_$idx",
            label = "ویدیو باکیفیت • MP4",
            qualityLabel = "HD",
            formatExt = "mp4",
            mimeType = "video/mp4",
            kind = MediaStreamKind.VIDEO_WITH_AUDIO,
            url = url,
            headers = mapOf("User-Agent" to MOBILE_USER_AGENT),
          )
        )
      }
    }

    if (outOptions.isEmpty() && !ogImage.isNullOrBlank()) {
      outOptions.add(
        DownloadOption(
          id = "ig_og_image",
          label = "تصویر پست • JPG",
          qualityLabel = "HD",
          formatExt = "jpg",
          mimeType = "image/jpeg",
          kind = MediaStreamKind.IMAGE,
          url = ogImage,
          headers = mapOf("User-Agent" to MOBILE_USER_AGENT),
        )
      )
    }

    val parsedAuthor =
      ogTitle?.let {
        Regex("""(@[A-Za-z0-9_.]+)""").find(it)?.groupValues?.getOrNull(1)
      }

    return InstagramMeta(
      title = ogDesc ?: ogTitle,
      author = parsedAuthor,
      thumbnail = ogImage,
    )
  }

  private fun parseInstagramApiJson(
    json: JSONObject,
    outOptions: MutableList<DownloadOption>,
  ): InstagramMeta {
    val media =
      json.optJSONObject("graphql")?.optJSONObject("shortcode_media")
        ?: json.optJSONArray("items")?.optJSONObject(0)
        ?: return InstagramMeta()

    var title: String? = null
    var author: String? = null
    var thumbnail: String? = null

    media.optJSONObject("owner")?.optString("username")?.takeIf { it.isNotBlank() }?.let {
      author = "@$it"
    }
    media.optJSONObject("user")?.optString("username")?.takeIf { it.isNotBlank() }?.let {
      author = "@$it"
    }

    media.optString("video_url").takeIf { it.isNotBlank() }?.let { vUrl ->
      outOptions.add(
        DownloadOption(
          id = "ig_api_vid",
          label = "ویدیوی اصلی • MP4",
          qualityLabel = "HD",
          formatExt = "mp4",
          mimeType = "video/mp4",
          kind = MediaStreamKind.VIDEO_WITH_AUDIO,
          url = vUrl,
          headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
        )
      )
    }

    media.optJSONArray("video_versions")?.let { versions ->
      for (i in 0 until versions.length()) {
        val v = versions.optJSONObject(i) ?: continue
        val url = v.optString("url").takeIf { it.isNotBlank() } ?: continue
        val h = v.optInt("height", 0).takeIf { it > 0 }
        val w = v.optInt("width", 0).takeIf { it > 0 }
        outOptions.add(
          DownloadOption(
            id = "ig_ver_$i",
            label = "${h?.let { "${it}p" } ?: "HD"} • MP4",
            qualityLabel = h?.let { "${it}p" } ?: "HD",
            formatExt = "mp4",
            mimeType = "video/mp4",
            kind = MediaStreamKind.VIDEO_WITH_AUDIO,
            url = url,
            width = w,
            height = h,
            headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
          )
        )
      }
    }

    media.optString("display_url").takeIf { it.isNotBlank() }?.let { imgUrl ->
      thumbnail = imgUrl
      if (outOptions.isEmpty()) {
        outOptions.add(
          DownloadOption(
            id = "ig_api_img",
            label = "تصویر اصلی • JPG",
            qualityLabel = "HD",
            formatExt = "jpg",
            mimeType = "image/jpeg",
            kind = MediaStreamKind.IMAGE,
            url = imgUrl,
            headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
          )
        )
      }
    }

    media.optJSONObject("caption")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
      title = it.take(140)
    }

    return InstagramMeta(title = title, author = author, thumbnail = thumbnail)
  }

  private fun fetchHtml(url: String, userAgent: String): String? {
    val req =
      Request.Builder()
        .url(url)
        .header("User-Agent", userAgent)
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        .header("Accept-Language", "en-US,en;q=0.9")
        .get()
        .build()

    return runCatching {
        client.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) return null
          resp.body?.string()
        }
      }
      .getOrNull()
  }

  private fun fetchJsonWithHeaders(url: String): JSONObject? {
    val req =
      Request.Builder()
        .url(url)
        .header("User-Agent", DESKTOP_USER_AGENT)
        .header("Accept", "application/json")
        .get()
        .build()
    return runCatching {
        client.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) return null
          val body = resp.body?.string() ?: return null
          JSONObject(body)
        }
      }
      .getOrNull()
  }

  private fun fetchContentLength(url: String, headers: Map<String, String>): Long? {
    val builder = Request.Builder().url(url).head()
    headers.forEach { (k, v) -> builder.header(k, v) }
    return runCatching {
        client.newCall(builder.build()).execute().use { resp ->
          resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0 }
        }
      }
      .getOrNull()
  }

  private fun deduplicateAndSortOptions(options: List<DownloadOption>): List<DownloadOption> {
    val uniqueByKey = linkedMapOf<String, DownloadOption>()
    for (opt in options) {
      val key = "${opt.kind}_${opt.qualityLabel}_${opt.formatExt}"
      if (!uniqueByKey.containsKey(key)) {
        uniqueByKey[key] = opt
      }
    }
    return uniqueByKey.values.sortedWith(
      compareBy<DownloadOption>(
          {
            when (it.kind) {
              MediaStreamKind.VIDEO_WITH_AUDIO -> 0
              MediaStreamKind.VIDEO_ONLY -> 1
              MediaStreamKind.AUDIO_ONLY -> 2
              MediaStreamKind.IMAGE -> 3
            }
          },
          { -(it.height ?: 0) },
          { -(it.bitrateKbps ?: 0) },
        )
    )
  }

  private fun deduplicateInstagramOptions(options: List<DownloadOption>): List<DownloadOption> {
    val seenUrls = hashSetOf<String>()
    val result = mutableListOf<DownloadOption>()
    for (opt in options) {
      if (seenUrls.add(opt.url)) {
        result.add(opt)
      }
    }
    return result
  }

  private fun extractMetaContent(html: String, property: String): String? {
    val p1 =
      Regex(
        """<meta[^>]+(?:property|name)=["']$property["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE,
      )
    val p2 =
      Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']$property["']""",
        RegexOption.IGNORE_CASE,
      )
    val raw = p1.find(html)?.groupValues?.getOrNull(1) ?: p2.find(html)?.groupValues?.getOrNull(1)
    return raw?.let { decodeHtmlEntities(it) }
  }

  private fun unescapeJsonUrl(raw: String): String {
    return raw
      .replace("\\u0026", "&")
      .replace("\\u002F", "/")
      .replace("\\/", "/")
      .replace("&amp;", "&")
  }

  private fun decodeHtmlEntities(text: String): String {
    return text
      .replace("&amp;", "&")
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
      .replace("&#x27;", "'")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&#064;", "@")
      .let { str ->
        runCatching { URLDecoder.decode(str, "UTF-8") }.getOrDefault(str)
      }
  }

  private fun extractBalancedJson(source: String, startIndex: Int): String? {
    if (startIndex >= source.length || source[startIndex] != '{') return null
    var depth = 0
    var inString = false
    var escape = false
    for (i in startIndex until source.length) {
      val c = source[i]
      if (escape) {
        escape = false
        continue
      }
      if (c == '\\' && inString) {
        escape = true
        continue
      }
      if (c == '"') {
        inString = !inString
        continue
      }
      if (!inString) {
        if (c == '{') depth++
        else if (c == '}') {
          depth--
          if (depth == 0) {
            return source.substring(startIndex, i + 1)
          }
        }
      }
    }
    return null
  }

  private data class InnerTubeProfile(
    val clientName: String,
    val clientVersion: String,
    val userAgent: String,
    val clientId: String,
    val osName: String,
    val osVersion: String,
  )

  private companion object {
    const val DESKTOP_USER_AGENT =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    const val MOBILE_USER_AGENT =
      "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
  }
}
