package com.example.data.network

import com.example.domain.model.DownloadOption
import com.example.domain.model.ExtractedMedia
import com.example.domain.model.MediaContentType
import com.example.domain.model.MediaPlatform
import com.example.domain.model.MediaStreamKind
import com.example.domain.model.ParsedMediaUrl
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

internal object SocialExtractors {

  private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
  private const val MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

  private data class HtmlResponse(val finalUrl: String, val html: String, val cookieHeader: String)

  // =========================================================================
  // 1. APARAT (Verified live against v1 API, classic API & Next.js HTML)
  // =========================================================================
  fun extractAparat(client: OkHttpClient, parsed: ParsedMediaUrl): ExtractionResult {
    val hash = parsed.mediaId
    var title = "ویدیوی آپارات ($hash)"
    var author = "آپارات"
    var thumbnail: String? = null
    var durationSeconds: Long? = null
    val options = mutableListOf<DownloadOption>()

    // 1) Official Aparat v1 API
    val v1Json =
      fetchJson(client, "https://www.aparat.com/api/fa/v1/video/video/show/videohash/$hash")
    val attrs = v1Json?.optJSONObject("data")?.optJSONObject("attributes")
    if (attrs != null) {
      attrs.optString("title").takeIf { it.isNotBlank() }?.let { title = it }
      (attrs.optString("sender_name").takeIf { it.isNotBlank() }
          ?: attrs.optString("username").takeIf { it.isNotBlank() })
        ?.let { author = it }
      (attrs.optString("big_poster").takeIf { it.isNotBlank() }
          ?: attrs.optString("small_poster").takeIf { it.isNotBlank() })
        ?.let { thumbnail = it }
      attrs.optLong("duration", 0L).takeIf { it > 0L }?.let { durationSeconds = it }

      parseAparatFileLinks(attrs.optJSONArray("file_link_all"), options)
      if (options.isEmpty()) {
        val fallbackLink = attrs.optString("file_link").takeIf { it.startsWith("http") }
        if (fallbackLink != null) {
          options.add(
            DownloadOption(
              id = "aparat_main",
              label = "کیفیت اصلی • MP4",
              qualityLabel = "HD",
              formatExt = "mp4",
              mimeType = "video/mp4",
              kind = MediaStreamKind.VIDEO_WITH_AUDIO,
              url = fallbackLink,
              headers = mapOf("Referer" to "https://www.aparat.com/", "User-Agent" to DESKTOP_UA),
            )
          )
        }
      }
    }

    // 2) Classic Aparat API fallback
    if (options.isEmpty()) {
      val classicJson = fetchJson(client, "https://www.aparat.com/etc/api/video/videohash/$hash")
      val videoObj = classicJson?.optJSONObject("video")
      if (videoObj != null) {
        videoObj.optString("title").takeIf { it.isNotBlank() }?.let { title = it }
        (videoObj.optString("sender_name").takeIf { it.isNotBlank() }
            ?: videoObj.optString("username").takeIf { it.isNotBlank() })
          ?.let { author = it }
        (videoObj.optString("big_poster").takeIf { it.isNotBlank() }
            ?: videoObj.optString("small_poster").takeIf { it.isNotBlank() })
          ?.let { thumbnail = it }
        videoObj.optLong("duration", 0L).takeIf { it > 0L }?.let { durationSeconds = it }

        parseAparatFileLinks(videoObj.optJSONArray("file_link_all"), options)
        if (options.isEmpty()) {
          val link = videoObj.optString("file_link").takeIf { it.startsWith("http") }
          if (link != null) {
            options.add(
              DownloadOption(
                id = "aparat_classic",
                label = "ویدیو • MP4",
                qualityLabel = "720p",
                formatExt = "mp4",
                mimeType = "video/mp4",
                kind = MediaStreamKind.VIDEO_WITH_AUDIO,
                url = link,
                headers = mapOf("Referer" to "https://www.aparat.com/", "User-Agent" to DESKTOP_UA),
              )
            )
          }
        }
      }
    }

    // 3) Next.js / HTML page fallback
    if (options.isEmpty()) {
      val html = fetchHtml(client, parsed.normalizedUrl, DESKTOP_UA)
      if (!html.isNullOrBlank()) {
        extractMeta(html, "og:title")?.takeIf { it.isNotBlank() }?.let { title = it }
        extractMeta(html, "og:image")?.takeIf { it.isNotBlank() }?.let { thumbnail = it }
        val ogVideo =
          extractMeta(html, "og:video") ?: extractMeta(html, "og:video:secure_url")
        if (!ogVideo.isNullOrBlank() && ogVideo.startsWith("http") && !ogVideo.contains(".m3u8")) {
          options.add(
            DownloadOption(
              id = "aparat_og",
              label = "ویدیوی آپارات • MP4",
              qualityLabel = "HD",
              formatExt = "mp4",
              mimeType = "video/mp4",
              kind = MediaStreamKind.VIDEO_WITH_AUDIO,
              url = ogVideo,
              headers = mapOf("Referer" to "https://www.aparat.com/", "User-Agent" to DESKTOP_UA),
            )
          )
        }
        Regex("""https?:\\?/\\?/[^"'\s\\]+\.mp4[^"'\s\\]*""").findAll(html).take(8).forEachIndexed {
          idx,
          m ->
          val mp4Url = unescapeJsonUrl(m.value)
          if (mp4Url.startsWith("http") && options.none { it.url == mp4Url }) {
            val qMatch = Regex("""(\d{3,4}p)""").find(mp4Url)?.groupValues?.getOrNull(1) ?: "MP4"
            options.add(
              DownloadOption(
                id = "aparat_html_$idx",
                label = "$qMatch • ویدیو MP4",
                qualityLabel = qMatch,
                formatExt = "mp4",
                mimeType = "video/mp4",
                kind = MediaStreamKind.VIDEO_WITH_AUDIO,
                url = mp4Url,
                height = qMatch.removeSuffix("p").toIntOrNull(),
                headers = mapOf("Referer" to "https://www.aparat.com/", "User-Agent" to DESKTOP_UA),
              )
            )
          }
        }
      }
    }

    if (options.isEmpty()) {
      return ExtractionResult.Error(
        message =
          "دریافت لینک مستقیم از آپارات انجام نشد. لطفاً اتصال اینترنت یا عمومی بودن ویدیو را بررسی کنید.",
        normalizedUrl = parsed.normalizedUrl,
      )
    }

    val sorted = options.distinctBy { it.url }.sortedByDescending { it.height ?: 0 }

    return ExtractionResult.Success(
      ExtractedMedia(
        originalUrl = parsed.rawUrl,
        normalizedUrl = parsed.normalizedUrl,
        platform = MediaPlatform.APARAT,
        contentType = parsed.contentType,
        title = title,
        author = author,
        thumbnailUrl = thumbnail,
        durationSeconds = durationSeconds,
        options = sorted,
      )
    )
  }

