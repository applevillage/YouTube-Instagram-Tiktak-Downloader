package com.example.data.network

import com.example.domain.model.DownloadOption
import com.example.domain.model.ExtractedMedia
import com.example.domain.model.MediaContentType
import com.example.domain.model.MediaPlatform
import com.example.domain.model.MediaStreamKind
import com.example.domain.model.ParsedMediaUrl
import java.net.URLDecoder
import java.net.URLEncoder
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

internal object SocialExtractors {

  private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
  private const val MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

  fun extractAparat(client: OkHttpClient, parsed: ParsedMediaUrl): ExtractionResult {
    val hash = parsed.mediaId
    var title = "ویدیوی آپارات ($hash)"
    var author = "آپارات"
    var thumbnail: String? = null
    var durationSeconds: Long? = null
    val options = mutableListOf<DownloadOption>()

    // 1) Official Aparat v1 API
    val v1Json = fetchJson(client, "https://www.aparat.com/api/fa/v1/video/video/show/videohash/$hash")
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
      val fallbackLink = attrs.optString("file_link").takeIf { it.startsWith("http") }
      if (fallbackLink != null && options.none { it.url == fallbackLink }) {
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
        val link = videoObj.optString("file_link").takeIf { it.startsWith("http") }
        if (link != null && options.none { it.url == link }) {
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

    // 3) HTML page fallback
    if (options.isEmpty()) {
      val html = fetchHtml(client, parsed.normalizedUrl, DESKTOP_UA)
      if (!html.isNullOrBlank()) {
        extractMeta(html, "og:title")?.takeIf { it.isNotBlank() }?.let { title = it }
        extractMeta(html, "og:image")?.takeIf { it.isNotBlank() }?.let { thumbnail = it }
        val ogVideo =
          extractMeta(html, "og:video") ?: extractMeta(html, "og:video:secure_url")
        if (!ogVideo.isNullOrBlank() && ogVideo.startsWith("http")) {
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
        Regex("""https://[^"'\s]+\.mp4[^"'\s]*""").findAll(html).take(6).forEachIndexed { idx, m ->
          val mp4Url = unescapeJsonUrl(m.value)
          if (options.none { it.url == mp4Url }) {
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

    val sorted =
      options.distinctBy { it.url }.sortedByDescending { it.height ?: 0 }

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
      val urls = item.optJSONArray("urls")
      val url =
        urls?.optString(0)?.takeIf { it.startsWith("http") }
          ?: item.optString("url").takeIf { it.startsWith("http") }
          ?: continue
      val height = Regex("""(\d{3,4})""").find(profile)?.groupValues?.getOrNull(1)?.toIntOrNull()
      out.add(
        DownloadOption(
          id = "aparat_${profile}_$i",
          label = "$profile • ویدیو با صدا",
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

  fun extractTikTok(client: OkHttpClient, parsed: ParsedMediaUrl): ExtractionResult {
    var title = "ویدیوی تیک‌تاک"
    var author = "TikTok"
    var thumbnail: String? = null
    var durationSeconds: Long? = null
    val options = mutableListOf<DownloadOption>()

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

    // Fallback: HTML page scan
    if (options.isEmpty()) {
      val html = fetchHtml(client, parsed.normalizedUrl, MOBILE_UA)
      if (!html.isNullOrBlank()) {
        extractMeta(html, "og:title")?.takeIf { it.isNotBlank() }?.let { title = it }
        extractMeta(html, "og:image")?.takeIf { it.isNotBlank() }?.let { thumbnail = it }
        extractMeta(html, "og:video")?.takeIf { it.startsWith("http") }?.let { vUrl ->
          options.add(
            DownloadOption(
              id = "tt_og_video",
              label = "ویدیوی تیک‌تاک • MP4",
              qualityLabel = "HD",
              formatExt = "mp4",
              mimeType = "video/mp4",
              kind = MediaStreamKind.VIDEO_WITH_AUDIO,
              url = vUrl,
              headers = mapOf("User-Agent" to MOBILE_UA),
            )
          )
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

    return ExtractionResult.Success(
      ExtractedMedia(
        originalUrl = parsed.rawUrl,
        normalizedUrl = parsed.normalizedUrl,
        platform = MediaPlatform.TIKTOK,
        contentType = parsed.contentType,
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

      val mediaObj = tweet.optJSONObject("media")
      val videos = mediaObj?.optJSONArray("videos")
      if (videos != null) {
        for (i in 0 until videos.length()) {
          val vid = videos.optJSONObject(i) ?: continue
          if (thumbnail.isNullOrBlank()) {
            vid.optString("thumbnail_url").takeIf { it.isNotBlank() }?.let { thumbnail = it }
          }
          vid.optDouble("duration", 0.0).takeIf { it > 0 }?.let {
            durationSeconds = it.toLong()
          }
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
                val qLabel =
                  height?.let { "${it}p" } ?: bitrate?.let { "${it}k" } ?: "MP4"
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

    // 2) VxTwitter JSON API fallback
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
        message =
          "محتوای قابل دانلودی (ویدیو یا تصویر) در این پست X یافت نشد یا پست خصوصی است.",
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

  fun extractPinterest(client: OkHttpClient, parsed: ParsedMediaUrl): ExtractionResult {
    var title = "پین پینترست"
    val author = "Pinterest"
    var thumbnail: String? = null
    val options = mutableListOf<DownloadOption>()

    val html = fetchHtml(client, parsed.normalizedUrl, DESKTOP_UA)
    if (!html.isNullOrBlank()) {
      extractMeta(html, "og:title")?.takeIf { it.isNotBlank() }?.let { title = it.take(140) }
      extractMeta(html, "og:image")?.takeIf { it.isNotBlank() }?.let { thumbnail = it }
      val ogVideo =
        extractMeta(html, "og:video") ?: extractMeta(html, "og:video:secure_url")
      if (!ogVideo.isNullOrBlank() && ogVideo.startsWith("http") && !ogVideo.endsWith(".m3u8")) {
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

      // Scan direct MP4s hosted on v.pinimg.com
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

      // Scan original high-res image on i.pinimg.com
      val origImg =
        Regex("""https://i\.pinimg\.com/originals/[^"'\s\\]+\.(?:jpg|jpeg|png|webp)""")
          .find(html)
          ?.value
          ?.let { unescapeJsonUrl(it) }
          ?: thumbnail?.takeIf { it.startsWith("http") }

      if (!origImg.isNullOrBlank()) {
        if (thumbnail.isNullOrBlank()) thumbnail = origImg
        val ext =
          when {
            origImg.endsWith(".png", ignoreCase = true) -> "png"
            origImg.endsWith(".webp", ignoreCase = true) -> "webp"
            else -> "jpg"
          }
        val mime = if (ext == "jpg") "image/jpeg" else "image/$ext"
        options.add(
          DownloadOption(
            id = "pin_orig_img",
            label = "تصویر با کیفیت اصلی • ${ext.uppercase()}",
            qualityLabel = "Original",
            formatExt = ext,
            mimeType = mime,
            kind = MediaStreamKind.IMAGE,
            url = origImg,
          )
        )
      }
    }

    if (options.isEmpty()) {
      return ExtractionResult.Error(
        message =
          "استخراج رسانه از پینترست انجام نشد. لطفاً لینک کامل پین را بررسی و مجدداً تلاش کنید.",
        normalizedUrl = parsed.normalizedUrl,
      )
    }

    return ExtractionResult.Success(
      ExtractedMedia(
        originalUrl = parsed.rawUrl,
        normalizedUrl = parsed.normalizedUrl,
        platform = MediaPlatform.PINTEREST,
        contentType = parsed.contentType,
        title = title,
        author = author,
        thumbnailUrl = thumbnail,
        options = options.distinctBy { it.url },
      )
    )
  }

  fun extractRubika(client: OkHttpClient, parsed: ParsedMediaUrl): ExtractionResult {
    val postId = parsed.mediaId
    var title = "پست روبینو ($postId)"
    var author = "روبیکا (روبینو)"
    var thumbnail: String? = null
    val options = mutableListOf<DownloadOption>()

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
            headers = mapOf("Referer" to "https://rubika.ir/", "User-Agent" to DESKTOP_UA),
          )
        )
      }

      Regex(""""(?:full_file_url|file_url|video_url)"\s*:\s*"(https?:[^"]+)"""")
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
                headers = mapOf("Referer" to "https://rubika.ir/", "User-Agent" to DESKTOP_UA),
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
                headers = mapOf("Referer" to "https://rubika.ir/", "User-Agent" to DESKTOP_UA),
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
            headers = mapOf("Referer" to "https://rubika.ir/", "User-Agent" to DESKTOP_UA),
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
          val body = resp.body?.string() ?: return null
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
      .replace("\\u0026", "&")
      .replace("\\u002F", "/")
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
