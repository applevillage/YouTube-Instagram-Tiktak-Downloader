package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.model.MediaContentType
import com.example.domain.model.MediaPlatform
import com.example.ui.theme.InstagramAccent
import com.example.ui.theme.InstagramGradientEnd
import com.example.ui.theme.YouTubeAccent

@Composable
fun PlatformBadge(
  platform: MediaPlatform,
  contentType: MediaContentType? = null,
  modifier: Modifier = Modifier,
) {
  val gradient =
    when (platform) {
      MediaPlatform.YOUTUBE ->
        Brush.horizontalGradient(listOf(YouTubeAccent, Color(0xFFD90429)))
      MediaPlatform.INSTAGRAM ->
        Brush.horizontalGradient(listOf(InstagramAccent, InstagramGradientEnd))
    }

  val platformName =
    when (platform) {
      MediaPlatform.YOUTUBE -> "یوتیوب"
      MediaPlatform.INSTAGRAM -> "اینستاگرام"
    }

  val typeSuffix =
    when (contentType) {
      MediaContentType.REEL -> " • ریلز"
      MediaContentType.SHORTS -> " • شورتس"
      MediaContentType.CAROUSEL -> " • آلبوم"
      MediaContentType.POST -> " • پست"
      MediaContentType.STORY -> " • استوری"
      MediaContentType.VIDEO -> " • ویدیو"
      null -> ""
    }

  val icon =
    when (platform) {
      MediaPlatform.YOUTUBE -> Icons.Rounded.PlayCircle
      MediaPlatform.INSTAGRAM -> Icons.Rounded.CameraAlt
    }

  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(50))
        .background(gradient)
        .padding(horizontal = 10.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = platformName,
      tint = Color.White,
      modifier = Modifier.size(14.dp),
    )
    Text(
      text = "$platformName$typeSuffix",
      style = MaterialTheme.typography.labelSmall,
      color = Color.White,
    )
  }
}
