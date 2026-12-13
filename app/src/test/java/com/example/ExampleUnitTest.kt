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

    val userReel =
      MediaUrlParser.extractFirstSupportedUrl("https://www.instagram.com/nasa/reel/CxOWiQNP2MO/")
    assertNotNull(userReel)
    assertEquals(MediaPlatform.INSTAGRAM, userReel?.platform)
    assertEquals(MediaContentType.REEL, userReel?.contentType)
    assertEquals("CxOWiQNP2MO", userReel?.mediaId)

    val shareReel =
      MediaUrlParser.extractFirstSupportedUrl("https://www.instagram.com/share/reel/BA12345xyz/")
    assertNotNull(shareReel)
    assertEquals(MediaPlatform.INSTAGRAM, shareReel?.platform)
    assertEquals(MediaContentType.REEL, shareReel?.contentType)
    assertEquals("https://www.instagram.com/share/reel/BA12345xyz/", shareReel?.normalizedUrl)
  }

  @Test
  fun extractsAparatLinks() {
    val aparat =
      MediaUrlParser.extractFirstSupportedUrl("تماشا کنید: https://www.aparat.com/v/xYz12Ab")
    assertNotNull(aparat)
    assertEquals(MediaPlatform.APARAT, aparat?.platform)
    assertEquals(MediaContentType.VIDEO, aparat?.contentType)
    assertEquals("https://www.aparat.com/v/xYz12Ab", aparat?.normalizedUrl)

    val aparatEmbed =
      MediaUrlParser.extractFirstSupportedUrl("https://www.aparat.com/video/video/embed/videohash/epld2w7/vt/frame")
    assertNotNull(aparatEmbed)
    assertEquals(MediaPlatform.APARAT, aparatEmbed?.platform)
    assertEquals("epld2w7", aparatEmbed?.mediaId)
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

    val photoPost =
      MediaUrlParser.extractFirstSupportedUrl(
        "https://www.tiktok.com/@creator/photo/7345678901234567890"
      )
    assertNotNull(photoPost)
    assertEquals(MediaPlatform.TIKTOK, photoPost?.platform)
    assertEquals(MediaContentType.CAROUSEL, photoPost?.contentType)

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

    val rubino =
      MediaUrlParser.extractFirstSupportedUrl("https://rubino.ir/post/AbCd1234Ef")
    assertNotNull(rubino)
    assertEquals(MediaPlatform.RUBIKA, rubino?.platform)
    assertEquals("AbCd1234Ef", rubino?.mediaId)

    val channelPost =
      MediaUrlParser.extractFirstSupportedUrl("https://rubika.ir/my_channel/4582")
    assertNotNull(channelPost)
    assertEquals(MediaPlatform.RUBIKA, channelPost?.platform)
    assertEquals("my_channel_4582", channelPost?.mediaId)
  }

  @Test
  fun ignoresUnsupportedUrls() {
    assertNull(MediaUrlParser.extractFirstSupportedUrl("https://example.com/video.mp4"))
    assertNull(MediaUrlParser.extractFirstSupportedUrl("سلام چطوری"))
  }
}