  private fun parseAparatFileLinks(array: JSONArray?, out: MutableList<DownloadOption>) {
    if (array == null) return
    for (i in 0 until array.length()) {
      val item = array.optJSONObject(i) ?: continue
      val profile = item.optString("profile").ifBlank { "MP4" }
      val sizeStr = item.optString("size").takeIf { it.isNotBlank() }
      val urls = item.optJSONArray("urls")
      val url =
        urls?.optString(0)?.takeIf { it.startsWith("http") }
          ?: item.optString("url").takeIf { it.startsWith("http") }
          ?: continue
      val height = Regex("""(\d{3,4})""").find(profile)?.groupValues?.getOrNull(1)?.toIntOrNull()
      val label =
        if (sizeStr != null) "$profile ($sizeStr) • MP4" else "$profile • ویدیو با صدا"
      out.add(
        DownloadOption(
          id = "aparat_${profile}_$i",
          label = label,
          qualityLabel = profile,
          formatExt = "mp4",
          mimeType = "video/mp4",
          kind = MediaStreamKind.VIDEO_WITH_AUDIO,
          url = url,
          height = height,
          headers = mapOf("Referer" to "https://www.aparat.com/", "User-Agent" to DESKTOP_UA),
        )
      )
    }
  }

  // =========================================================================
  // 2. TIKTOK (TikWM API + Direct __UNIVERSAL_DATA_FOR_REHYDRATION__ + Cookie)
  // =========================================================================
  fun extractTikTok(client: OkHttpClient, parsed: ParsedMediaUrl): ExtractionResult {
    var title = "ویدیوی تیک‌تاک"
    var author = "TikTok"
    var thumbnail: String? = null
    var durationSeconds: Long? = null
    val options = mutableListOf<DownloadOption>()

    // 1) TikWM JSON API (handles shortlinks + HD no-watermark + photo slideshows)
    val encodedUrl = URLEncoder.encode(parsed.normalizedUrl, "UTF-8")
    val apiJson = fetchJson(client, "https://www.tikwm.com/api/?url=$encodedUrl&hd=1")
    if (apiJson != null && apiJson.optInt("code", -1) == 0) {
      val data = apiJson.optJSONObject("data")
      if (data != null) {
        data.optString("title").takeIf { it.isNotBlank() }?.let { title = it.take(140) }
        val authorObj = data.optJSONObject("author")
        val nick = authorObj?.optString("nickname")?.takeIf { it.isNotBlank() }
        val uniqueId = authorObj?.optString("unique_id")?.takeIf { it.isNotBlank() }
        if (nick != null || uniqueId != null) {
          author = listOfNotNull(nick, uniqueId?.let { "@$it" }).joinToString(" • ")
        }
        (data.optString("origin_cover").takeIf { it.isNotBlank() }
            ?: data.optString("cover").takeIf { it.isNotBlank() })
          ?.let { thumbnail = normalizeTikWmUrl(it) }
        data.optLong("duration", 0L).takeIf { it > 0L }?.let { durationSeconds = it }

        data.optString("hdplay").takeIf { it.isNotBlank() }?.let { raw ->
          options.add(
            DownloadOption(
              id = "tt_hd",
              label = "بدون واترمارک (HD) • MP4",
              qualityLabel = "1080p HD",
              formatExt = "mp4",
              mimeType = "video/mp4",
              kind = MediaStreamKind.VIDEO_WITH_AUDIO,
              sizeBytes = data.optLong("hd_size", 0L).takeIf { it > 0L },
              url = normalizeTikWmUrl(raw),
              height = 1080,
              headers = mapOf("User-Agent" to MOBILE_UA),
            )
          )
        }

        data.optString("play").takeIf { it.isNotBlank() }?.let { raw ->
          options.add(
            DownloadOption(
              id = "tt_sd",
              label = "بدون واترمارک (استاندارد) • MP4",
              qualityLabel = "720p",
              formatExt = "mp4",
              mimeType = "video/mp4",
              kind = MediaStreamKind.VIDEO_WITH_AUDIO,
              sizeBytes = data.optLong("size", 0L).takeIf { it > 0L },
              url = normalizeTikWmUrl(raw),
              height = 720,
              headers = mapOf("User-Agent" to MOBILE_UA),
            )
          )
        }

        data.optString("wmplay").takeIf { it.isNotBlank() }?.let { raw ->
          options.add(
            DownloadOption(
              id = "tt_wm",
              label = "نسخه اصلی تیک‌تاک • MP4",
              qualityLabel = "540p",
              formatExt = "mp4",
              mimeType = "video/mp4",
              kind = MediaStreamKind.VIDEO_WITH_AUDIO,
              sizeBytes = data.optLong("wm_size", 0L).takeIf { it > 0L },
              url = normalizeTikWmUrl(raw),
              height = 540,
              headers = mapOf("User-Agent" to MOBILE_UA),
            )
          )
        }

        val musicUrl =
          data.optString("music").takeIf { it.isNotBlank() }
            ?: data.optJSONObject("music_info")?.optString("play")?.takeIf { it.isNotBlank() }
        if (musicUrl != null) {
          options.add(
            DownloadOption(
              id = "tt_audio",
              label = "موزیک پس‌زمینه • MP3",
              qualityLabel = "MP3",
              formatExt = "mp3",
              mimeType = "audio/mpeg",
              kind = MediaStreamKind.AUDIO_ONLY,
              url = normalizeTikWmUrl(musicUrl),
              headers = mapOf("User-Agent" to MOBILE_UA),
            )
          )
        }

        val images = data.optJSONArray("images")
        if (images != null) {
          for (i in 0 until images.length()) {
            val imgUrl = images.optString(i).takeIf { it.startsWith("http") } ?: continue
            options.add(
              DownloadOption(
                id = "tt_img_$i",
                label = "اسلاید ${i + 1} • JPG",
                qualityLabel = "HD",
                formatExt = "jpg",
                mimeType = "image/jpeg",
                kind = MediaStreamKind.IMAGE,
                url = imgUrl,
              )
            )
          }
        }
      }
    }

    // 2) Direct TikTok HTML (__UNIVERSAL_DATA_FOR_REHYDRATION__) fallback with session Cookie
    if (options.isEmpty()) {
      val resp = fetchHtmlWithSession(client, parsed.normalizedUrl, DESKTOP_UA)
      if (resp != null) {
        val streamHeaders =
          buildMap {
            put("User-Agent", DESKTOP_UA)
            put("Referer", "https://www.tiktok.com/")
            if (resp.cookieHeader.isNotBlank()) put("Cookie", resp.cookieHeader)
          }
        val scriptMatch =
          Regex(
              """<script[^>]+id=["']__UNIVERSAL_DATA_FOR_REHYDRATION__["'][^>]*>(.*?)</script>""",
              setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
            )
            .find(resp.html)
        val jsonStr = scriptMatch?.groupValues?.getOrNull(1)
        val root = jsonStr?.let { runCatching { JSONObject(it) }.getOrNull() }
        val itemStruct =
          root
            ?.optJSONObject("__DEFAULT_SCOPE__")
            ?.optJSONObject("webapp.video-detail")
            ?.optJSONObject("itemInfo")
            ?.optJSONObject("itemStruct")

        if (itemStruct != null) {
          itemStruct.optString("desc").takeIf { it.isNotBlank() }?.let { title = it.take(140) }
          val authObj = itemStruct.optJSONObject("author")
          val nick = authObj?.optString("nickname")?.takeIf { it.isNotBlank() }
          val uid = authObj?.optString("uniqueId")?.takeIf { it.isNotBlank() }
          if (nick != null || uid != null) {
            author = listOfNotNull(nick, uid?.let { "@$it" }).joinToString(" • ")
          }

          val videoObj = itemStruct.optJSONObject("video")
          if (videoObj != null) {
            (videoObj.optString("originCover").takeIf { it.startsWith("http") }
                ?: videoObj.optString("cover").takeIf { it.startsWith("http") })
              ?.let { thumbnail = it }
            videoObj.optLong("duration", 0L).takeIf { it > 0L }?.let { durationSeconds = it }

            val bitrateInfo = videoObj.optJSONArray("bitrateInfo")
            if (bitrateInfo != null) {
              for (i in 0 until bitrateInfo.length()) {
                val bItem = bitrateInfo.optJSONObject(i) ?: continue
                val playAddr = bItem.optJSONObject("PlayAddr") ?: continue
                val urlList = playAddr.optJSONArray("UrlList") ?: continue
                val directUrl =
                  (0 until urlList.length())
                    .mapNotNull { idx -> urlList.optString(idx).takeIf { it.startsWith("http") } }
                    .firstOrNull() ?: continue
                val w = playAddr.optInt("Width", 0).takeIf { it > 0 }
                val h = playAddr.optInt("Height", 0).takeIf { it > 0 }
                val dataSize = playAddr.optString("DataSize").toLongOrNull()
                val bitrate = bItem.optInt("Bitrate", 0).takeIf { it > 0 }?.div(1000)
                val qLabel =
                  w?.let { widthVal -> "${minOf(widthVal, h ?: widthVal)}p" }
                    ?: bitrate?.let { "${it}kbps" }
                    ?: "HD"
                options.add(
                  DownloadOption(
                    id = "tt_rehyd_bit_$i",
                    label = "$qLabel • ویدیو MP4",
                    qualityLabel = qLabel,
                    formatExt = "mp4",
                    mimeType = "video/mp4",
                    kind = MediaStreamKind.VIDEO_WITH_AUDIO,
                    sizeBytes = dataSize,
                    url = directUrl,
                    bitrateKbps = bitrate,
                    width = w,
                    height = h,
                    headers = streamHeaders,
                  )
                )
              }
            }

            if (options.isEmpty()) {
              val playUrl =
                videoObj.optString("downloadAddr").takeIf { it.startsWith("http") }
                  ?: videoObj.optString("playAddr").takeIf { it.startsWith("http") }
              if (playUrl != null) {
                val w = videoObj.optInt("width", 0).takeIf { it > 0 }
                val h = videoObj.optInt("height", 0).takeIf { it > 0 }
                val qLabel = w?.let { "${minOf(it, h ?: it)}p" } ?: "HD"
                options.add(
                  DownloadOption(
                    id = "tt_rehyd_main",
                    label = "ویدیوی تیک‌تاک • MP4",
                    qualityLabel = qLabel,
                    formatExt = "mp4",
                    mimeType = "video/mp4",
                    kind = MediaStreamKind.VIDEO_WITH_AUDIO,
                    url = playUrl,
                    width = w,
                    height = h,
                    headers = streamHeaders,
                  )
                )
              }
            }
          }

          val imagePost = itemStruct.optJSONObject("imagePost")?.optJSONArray("images")
          if (imagePost != null) {
            for (i in 0 until imagePost.length()) {
              val imgUrl =
                imagePost
                  .optJSONObject(i)
                  ?.optJSONObject("imageURL")
                  ?.optJSONArray("urlList")
                  ?.optString(0)
                  ?.takeIf { it.startsWith("http") } ?: continue
              if (thumbnail.isNullOrBlank()) thumbnail = imgUrl
              options.add(
                DownloadOption(
                  id = "tt_rehyd_img_$i",
                  label = "اسلاید ${i + 1} • JPG",
                  qualityLabel = "HD",
                  formatExt = "jpg",
                  mimeType = "image/jpeg",
                  kind = MediaStreamKind.IMAGE,
                  url = imgUrl,
                  headers = streamHeaders,
                )
              )
            }
          }

          val musicPlay = itemStruct.optJSONObject("music")?.optString("playUrl")
          if (!musicPlay.isNullOrBlank() && musicPlay.startsWith("http")) {
            options.add(
              DownloadOption(
                id = "tt_rehyd_music",
                label = "موزیک پس‌زمینه • MP3",
                qualityLabel = "MP3",
                formatExt = "mp3",
                mimeType = "audio/mpeg",
                kind = MediaStreamKind.AUDIO_ONLY,
                url = musicPlay,
                headers = streamHeaders,
              )
            )
          }
        }
      }
    }

    if (options.isEmpty()) {
      return ExtractionResult.Error(
        message =
          "استخراج لینک تیک‌تاک انجام نشد. مطمئن شوید ویدیو عمومی است و دوباره تلاش کنید.",
        normalizedUrl = parsed.normalizedUrl,
      )
    }

    val resolvedType =
      if (options.any { it.kind == MediaStreamKind.IMAGE } &&
          options.none { it.kind == MediaStreamKind.VIDEO_WITH_AUDIO }
      ) {
        MediaContentType.CAROUSEL
      } else {
        parsed.contentType
      }

    return ExtractionResult.Success(
      ExtractedMedia(
        originalUrl = parsed.rawUrl,
        normalizedUrl = parsed.normalizedUrl,
        platform = MediaPlatform.TIKTOK,
        contentType = resolvedType,
        title = title,
        author = author,
        thumbnailUrl = thumbnail,
        durationSeconds = durationSeconds,
        options = options.distinctBy { it.url },
      )
    )
  }

