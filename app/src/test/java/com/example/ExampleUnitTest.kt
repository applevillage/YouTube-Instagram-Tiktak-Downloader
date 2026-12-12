package com.example

import com.example.domain.model.MediaContentType
import com.example.domain.model.MediaPlatform
import com.example.domain.parser.MediaUrlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun extractsYoutubeWatchShortsAndShortLinks() {
    val watch =
      MediaUrlParser.extractFirstSupportedUrl(
        "این ویدیو رو ببین! https://www.youtube.com/watch?v=dQw4w9WgXcQ&feature=share"
      )
    assertNotNull(watch)
    assertEquals(MediaPlatform.YOUTUBE, watch?.platform)
    assertEquals(MediaContentType.VIDEO, watch?.contentType)
    assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", watch?.normalizedUrl)

    val shorts =
      MediaUrlParser.extractFirstSupportedUrl("https://youtube.com/shorts/AbCdEf12345?si=xyz")
    assertNotNull(shorts)
    assertEquals(MediaPlatform.YOUTUBE, shorts?.platform)
    assertEquals(MediaContentType.SHORTS, shorts?.contentType)
    assertEquals("https://www.youtube.com/shorts/AbCdEf12345", shorts?.normalizedUrl)

    val shortLink = MediaUrlParser.extractFirstSupportedUrl("https://youtu.be/dQw4w9WgXcQ?si=test")
    assertNotNull(shortLink)
    assertEquals("dQw4w9WgXcQ", shortLink?.mediaId)
  }

  @Test
  fun extractsInstagramReelAndPostLinks() {
    val reel =
      MediaUrlParser.extractFirstSupportedUrl(
        "Check this reel https://www.instagram.com/reel/C8xYz12AbCd/?igsh=abc123"
      )
    assertNotNull(reel)
    assertEquals(MediaPlatform.INSTAGRAM, reel?.platform)
    assertEquals(MediaContentType.REEL, reel?.contentType)
    assertEquals("https://www.instagram.com/reel/C8xYz12AbCd/", reel?.normalizedUrl)

    val post = MediaUrlParser.extractFirstSupportedUrl("https://instagram.com/p/C9AbCdEfGhI/")
    assertNotNull(post)
    assertEquals(MediaPlatform.INSTAGRAM, post?.platform)
    assertEquals(MediaContentType.POST, post?.contentType)
  }

  @Test
  fun extractsAparatLinks() {
    val aparat =
      MediaUrlParser.extractFirstSupportedUrl("تماشا کنید: https://www.aparat.com/v/xYz12Ab")
    assertNotNull(aparat)
    assertEquals(MediaPlatform.APARAT, aparat?.platform)
    assertEquals(MediaContentType.VIDEO, aparat?.contentType)
    assertEquals("https://www.aparat.com/v/xYz12Ab", aparat?.normalizedUrl)
  }

  @Test
  fun extractsTikTokLinks() {
    val full =
      MediaUrlParser.extractFirstSupportedUrl(
        "https://www.tiktok.com/@creator/video/7345678901234567890?is_from_webapp=1"
      )
    assertNotNull(full)
    assertEquals(MediaPlatform.TIKTOK, full?.platform)
    assertEquals("7345678901234567890", full?.mediaId)

    val shortUrl = MediaUrlParser.extractFirstSupportedUrl("https://vm.tiktok.com/ZM6abcXYZ/")
    assertNotNull(shortUrl)
    assertEquals(MediaPlatform.TIKTOK, shortUrl?.platform)
    assertEquals("ZM6abcXYZ", shortUrl?.mediaId)
  }

  @Test
  fun extractsTwitterXLinks() {
    val xPost =
      MediaUrlParser.extractFirstSupportedUrl("https://x.com/dr_unlock/status/1823456789012345678?s=20")
    assertNotNull(xPost)
    assertEquals(MediaPlatform.TWITTER_X, xPost?.platform)
    assertEquals(MediaContentType.POST, xPost?.contentType)
    assertEquals("1823456789012345678", xPost?.mediaId)
  }

  @Test
  fun extractsPinterestLinks() {
    val pin = MediaUrlParser.extractFirstSupportedUrl("https://www.pinterest.com/pin/123456789012345/")
    assertNotNull(pin)
    assertEquals(MediaPlatform.PINTEREST, pin?.platform)
    assertEquals(MediaContentType.PIN, pin?.contentType)
    assertEquals("123456789012345", pin?.mediaId)

    val shortPin = MediaUrlParser.extractFirstSupportedUrl("https://pin.it/abcDEF12")
    assertNotNull(shortPin)
    assertEquals(MediaPlatform.PINTEREST, shortPin?.platform)
  }

  @Test
  fun extractsRubikaPostLinks() {
    val rubika =
      MediaUrlParser.extractFirstSupportedUrl("پست جالب در روبینو: https://rubika.ir/post/CVUDNefVvB")
    assertNotNull(rubika)
    assertEquals(MediaPlatform.RUBIKA, rubika?.platform)
    assertEquals(MediaContentType.POST, rubika?.contentType)
    assertEquals("CVUDNefVvB", rubika?.mediaId)
    assertEquals("https://rubika.ir/post/CVUDNefVvB", rubika?.normalizedUrl)
  }

  @Test
  fun ignoresUnsupportedUrls() {
    assertNull(MediaUrlParser.extractFirstSupportedUrl("https://example.com/video.mp4"))
    assertNull(MediaUrlParser.extractFirstSupportedUrl("سلام چطوری"))
  }
}
