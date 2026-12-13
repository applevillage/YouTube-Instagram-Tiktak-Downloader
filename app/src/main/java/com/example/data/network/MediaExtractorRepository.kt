package com.example.data.network

import com.example.domain.model.DownloadOption
import com.example.domain.model.ExtractedMedia
import com.example.domain.model.MediaContentType
import com.example.domain.model.MediaPlatform
import com.example.domain.model.MediaStreamKind
import com.example.domain.model.ParsedMediaUrl
import com.example.domain.parser.MediaUrlParser
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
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

    val visitorData = fetchYouTubeVisitorData(videoId)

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
          deviceMake = "Oculus",
          deviceModel = "Quest 3",
          androidSdkVersion = 32,
        ),
        InnerTubeProfile(
          clientName = "IOS",
          clientVersion = "20.10.4",
          userAgent =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
          clientId = "5",
          osName = "iPhone",
          osVersion = "18.3.2.22D82",
          deviceMake = "Apple",
          deviceModel = "iPhone16,2",
          androidSdkVersion = null,
        ),
        InnerTubeProfile(
          clientName = "ANDROID",
          clientVersion = "20.10.38",
          userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 15) gzip",
          clientId = "3",
          osName = "Android",
          osVersion = "15",
          deviceMake = "Google",
          deviceModel = "Pixel 8",
          androidSdkVersion = 35,
        ),
      )

    for (profile in clientProfiles) {
      val playerJson = fetchInnerTubePlayer(videoId, profile, visitorData) ?: continue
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
    val encoded = java.net.URLEncoder.encode(normalizedUrl, "UTF-8")
    val url = "https://www.youtube.com/oembed?url=$encoded&format=json"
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

  private fun fetchYouTubeVisitorData(videoId: String): String? {
    val html = fetchHtml("https://www.youtube.com/embed/$videoId", DESKTOP_USER_AGENT) ?: return null
    return Regex(""""visitorData"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1)
  }

  private fun fetchInnerTubePlayer(
    videoId: String,
    profile: InnerTubeProfile,
    visitorData: String?,
  ): JSONObject? {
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
                put("deviceMake", profile.deviceMake)
                put("deviceModel", profile.deviceModel)
                profile.androidSdkVersion?.let { put("androidSdkVersion", it) }
                put("osName", profile.osName)
                put("osVersion", profile.osVersion)
                put("hl", "en")
                put("gl", "US")
                if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
              },
            )
          },
        )
        put("videoId", videoId)
        put("contentCheckOk", true)
        put("racyCheckOk", true)
      }

    val reqBuilder =
      Request.Builder()
        .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
        .header("User-Agent", profile.userAgent)
        .header("X-YouTube-Client-Name", profile.clientId)
        .header("X-YouTube-Client-Version", profile.clientVersion)
        .header("Origin", "https://www.youtube.com")
    if (!visitorData.isNullOrBlank()) {
      reqBuilder.header("X-Goog-Visitor-Id", visitorData)
    }
    val req =
      reqBuilder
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
    val resolvedParsed =
      if (parsed.normalizedUrl.contains("/share/")) {
        resolveInstagramShareLink(parsed) ?: parsed
      } else {
        parsed
      }

    val shortcode = resolvedParsed.mediaId.substringBefore("/")
    var title: String? = null
    var author: String? = null
    var thumbnail: String? = null
    var durationSeconds: Long? = null
    val options = mutableListOf<DownloadOption>()

    // Strategy 1: Instagram embed/captioned with crawler/bot User-Agents.
    // Standard browser Chrome UAs receive an empty JS-only React SPA shell,
    // whereas crawler UAs receive full SSR HTML with decoded contextJSON (gql_data).
    if (resolvedParsed.contentType != MediaContentType.STORY) {
      val embedPaths =
        buildList {
          add("https://www.instagram.com/p/$shortcode/embed/captioned/")
          if (resolvedParsed.contentType == MediaContentType.REEL) {
            add("https://www.instagram.com/reel/$shortcode/embed/captioned/")
          }
        }
      val crawlerAgents = listOf(FACEBOOK_CRAWLER_UA, WHATSAPP_UA, CURL_UA)

      outer@ for (embedUrl in embedPaths) {
        for (ua in crawlerAgents) {
          val embedHtml = fetchHtml(embedUrl, ua) ?: continue
          val meta = parseInstagramEmbedHtml(embedHtml, options)
          if (title.isNullOrBlank() && meta.title != null) title = meta.title
          if (author.isNullOrBlank() && meta.author != null) author = meta.author
          if (thumbnail.isNullOrBlank() && meta.thumbnail != null) thumbnail = meta.thumbnail
          if (durationSeconds == null && meta.durationSeconds != null) {
            durationSeconds = meta.durationSeconds
          }
          if (options.isNotEmpty()) break@outer
        }
      }
    }

    // Strategy 2: OpenGraph / inline JSON on main post URL with crawler UAs & mobile UA
    if (options.isEmpty()) {
      val pageUrls =
        listOf(
            resolvedParsed.normalizedUrl,
            "https://www.instagram.com/p/$shortcode/",
          )
          .distinct()
      val pageAgents = listOf(FACEBOOK_CRAWLER_UA, WHATSAPP_UA, MOBILE_USER_AGENT)

      outerPage@ for (pageUrl in pageUrls) {
        for (ua in pageAgents) {
          val pageHtml = fetchHtml(pageUrl, ua) ?: continue
          val meta = parseInstagramPageHtml(pageHtml, options)
          if (title.isNullOrBlank() && meta.title != null) title = meta.title
          if (author.isNullOrBlank() && meta.author != null) author = meta.author
          if (thumbnail.isNullOrBlank() && meta.thumbnail != null) thumbnail = meta.thumbnail
          if (durationSeconds == null && meta.durationSeconds != null) {
            durationSeconds = meta.durationSeconds
          }
          if (options.isNotEmpty()) break@outerPage
        }
      }
    }

    // Strategy 3: Web session cookies + LSD + X-IG-App-ID GraphQL / __a=1&__d=dis
    if (options.isEmpty() && resolvedParsed.contentType != MediaContentType.STORY) {
      val meta = fetchInstagramViaWebGraphQl(shortcode, options)
      if (title.isNullOrBlank() && meta.title != null) title = meta.title
      if (author.isNullOrBlank() && meta.author != null) author = meta.author
      if (thumbnail.isNullOrBlank() && meta.thumbnail != null) thumbnail = meta.thumbnail
      if (durationSeconds == null && meta.durationSeconds != null) {
        durationSeconds = meta.durationSeconds
      }
    }

    val deduped = deduplicateInstagramOptions(options)

    if (deduped.isEmpty()) {
      return ExtractionResult.Error(
        message =
          "این محتوای اینستاگرام خصوصی است یا دسترسی عمومی به آن محدود شده است. لطفاً از عمومی بودن پیج مطمئن شوید و دوباره تلاش کنید.",
        normalizedUrl = resolvedParsed.normalizedUrl,
      )
    }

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
          resolvedParsed.contentType == MediaContentType.POST -> MediaContentType.CAROUSEL
        else -> resolvedParsed.contentType
      }

    return ExtractionResult.Success(
      ExtractedMedia(
        originalUrl = parsed.rawUrl,
        normalizedUrl = resolvedParsed.normalizedUrl,
        platform = MediaPlatform.INSTAGRAM,
        contentType = resolvedType,
        title = title?.takeIf { it.isNotBlank() } ?: "پست اینستاگرام ($shortcode)",
        author = author?.takeIf { it.isNotBlank() } ?: "@instagram",
        thumbnailUrl = thumbnail ?: enriched.firstOrNull { it.kind == MediaStreamKind.IMAGE }?.url,
        durationSeconds = durationSeconds,
        options = enriched,
      )
    )
  }

  private fun resolveInstagramShareLink(parsed: ParsedMediaUrl): ParsedMediaUrl? {
    val req =
      Request.Builder()
        .url(parsed.normalizedUrl)
        .header("User-Agent", FACEBOOK_CRAWLER_UA)
        .get()
        .build()
    return runCatching {
        client.newCall(req).execute().use { resp ->
          val finalUrl = resp.request.url.toString()
          if (finalUrl != parsed.normalizedUrl) {
            MediaUrlParser.parseUrl(finalUrl)
          } else {
            null
          }
        }
      }
      .getOrNull()
  }

  private data class InstagramMeta(
    val title: String? = null,
    val author: String? = null,
    val thumbnail: String? = null,
    val durationSeconds: Long? = null,
  )

  private fun parseInstagramEmbedHtml(
    html: String,
    outOptions: MutableList<DownloadOption>,
  ): InstagramMeta {
    var title: String? = null
    var author: String? = null
    var thumbnail: String? = null
    var durationSeconds: Long? = null

    Regex("""class="UsernameText"[^>]*>([^<]+)<""").find(html)?.groupValues?.getOrNull(1)?.let {
      author = "@${it.trim()}"
    }
    Regex("""class="Caption"[^>]*>.*?</a>\s*(.*?)</div>""", setOf(RegexOption.DOT_MATCHES_ALL))
      .find(html)
      ?.groupValues
      ?.getOrNull(1)
      ?.let { raw ->
        val cleaned = raw.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
        if (cleaned.isNotBlank()) title = decodeHtmlEntities(cleaned).take(140)
      }

    // Primary: Parse structured "contextJSON":"{...}" embedded by SSR embed HTML
    val contextMatch = Regex(""""contextJSON"\s*:\s*"((?:\\.|[^"\\])*)"""").find(html)
    if (contextMatch != null) {
      val decodedJsonStr =
        runCatching {
            JSONObject("""{"v":"${contextMatch.groupValues[1]}"}""").getString("v")
          }
          .getOrNull()
      val contextObj = decodedJsonStr?.let { runCatching { JSONObject(it) }.getOrNull() }
      val shortcodeMedia = contextObj?.optJSONObject("gql_data")?.optJSONObject("shortcode_media")
      if (shortcodeMedia != null) {
        val parsedMeta = parseInstagramMediaNode(shortcodeMedia, outOptions)
        if (parsedMeta.title != null) title = parsedMeta.title
        if (parsedMeta.author != null) author = parsedMeta.author
        if (parsedMeta.thumbnail != null) thumbnail = parsedMeta.thumbnail
        if (parsedMeta.durationSeconds != null) durationSeconds = parsedMeta.durationSeconds
      }
    }

    // Fallback regex scanning for BOTH unescaped and JSON-escaped quotes (\"video_url\":\"...\")
    if (outOptions.isEmpty()) {
      val escapedOrRawVideo =
        Regex("""\\?"video_url\\?"\s*:\s*\\?"((?:\\\\.|[^"\\])+)\\?"""")
      escapedOrRawVideo.findAll(html).forEachIndexed { idx, match ->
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

      Regex("""<video[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        .findAll(html)
        .forEachIndexed { idx, match ->
          val cleanUrl = decodeHtmlEntities(match.groupValues[1])
          if (cleanUrl.startsWith("http")) {
            outOptions.add(
              DownloadOption(
                id = "ig_html_vid_$idx",
                label = "ویدیوی اصلی • MP4",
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

      val escapedOrRawDisplay =
        Regex("""\\?"display_url\\?"\s*:\s*\\?"((?:\\\\.|[^"\\])+)\\?"""")
      escapedOrRawDisplay.findAll(html).forEachIndexed { idx, match ->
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
    }

    if (thumbnail == null || outOptions.isEmpty()) {
      Regex("""class="EmbeddedMediaImage"[^>]*src="([^"]+)"""")
        .find(html)
        ?.groupValues
        ?.getOrNull(1)
        ?.let { src ->
          val clean = decodeHtmlEntities(src)
          if (thumbnail == null) thumbnail = clean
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

    return InstagramMeta(
      title = title,
      author = author,
      thumbnail = thumbnail,
      durationSeconds = durationSeconds,
    )
  }

  private fun parseInstagramMediaNode(
    media: JSONObject,
    outOptions: MutableList<DownloadOption>,
  ): InstagramMeta {
    var title: String? = null
    var author: String? = null
    var thumbnail: String? = null
    var durationSeconds: Long? = null

    media.optJSONObject("owner")?.optString("username")?.takeIf { it.isNotBlank() }?.let {
      author = "@$it"
    }
    if (author == null) {
      media.optJSONObject("user")?.optString("username")?.takeIf { it.isNotBlank() }?.let {
        author = "@$it"
      }
    }

    val captionEdges = media.optJSONObject("edge_media_to_caption")?.optJSONArray("edges")
    val edgeCaption =
      captionEdges?.optJSONObject(0)?.optJSONObject("node")?.optString("text")?.takeIf {
        it.isNotBlank()
      }
    val rawCaption =
      edgeCaption
        ?: media.optJSONObject("caption")?.optString("text")?.takeIf { it.isNotBlank() }
        ?: media.optString("accessibility_caption").takeIf { it.isNotBlank() }
    if (rawCaption != null) title = rawCaption.take(140)

    media.optDouble("video_duration", 0.0).takeIf { it > 0.0 }?.let {
      durationSeconds = it.toLong().coerceAtLeast(1L)
    }

    val mainThumb =
      media.optString("display_url").takeIf { it.startsWith("http") }
        ?: media.optString("thumbnail_src").takeIf { it.startsWith("http") }
        ?: media
          .optJSONObject("image_versions2")
          ?.optJSONArray("candidates")
          ?.optJSONObject(0)
          ?.optString("url")
          ?.takeIf { it.startsWith("http") }
    if (mainThumb != null) thumbnail = mainThumb

    // Check Carousel (GraphSidecar) first
    val sidecarEdges = media.optJSONObject("edge_sidecar_to_children")?.optJSONArray("edges")
    val carouselMedia = media.optJSONArray("carousel_media")
    if (sidecarEdges != null && sidecarEdges.length() > 0) {
      for (i in 0 until sidecarEdges.length()) {
        val child = sidecarEdges.optJSONObject(i)?.optJSONObject("node") ?: continue
        val childDims = child.optJSONObject("dimensions")
        val cW = childDims?.optInt("width", 0)?.takeIf { it > 0 }
        val cH = childDims?.optInt("height", 0)?.takeIf { it > 0 }
        val childVideo = child.optString("video_url").takeIf { it.startsWith("http") }
        val childImg = child.optString("display_url").takeIf { it.startsWith("http") }
        if (childVideo != null) {
          val q = cW?.let { w -> "${minOf(w, cH ?: w)}p" } ?: "HD"
          outOptions.add(
            DownloadOption(
              id = "ig_slide_vid_$i",
              label = "ویدیوی اسلاید ${i + 1} • MP4",
              qualityLabel = q,
              formatExt = "mp4",
              mimeType = "video/mp4",
              kind = MediaStreamKind.VIDEO_WITH_AUDIO,
              url = childVideo,
              width = cW,
              height = cH,
              headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
            )
          )
        } else if (childImg != null) {
          if (thumbnail == null) thumbnail = childImg
          outOptions.add(
            DownloadOption(
              id = "ig_slide_img_$i",
              label = "تصویر اسلاید ${i + 1} • JPG",
              qualityLabel = "HD",
              formatExt = "jpg",
              mimeType = "image/jpeg",
              kind = MediaStreamKind.IMAGE,
              url = childImg,
              width = cW,
              height = cH,
              headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
            )
          )
        }
      }
    } else if (carouselMedia != null && carouselMedia.length() > 0) {
      for (i in 0 until carouselMedia.length()) {
        val child = carouselMedia.optJSONObject(i) ?: continue
        val vUrl =
          child.optJSONArray("video_versions")?.optJSONObject(0)?.optString("url")?.takeIf {
            it.startsWith("http")
          }
        val iUrl =
          child
            .optJSONObject("image_versions2")
            ?.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optString("url")
            ?.takeIf { it.startsWith("http") }
        if (vUrl != null) {
          outOptions.add(
            DownloadOption(
              id = "ig_cm_vid_$i",
              label = "ویدیوی اسلاید ${i + 1} • MP4",
              qualityLabel = "HD",
              formatExt = "mp4",
              mimeType = "video/mp4",
              kind = MediaStreamKind.VIDEO_WITH_AUDIO,
              url = vUrl,
              headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
            )
          )
        } else if (iUrl != null) {
          if (thumbnail == null) thumbnail = iUrl
          outOptions.add(
            DownloadOption(
              id = "ig_cm_img_$i",
              label = "تصویر اسلاید ${i + 1} • JPG",
              qualityLabel = "HD",
              formatExt = "jpg",
              mimeType = "image/jpeg",
              kind = MediaStreamKind.IMAGE,
              url = iUrl,
              headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
            )
          )
        }
      }
    } else {
      val dims = media.optJSONObject("dimensions")
      val width = dims?.optInt("width", 0)?.takeIf { it > 0 }
      val height = dims?.optInt("height", 0)?.takeIf { it > 0 }
      val qLabel =
        if (width != null && height != null) "${minOf(width, height)}p" else "HD"

      media.optString("video_url").takeIf { it.startsWith("http") }?.let { vUrl ->
        outOptions.add(
          DownloadOption(
            id = "ig_node_vid",
            label = "ویدیوی اصلی باکیفیت • MP4",
            qualityLabel = qLabel,
            formatExt = "mp4",
            mimeType = "video/mp4",
            kind = MediaStreamKind.VIDEO_WITH_AUDIO,
            url = vUrl,
            width = width,
            height = height,
            headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
          )
        )
      }

      media.optJSONArray("video_versions")?.let { versions ->
        for (i in 0 until versions.length()) {
          val v = versions.optJSONObject(i) ?: continue
          val url = v.optString("url").takeIf { it.startsWith("http") } ?: continue
          val h = v.optInt("height", 0).takeIf { it > 0 }
          val w = v.optInt("width", 0).takeIf { it > 0 }
          val vQ = if (w != null && h != null) "${minOf(w, h)}p" else "HD"
          outOptions.add(
            DownloadOption(
              id = "ig_ver_$i",
              label = "$vQ • ویدیوی MP4",
              qualityLabel = vQ,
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

      if (outOptions.isEmpty() && mainThumb != null) {
        outOptions.add(
          DownloadOption(
            id = "ig_node_img",
            label = "تصویر اصلی باکیفیت • JPG",
            qualityLabel = qLabel,
            formatExt = "jpg",
            mimeType = "image/jpeg",
            kind = MediaStreamKind.IMAGE,
            url = mainThumb,
            width = width,
            height = height,
            headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
          )
        )
      }
    }

    return InstagramMeta(
      title = title,
      author = author,
      thumbnail = thumbnail,
      durationSeconds = durationSeconds,
    )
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

    if (!ogVideo.isNullOrBlank() && ogVideo.startsWith("http")) {
      outOptions.add(
        DownloadOption(
          id = "ig_og_video",
          label = "ویدیوی اصلی • MP4",
          qualityLabel = "HD",
          formatExt = "mp4",
          mimeType = "video/mp4",
          kind = MediaStreamKind.VIDEO_WITH_AUDIO,
          url = ogVideo,
          headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
        )
      )
    }

    Regex("""\\?"video_url\\?"\s*:\s*\\?"((?:\\\\.|[^"\\])+)\\?"""")
      .findAll(html)
      .forEachIndexed { idx, m ->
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
              headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
            )
          )
        }
      }

    if (outOptions.isEmpty() && !ogImage.isNullOrBlank() && ogImage.startsWith("http")) {
      outOptions.add(
        DownloadOption(
          id = "ig_og_image",
          label = "تصویر پست • JPG",
          qualityLabel = "HD",
          formatExt = "jpg",
          mimeType = "image/jpeg",
          kind = MediaStreamKind.IMAGE,
          url = ogImage,
          headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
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

  private fun fetchInstagramViaWebGraphQl(
    shortcode: String,
    outOptions: MutableList<DownloadOption>,
  ): InstagramMeta {
    val cookieStore = ConcurrentHashMap<String, List<Cookie>>()
    val sessionClient =
      client
        .newBuilder()
        .cookieJar(
          object : CookieJar {
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
              cookieStore[url.host] = cookies
            }

            override fun loadForRequest(url: HttpUrl): List<Cookie> {
              return cookieStore[url.host].orEmpty()
            }
          }
        )
        .build()

    val postUrl = "https://www.instagram.com/p/$shortcode/"
    val initialReq =
      Request.Builder()
        .url(postUrl)
        .header("User-Agent", DESKTOP_USER_AGENT)
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        .header("Accept-Language", "en-US,en;q=0.9")
        .get()
        .build()

    val initialHtml =
      runCatching {
          sessionClient.newCall(initialReq).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
          }
        }
        .getOrNull()

    val lsdToken =
      initialHtml?.let { h ->
        Regex(""""LSD",\[\],\{"token":"([^"]+)"""").find(h)?.groupValues?.getOrNull(1)
          ?: Regex(""""lsd":"([^"]+)"""").find(h)?.groupValues?.getOrNull(1)
      }
    val csrfToken =
      cookieStore["www.instagram.com"]?.firstOrNull { it.name == "csrftoken" }?.value
        ?: initialHtml?.let { h ->
          Regex(""""csrf_token":"([^"]+)"""").find(h)?.groupValues?.getOrNull(1)
        }

    // Try ?__a=1&__d=dis with required X-IG-App-ID and session CSRF token
    val a1ReqBuilder =
      Request.Builder()
        .url("https://www.instagram.com/p/$shortcode/?__a=1&__d=dis")
        .header("User-Agent", DESKTOP_USER_AGENT)
        .header("Accept", "*/*")
        .header("X-IG-App-ID", IG_WEB_APP_ID)
        .header("X-Requested-With", "XMLHttpRequest")
        .header("Referer", postUrl)
    if (!csrfToken.isNullOrBlank()) a1ReqBuilder.header("X-CSRFToken", csrfToken)
    if (!lsdToken.isNullOrBlank()) a1ReqBuilder.header("X-FB-LSD", lsdToken)

    val a1Json =
      runCatching {
          sessionClient.newCall(a1ReqBuilder.get().build()).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()?.let { JSONObject(it) }
          }
        }
        .getOrNull()
    if (a1Json != null) {
      val meta = parseInstagramApiJson(a1Json, outOptions)
      if (outOptions.isNotEmpty()) return meta
    }

    // Try persistent GraphQL query endpoints
    val variablesJson =
      JSONObject().apply {
        put("shortcode", shortcode)
        put("fetch_tagged_user_count", JSONObject.NULL)
        put("hoisted_comment_id", JSONObject.NULL)
        put("hoisted_reply_id", JSONObject.NULL)
      }.toString()

    for (docId in IG_GRAPHQL_DOC_IDS) {
      val formBuilder =
        FormBody.Builder()
          .add("av", "0")
          .add("__d", "www")
          .add("__user", "0")
          .add("__a", "1")
          .add("variables", variablesJson)
          .add("doc_id", docId)
      if (!lsdToken.isNullOrBlank()) formBuilder.add("lsd", lsdToken)

      val gqlReqBuilder =
        Request.Builder()
          .url("https://www.instagram.com/graphql/query")
          .header("User-Agent", DESKTOP_USER_AGENT)
          .header("Accept", "*/*")
          .header("X-IG-App-ID", IG_WEB_APP_ID)
          .header("X-Requested-With", "XMLHttpRequest")
          .header("Origin", "https://www.instagram.com")
          .header("Referer", postUrl)
      if (!csrfToken.isNullOrBlank()) gqlReqBuilder.header("X-CSRFToken", csrfToken)
      if (!lsdToken.isNullOrBlank()) gqlReqBuilder.header("X-FB-LSD", lsdToken)

      val gqlJson =
        runCatching {
            sessionClient.newCall(gqlReqBuilder.post(formBuilder.build()).build()).execute().use { resp ->
              if (!resp.isSuccessful) null else resp.body?.string()?.let { JSONObject(it) }
            }
          }
          .getOrNull()
      if (gqlJson != null) {
        val meta = parseInstagramApiJson(gqlJson, outOptions)
        if (outOptions.isNotEmpty()) return meta
      }
    }

    return InstagramMeta()
  }

  private fun parseInstagramApiJson(
    json: JSONObject,
    outOptions: MutableList<DownloadOption>,
  ): InstagramMeta {
    val dataObj = json.optJSONObject("data")
    val media =
      dataObj?.optJSONObject("xdt_shortcode_media")
        ?: dataObj?.optJSONObject("shortcode_media")
        ?: json.optJSONObject("graphql")?.optJSONObject("shortcode_media")
        ?: json.optJSONArray("items")?.optJSONObject(0)
        ?: return InstagramMeta()
    return parseInstagramMediaNode(media, outOptions)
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
      .replace("\\\\u0026", "&")
      .replace("\\u0026", "&")
      .replace("\\\\u002F", "/")
      .replace("\\u002F", "/")
      .replace("\\\\u0025", "%")
      .replace("\\u0025", "%")
      .replace("\\\\/", "/")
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
    val deviceMake: String,
    val deviceModel: String,
    val androidSdkVersion: Int? = null,
  )

  private companion object {
    const val DESKTOP_USER_AGENT =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    const val MOBILE_USER_AGENT =
      "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    const val FACEBOOK_CRAWLER_UA =
      "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
    const val WHATSAPP_UA = "WhatsApp/2.24.10.78 A"
    const val CURL_UA = "curl/8.5.0"
    const val IG_WEB_APP_ID = "936619743392459"
    val IG_GRAPHQL_DOC_IDS =
      listOf("8845758582119845", "24368985919464652", "10015901848480474")
  }
}