  private fun normalizeTikWmUrl(url: String): String {
    return if (url.startsWith("/")) "https://www.tikwm.com$url" else url
  }

  // =========================================================================
  // 3. X / TWITTER (FxTwitter + X Official Syndication API + VxTwitter)
  // =========================================================================
  fun extractTwitterX(client: OkHttpClient, parsed: ParsedMediaUrl): ExtractionResult {
    val tweetId = parsed.mediaId
    var title = "پست X ($tweetId)"
    var author = "X (Twitter)"
    var thumbnail: String? = null
    var durationSeconds: Long? = null
    val options = mutableListOf<DownloadOption>()

    // 1) FxTwitter public JSON API
    val fxJson = fetchJson(client, "https://api.fxtwitter.com/status/$tweetId")
    val tweet = fxJson?.optJSONObject("tweet")
    if (tweet != null) {
      tweet.optString("text").takeIf { it.isNotBlank() }?.let { title = it.take(140) }
      val authorObj = tweet.optJSONObject("author")
      val name = authorObj?.optString("name")?.takeIf { it.isNotBlank() }
      val screenName = authorObj?.optString("screen_name")?.takeIf { it.isNotBlank() }
      if (name != null || screenName != null) {
        author = listOfNotNull(name, screenName?.let { "@$it" }).joinToString(" • ")
      }

      val mediaObj = tweet.optJSONObject("media") ?: tweet.optJSONObject("quote")?.optJSONObject("media")
      val videos = mediaObj?.optJSONArray("videos")
      if (videos != null) {
        for (i in 0 until videos.length()) {
          val vid = videos.optJSONObject(i) ?: continue
          if (thumbnail.isNullOrBlank()) {
            vid.optString("thumbnail_url").takeIf { it.isNotBlank() }?.let { thumbnail = it }
          }
          vid.optDouble("duration", 0.0).takeIf { it > 0 }?.let { durationSeconds = it.toLong() }
          val variants = vid.optJSONArray("variants")
          if (variants != null && variants.length() > 0) {
            for (vIdx in 0 until variants.length()) {
              val v = variants.optJSONObject(vIdx) ?: continue
              val cType = v.optString("content_type")
              val vUrl = v.optString("url")
              if (cType == "video/mp4" && vUrl.startsWith("http")) {
                val resMatch = Regex("""/(\d+)x(\d+)/""").find(vUrl)
                val width = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                val height = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
                val bitrate = v.optInt("bitrate", 0).takeIf { it > 0 }?.div(1000)
                val qLabel = height?.let { "${it}p" } ?: bitrate?.let { "${it}k" } ?: "MP4"
                options.add(
                  DownloadOption(
                    id = "x_vid_${i}_$vIdx",
                    label = "$qLabel • ویدیو MP4",
                    qualityLabel = qLabel,
                    formatExt = "mp4",
                    mimeType = "video/mp4",
                    kind = MediaStreamKind.VIDEO_WITH_AUDIO,
                    url = vUrl,
                    bitrateKbps = bitrate,
                    width = width,
                    height = height,
                  )
                )
              }
            }
          } else {
            val directUrl = vid.optString("url").takeIf { it.startsWith("http") }
            if (directUrl != null) {
              val h = vid.optInt("height", 0).takeIf { it > 0 }
              options.add(
                DownloadOption(
                  id = "x_vid_direct_$i",
                  label = "${h?.let { "${it}p" } ?: "HD"} • ویدیو MP4",
                  qualityLabel = h?.let { "${it}p" } ?: "HD",
                  formatExt = "mp4",
                  mimeType = "video/mp4",
                  kind = MediaStreamKind.VIDEO_WITH_AUDIO,
                  url = directUrl,
                  height = h,
                )
              )
            }
          }
        }
      }

      val photos = mediaObj?.optJSONArray("photos")
      if (photos != null) {
        for (i in 0 until photos.length()) {
          val p = photos.optJSONObject(i) ?: continue
          val pUrl = p.optString("url").takeIf { it.startsWith("http") } ?: continue
          if (thumbnail.isNullOrBlank()) thumbnail = pUrl
          options.add(
            DownloadOption(
              id = "x_photo_$i",
              label = "تصویر ${i + 1} • کیفیت اصلی",
              qualityLabel = "HD",
              formatExt = "jpg",
              mimeType = "image/jpeg",
              kind = MediaStreamKind.IMAGE,
              url = pUrl,
              width = p.optInt("width", 0).takeIf { it > 0 },
              height = p.optInt("height", 0).takeIf { it > 0 },
            )
          )
        }
      }
    }

    // 2) Official Twitter/X Syndication API fallback (cdn.syndication.twimg.com)
    if (options.isEmpty()) {
      val synJson =
        fetchJson(client, "https://cdn.syndication.twimg.com/tweet-result?id=$tweetId&token=x")
      if (synJson != null) {
        synJson.optString("text").takeIf { it.isNotBlank() }?.let { title = it.take(140) }
        val userObj = synJson.optJSONObject("user")
        val uName = userObj?.optString("name")?.takeIf { it.isNotBlank() }
        val screen = userObj?.optString("screen_name")?.takeIf { it.isNotBlank() }
        if (uName != null || screen != null) {
          author = listOfNotNull(uName, screen?.let { "@$it" }).joinToString(" • ")
        }
        val mediaDetails =
          synJson.optJSONArray("mediaDetails")
            ?: synJson.optJSONObject("quoted_tweet")?.optJSONArray("mediaDetails")
        if (mediaDetails != null) {
          for (i in 0 until mediaDetails.length()) {
            val item = mediaDetails.optJSONObject(i) ?: continue
            val mType = item.optString("type")
            val mediaHttps = item.optString("media_url_https").takeIf { it.startsWith("http") }
            if (thumbnail.isNullOrBlank() && mediaHttps != null) thumbnail = mediaHttps

            if (mType == "video" || mType == "animated_gif") {
              val videoInfo = item.optJSONObject("video_info")
              videoInfo?.optLong("duration_millis", 0L)?.takeIf { it > 0L }?.let {
                durationSeconds = (it / 1000L).coerceAtLeast(1L)
              }
              val variants = videoInfo?.optJSONArray("variants")
              if (variants != null) {
                for (vIdx in 0 until variants.length()) {
                  val v = variants.optJSONObject(vIdx) ?: continue
                  val cType = v.optString("content_type")
                  val vUrl = v.optString("url")
                  if (cType == "video/mp4" && vUrl.startsWith("http")) {
                    val resMatch = Regex("""/(\d+)x(\d+)/""").find(vUrl)
                    val width = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                    val height = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
                    val bitrate = v.optInt("bitrate", 0).takeIf { it > 0 }?.div(1000)
                    val qLabel = height?.let { "${it}p" } ?: bitrate?.let { "${it}k" } ?: "MP4"
                    options.add(
                      DownloadOption(
                        id = "syn_vid_${i}_$vIdx",
                        label = "$qLabel • ویدیو MP4",
                        qualityLabel = qLabel,
                        formatExt = "mp4",
                        mimeType = "video/mp4",
                        kind = MediaStreamKind.VIDEO_WITH_AUDIO,
                        url = vUrl,
                        bitrateKbps = bitrate,
                        width = width,
                        height = height,
                      )
                    )
                  }
                }
              }
            } else if (mediaHttps != null) {
              options.add(
                DownloadOption(
                  id = "syn_img_$i",
                  label = "تصویر ${i + 1} • JPG",
                  qualityLabel = "HD",
                  formatExt = "jpg",
                  mimeType = "image/jpeg",
                  kind = MediaStreamKind.IMAGE,
                  url = mediaHttps,
                )
              )
            }
          }
        }
      }
    }

    // 3) VxTwitter JSON API fallback
    if (options.isEmpty()) {
      val vxJson = fetchJson(client, "https://api.vxtwitter.com/Twitter/status/$tweetId")
      if (vxJson != null) {
        vxJson.optString("text").takeIf { it.isNotBlank() }?.let { title = it.take(140) }
        val uName = vxJson.optString("user_name").takeIf { it.isNotBlank() }
        val screen = vxJson.optString("user_screen_name").takeIf { it.isNotBlank() }
        if (uName != null || screen != null) {
          author = listOfNotNull(uName, screen?.let { "@$it" }).joinToString(" • ")
        }
        val mediaExt = vxJson.optJSONArray("media_extended")
        if (mediaExt != null) {
          for (i in 0 until mediaExt.length()) {
            val item = mediaExt.optJSONObject(i) ?: continue
            val mUrl = item.optString("url").takeIf { it.startsWith("http") } ?: continue
            val mType = item.optString("type")
            val thumb = item.optString("thumbnail_url").takeIf { it.isNotBlank() }
            if (thumbnail.isNullOrBlank()) thumbnail = thumb ?: mUrl
            if (mType == "video" || mType == "gif") {
              options.add(
                DownloadOption(
                  id = "vx_vid_$i",
                  label = if (mType == "gif") "گیف/ویدیو • MP4" else "ویدیوی X • MP4",
                  qualityLabel = "HD",
                  formatExt = "mp4",
                  mimeType = "video/mp4",
                  kind = MediaStreamKind.VIDEO_WITH_AUDIO,
                  url = mUrl,
                )
              )
            } else {
              options.add(
                DownloadOption(
                  id = "vx_img_$i",
                  label = "تصویر ${i + 1} • JPG",
                  qualityLabel = "HD",
                  formatExt = "jpg",
                  mimeType = "image/jpeg",
                  kind = MediaStreamKind.IMAGE,
                  url = mUrl,
                )
              )
            }
          }
        }
      }
    }

    if (options.isEmpty()) {
      return ExtractionResult.Error(
        message = "محتوای قابل دانلودی (ویدیو یا تصویر) در این پست X یافت نشد یا پست خصوصی است.",
        normalizedUrl = parsed.normalizedUrl,
      )
    }

    val sorted =
      options
        .distinctBy { it.url }
        .sortedWith(
          compareBy<DownloadOption>(
            { if (it.kind == MediaStreamKind.VIDEO_WITH_AUDIO) 0 else 1 },
            { -(it.height ?: 0) },
            { -(it.bitrateKbps ?: 0) },
          )
        )

    return ExtractionResult.Success(
      ExtractedMedia(
        originalUrl = parsed.rawUrl,
        normalizedUrl = parsed.normalizedUrl,
        platform = MediaPlatform.TWITTER_X,
        contentType = parsed.contentType,
        title = title,
        author = author,
        thumbnailUrl = thumbnail,
        durationSeconds = durationSeconds,
        options = sorted,
      )
    )
  }

