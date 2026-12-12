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
  fun ignoresUnsupportedUrls() {
    assertNull(MediaUrlParser.extractFirstSupportedUrl("https://example.com/video.mp4"))
    assertNull(MediaUrlParser.extractFirstSupportedUrl("سلام چطوری"))
  }
}