  // =========================================================================
  // 4. PINTEREST (Verified __PWS_INITIAL_PROPS__ + Video Pins + pin.it Redirects)
  // =========================================================================
  fun extractPinterest(client: OkHttpClient, parsed: ParsedMediaUrl): ExtractionResult {
    var title = "پین پینترست"
    var author = "Pinterest"
    var thumbnail: String? = null
    var durationSeconds: Long? = null
    val options = mutableListOf<DownloadOption>()

    val response = fetchHtmlWithSession(client, parsed.normalizedUrl, DESKTOP_UA)
    if (response != null) {
      val html = response.html
      val resolvedPinId =
        Regex("""/pin/(\d+)""").find(response.finalUrl)?.groupValues?.getOrNull(1) ?: parsed.mediaId

      extractMeta(html, "og:title")?.takeIf { it.isNotBlank() }?.let { title = it.take(140) }
      extractMeta(html, "og:image")?.takeIf { it.startsWith("http") }?.let { thumbnail = it }

      // 1) Primary: Structured __PWS_INITIAL_PROPS__ / __PWS_DATA__ Redux Pin Data
      // (Avoids falsely matching CSS sprite icons in HTML like .parentButton_E)
      val pwsJson = extractPinterestPinJson(html, resolvedPinId)
      if (pwsJson != null) {
        (pwsJson.optString("title").takeIf { it.isNotBlank() }
            ?: pwsJson.optString("grid_title").takeIf { it.isNotBlank() }
            ?: pwsJson.optString("description").takeIf { it.isNotBlank() })
          ?.let { title = it.take(140) }

        val pinner = pwsJson.optJSONObject("pinner") ?: pwsJson.optJSONObject("native_creator")
        (pinner?.optString("full_name")?.takeIf { it.isNotBlank() }
            ?: pinner?.optString("username")?.takeIf { it.isNotBlank() })
          ?.let { author = it }

        // Video pin formats inside videos.video_list (e.g. V_1080P, V_720P, V_480P, V_360P)
        val videoList = pwsJson.optJSONObject("videos")?.optJSONObject("video_list")
        if (videoList != null) {
          parsePinterestVideoList(videoList, options)?.let { dur -> durationSeconds = dur }
          videoList.optString("thumbnail").takeIf { it.startsWith("http") }?.let { thumbnail = it }
        }

        // Story / Idea Pin multi-page videos & images
        val storyPages = pwsJson.optJSONObject("story_pin_data")?.optJSONArray("pages")
        if (storyPages != null) {
          for (pIdx in 0 until storyPages.length()) {
            val blocks = storyPages.optJSONObject(pIdx)?.optJSONArray("blocks") ?: continue
            for (bIdx in 0 until blocks.length()) {
              val block = blocks.optJSONObject(bIdx) ?: continue
              block.optJSONObject("video")?.optJSONObject("video_list")?.let { vList ->
                parsePinterestVideoList(vList, options)
              }
              val bImg =
                block
                  .optJSONObject("image")
                  ?.optJSONObject("images")
                  ?.optJSONObject("originals")
                  ?.optString("url")
                  ?.takeIf { it.startsWith("http") }
              if (bImg != null && options.none { it.url == bImg }) {
                if (thumbnail.isNullOrBlank()) thumbnail = bImg
                options.add(
                  buildPinterestImageOption("pin_story_${pIdx}_$bIdx", bImg, "اسلاید ${pIdx + 1}")
                )
              }
            }
          }
        }

        // Exact original image from images.orig
        val imagesObj = pwsJson.optJSONObject("images")
        val origObj = imagesObj?.optJSONObject("orig") ?: imagesObj?.optJSONObject("736x")
        val origUrl = origObj?.optString("url")?.takeIf { it.startsWith("http") }
        if (origUrl != null) {
          thumbnail = origUrl
          val w = origObj.optInt("width", 0).takeIf { it > 0 }
          val h = origObj.optInt("height", 0).takeIf { it > 0 }
          if (options.none { it.url == origUrl }) {
            options.add(buildPinterestImageOption("pin_orig_img", origUrl, "تصویر با کیفیت اصلی", w, h))
          }
        }
      }

      // 2) HTML Fallback: og:video + v.pinimg.com MP4s + og:image
      val ogVideo = extractMeta(html, "og:video") ?: extractMeta(html, "og:video:secure_url")
      if (!ogVideo.isNullOrBlank() &&
          ogVideo.startsWith("http") &&
          !ogVideo.contains(".m3u8") &&
          options.none { it.url == ogVideo }
      ) {
        options.add(
          DownloadOption(
            id = "pin_og_video",
            label = "ویدیوی پینترست • MP4",
            qualityLabel = "HD",
            formatExt = "mp4",
            mimeType = "video/mp4",
            kind = MediaStreamKind.VIDEO_WITH_AUDIO,
            url = ogVideo,
          )
        )
      }

      Regex("""https://v\d*\.pinimg\.com/videos/[^"'\s\\]+\.mp4""")
        .findAll(html)
        .take(5)
        .forEachIndexed { idx, m ->
          val mp4Url = unescapeJsonUrl(m.value)
          if (options.none { it.url == mp4Url }) {
            val q = if (mp4Url.contains("720w")) "720p" else "HD"
            options.add(
              DownloadOption(
                id = "pin_mp4_$idx",
                label = "ویدیو $q • MP4",
                qualityLabel = q,
                formatExt = "mp4",
                mimeType = "video/mp4",
                kind = MediaStreamKind.VIDEO_WITH_AUDIO,
                url = mp4Url,
                height = if (q == "720p") 720 else 480,
              )
            )
          }
        }

      if (options.none { it.kind == MediaStreamKind.IMAGE }) {
        val ogImg = thumbnail?.takeIf { it.startsWith("http") }
        if (ogImg != null && options.none { it.url == ogImg }) {
          options.add(buildPinterestImageOption("pin_og_img", ogImg, "تصویر با کیفیت اصلی"))
        }
      }
    }

    if (options.isEmpty()) {
      return ExtractionResult.Error(
        message =
          "استخراج رسانه از پینترست انجام نشد. لطفاً لینک کامل پین را بررسی و مجدداً تلاش کنید.",
        normalizedUrl = parsed.normalizedUrl,
      )
    }

    val sorted =
      options
        .distinctBy { it.url }
        .sortedWith(
          compareBy<DownloadOption>(
            { if (it.kind == MediaStreamKind.VIDEO_WITH_AUDIO) 0 else 1 },
            { -(it.height ?: 0) },
          )
        )

    return ExtractionResult.Success(
      ExtractedMedia(
        originalUrl = parsed.rawUrl,
        normalizedUrl = parsed.normalizedUrl,
        platform = MediaPlatform.PINTEREST,
        contentType = parsed.contentType,
        title = title,
        author = author,
        thumbnailUrl = thumbnail,
        durationSeconds = durationSeconds,
        options = sorted,
      )
    )
  }

  private fun extractPinterestPinJson(html: String, pinId: String): JSONObject? {
    val scriptIds = listOf("__PWS_INITIAL_PROPS__", "__PWS_DATA__")
    for (scriptId in scriptIds) {
      val match =
        Regex(
            """<script[^>]+id=["']$scriptId["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
          )
          .find(html) ?: continue
      val jsonObj = runCatching { JSONObject(match.groupValues[1]) }.getOrNull() ?: continue
      val pins =
        jsonObj.optJSONObject("initialReduxState")?.optJSONObject("pins")
          ?: jsonObj.optJSONObject("props")?.optJSONObject("initialReduxState")?.optJSONObject("pins")
          ?: continue
      pins.optJSONObject(pinId)?.let { return it }
      val firstKey = pins.keys().asSequence().firstOrNull()
      if (firstKey != null) {
        pins.optJSONObject(firstKey)?.let { return it }
      }
    }
    return null
  }

  private fun parsePinterestVideoList(
    videoList: JSONObject,
    out: MutableList<DownloadOption>,
  ): Long? {
    var dur: Long? = null
    for (key in videoList.keys()) {
      val entry = videoList.optJSONObject(key) ?: continue
      val url = entry.optString("url").takeIf { it.startsWith("http") } ?: continue
      if (url.contains(".m3u8", ignoreCase = true)) continue
      if (dur == null) {
        entry.optLong("duration", 0L).takeIf { it > 0L }?.let { ms ->
          dur = (ms / 1000L).coerceAtLeast(1L)
        }
      }
      val w = entry.optInt("width", 0).takeIf { it > 0 }
      val h = entry.optInt("height", 0).takeIf { it > 0 }
      val qLabel =
        h?.let { "${it}p" }
          ?: Regex("""(\d{3,4}P)""").find(key)?.groupValues?.getOrNull(1)?.lowercase()
          ?: "HD"
      out.add(
        DownloadOption(
          id = "pin_v_$key",
          label = "ویدیو $qLabel • MP4",
          qualityLabel = qLabel,
          formatExt = "mp4",
          mimeType = "video/mp4",
          kind = MediaStreamKind.VIDEO_WITH_AUDIO,
          url = url,
          width = w,
          height = h ?: qLabel.removeSuffix("p").toIntOrNull(),
        )
      )
    }
    return dur
  }

  private fun buildPinterestImageOption(
    id: String,
    url: String,
    titlePrefix: String,
    width: Int? = null,
    height: Int? = null,
  ): DownloadOption {
    val cleanUrl = url.substringBefore("?")
    val ext =
      when {
        cleanUrl.endsWith(".png", ignoreCase = true) -> "png"
        cleanUrl.endsWith(".webp", ignoreCase = true) -> "webp"
        else -> "jpg"
      }
    val mime = if (ext == "jpg") "image/jpeg" else "image/$ext"
    return DownloadOption(
      id = id,
      label = "$titlePrefix • ${ext.uppercase()}",
      qualityLabel = "Original",
      formatExt = ext,
      mimeType = mime,
      kind = MediaStreamKind.IMAGE,
      url = url,
      width = width,
      height = height,
    )
  }

  // =========================================================================
  // 5. RUBIKA / RUBINO
  // =========================================================================
  fun extractRubika(client: OkHttpClient, parsed: ParsedMediaUrl): ExtractionResult {
    val postId = parsed.mediaId
    var title = "پست روبینو ($postId)"
    val author = "روبیکا (روبینو)"
    var thumbnail: String? = null
    val options = mutableListOf<DownloadOption>()
    val refererBase =
      if (parsed.normalizedUrl.contains("rubino.ir")) "https://rubino.ir/" else "https://rubika.ir/"
    val rubikaHeaders = mapOf("Referer" to refererBase, "User-Agent" to DESKTOP_UA)

    val html =
      fetchHtml(client, parsed.normalizedUrl, DESKTOP_UA)
        ?: fetchHtml(client, parsed.normalizedUrl, MOBILE_UA)

    if (!html.isNullOrBlank()) {
      val ogTitle = extractMeta(html, "og:title")
      val ogDesc = extractMeta(html, "og:description")
      (ogDesc?.takeIf { it.isNotBlank() } ?: ogTitle?.takeIf { it.isNotBlank() })?.let {
        title = it.take(140)
      }
      extractMeta(html, "og:image")?.takeIf { it.startsWith("http") }?.let { thumbnail = it }

      val ogVideo =
        extractMeta(html, "og:video:secure_url") ?: extractMeta(html, "og:video")
      if (!ogVideo.isNullOrBlank() && ogVideo.startsWith("http")) {
        options.add(
          DownloadOption(
            id = "rubika_og_video",
            label = "ویدیوی روبینو • MP4",
            qualityLabel = "HD",
            formatExt = "mp4",
            mimeType = "video/mp4",
            kind = MediaStreamKind.VIDEO_WITH_AUDIO,
            url = ogVideo,
            headers = rubikaHeaders,
          )
        )
      }

      Regex(""""(?:full_file_url|file_url|video_url|playback_url)"\s*:\s*"(https?:[^"]+)"""")
        .findAll(html)
        .take(5)
        .forEachIndexed { idx, match ->
          val mediaUrl = unescapeJsonUrl(match.groupValues[1])
          if (mediaUrl.startsWith("http") && options.none { it.url == mediaUrl }) {
            val isImage =
              mediaUrl.endsWith(".jpg", true) ||
                mediaUrl.endsWith(".jpeg", true) ||
                mediaUrl.endsWith(".png", true) ||
                mediaUrl.endsWith(".webp", true)
            options.add(
              DownloadOption(
                id = "rubika_json_$idx",
                label = if (isImage) "تصویر روبینو • JPG" else "ویدیوی روبینو • MP4",
                qualityLabel = "HD",
                formatExt = if (isImage) "jpg" else "mp4",
                mimeType = if (isImage) "image/jpeg" else "video/mp4",
                kind = if (isImage) MediaStreamKind.IMAGE else MediaStreamKind.VIDEO_WITH_AUDIO,
                url = mediaUrl,
                headers = rubikaHeaders,
              )
            )
          }
        }

      Regex("""https?://[^"'\s\\]+(?:iranlms|rubika|rubino)[^"'\s\\]+\.mp4[^"'\s\\]*""")
        .findAll(html)
        .take(4)
        .forEachIndexed { idx, match ->
          val mp4Url = unescapeJsonUrl(match.value)
          if (options.none { it.url == mp4Url }) {
            options.add(
              DownloadOption(
                id = "rubika_cdn_$idx",
                label = "ویدیو روبینو • MP4",
                qualityLabel = "HD",
                formatExt = "mp4",
                mimeType = "video/mp4",
                kind = MediaStreamKind.VIDEO_WITH_AUDIO,
                url = mp4Url,
                headers = rubikaHeaders,
              )
            )
          }
        }

      val thumbUrl = thumbnail
      if (options.isEmpty() && !thumbUrl.isNullOrBlank()) {
        options.add(
          DownloadOption(
            id = "rubika_og_img",
            label = "تصویر پست روبینو • JPG",
            qualityLabel = "HD",
            formatExt = "jpg",
            mimeType = "image/jpeg",
            kind = MediaStreamKind.IMAGE,
            url = thumbUrl,
            headers = rubikaHeaders,
          )
        )
      }
    }

    if (options.isEmpty()) {
      return ExtractionResult.Error(
        message =
          "روبیکا برای برخی پست‌های روبینو دسترسی وب عمومی نمی‌دهد و لینک رسانه را فقط داخل سشن رمزنگاری‌شده اپلیکیشن روبیکا ارسال می‌کند. می‌توانید صفحه پست را با دکمه «مرورگر» باز کنید.",
        normalizedUrl = parsed.normalizedUrl,
      )
    }

    return ExtractionResult.Success(
      ExtractedMedia(
        originalUrl = parsed.rawUrl,
        normalizedUrl = parsed.normalizedUrl,
        platform = MediaPlatform.RUBIKA,
        contentType = parsed.contentType,
        title = title,
        author = author,
        thumbnailUrl = thumbnail,
        options = options.distinctBy { it.url },
      )
    )
  }

  // =========================================================================
  // Shared HTTP & Parsing Helpers
  // =========================================================================
  private fun fetchHtml(client: OkHttpClient, url: String, userAgent: String): String? {
    val req =
      Request.Builder()
        .url(url)
        .header("User-Agent", userAgent)
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        .header("Accept-Language", "en-US,en;q=0.9,fa;q=0.8")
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

  private fun fetchHtmlWithSession(
    client: OkHttpClient,
    url: String,
    userAgent: String,
  ): HtmlResponse? {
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

    val req =
      Request.Builder()
        .url(url)
        .header("User-Agent", userAgent)
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        .header("Accept-Language", "en-US,en;q=0.9")
        .get()
        .build()

    return runCatching {
        sessionClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) return null
          val body = resp.body?.string() ?: return null
          val finalHost = resp.request.url.host
          val cookieHeader =
            cookieStore.values.flatten().distinctBy { it.name }.joinToString("; ") {
              "${it.name}=${it.value}"
            }
          if (cookieHeader.isNotBlank() || finalHost.isNotBlank()) {
            HtmlResponse(
              finalUrl = resp.request.url.toString(),
              html = body,
              cookieHeader = cookieHeader,
            )
          } else {
            null
          }
        }
      }
      .getOrNull()
  }

  private fun fetchJson(client: OkHttpClient, url: String): JSONObject? {
    val req =
      Request.Builder()
        .url(url)
        .header("User-Agent", DESKTOP_UA)
        .header("Accept", "application/json")
        .get()
        .build()
    return runCatching {
        client.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) return null
          val body = resp.body?.string()?.trim() ?: return null
          if (!body.startsWith("{")) return null
          JSONObject(body)
        }
      }
      .getOrNull()
  }

  private fun extractMeta(html: String, property: String): String? {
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
    return raw?.let { decodeHtml(it) }
  }

  private fun unescapeJsonUrl(raw: String): String {
    return raw
      .replace("\\\\u0026", "&")
      .replace("\\u0026", "&")
      .replace("\\\\u002F", "/")
      .replace("\\u002F", "/")
      .replace("\\\\/", "/")
      .replace("\\/", "/")
      .replace("&amp;", "&")
  }

  private fun decodeHtml(text: String): String {
    return text
      .replace("&amp;", "&")
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
      .replace("&#x27;", "'")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&#064;", "@")
      .let { str -> runCatching { URLDecoder.decode(str, "UTF-8") }.getOrDefault(str) }
  }
}
