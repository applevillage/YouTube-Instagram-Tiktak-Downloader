package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlinx.coroutines.delay

@Composable
fun StudioLaunchOverlay(
  onFinished: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var revealed by remember { mutableStateOf(false) }
  var progressTarget by remember { mutableStateOf(0.06f) }
  var canTapSkip by remember { mutableStateOf(false) }
  var finishedOnce by remember { mutableStateOf(false) }

  val completeLaunch = {
    if (!finishedOnce) {
      finishedOnce = true
      onFinished()
    }
  }

  val animatedProgress by
    animateFloatAsState(
      targetValue = progressTarget,
      animationSpec = tween(durationMillis = 3300, easing = FastOutSlowInEasing),
      label = "launch_progress",
    )
  val contentAlpha by
    animateFloatAsState(
      targetValue = if (revealed) 1f else 0f,
      animationSpec = tween(durationMillis = 550),
      label = "launch_alpha",
    )
  val emblemScale by
    animateFloatAsState(
      targetValue = if (revealed) 1f else 0.84f,
      animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
      label = "emblem_scale",
    )

  val infiniteTransition = rememberInfiniteTransition(label = "radar_spin")
  val orbitAngle by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 6500, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "orbit_angle",
    )
  val pulseScale by
    infiniteTransition.animateFloat(
      initialValue = 0.94f,
      targetValue = 1.07f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "pulse_scale",
    )

  LaunchedEffect(Unit) {
    revealed = true
    delay(150L)
    progressTarget = 1f
    delay(1000L)
    canTapSkip = true
    delay(2650L)
    completeLaunch()
  }

  val coralAccent = Color(0xFFFF4766)
  val cyanAccent = Color(0xFF00D2B8)
  val deepBgTop = Color(0xFF181F31)
  val deepBgMid = Color(0xFF0D101B)
  val deepBgBottom = Color(0xFF090B14)

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(Brush.verticalGradient(listOf(deepBgTop, deepBgMid, deepBgBottom)))
        .clickable(
          enabled = canTapSkip,
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = completeLaunch,
        )
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 24.dp, vertical = 20.dp),
  ) {
    // Ambient studio aura + orbital telemetry rings behind the center emblem
    Canvas(modifier = Modifier.fillMaxSize()) {
      val center = Offset(size.width * 0.5f, size.height * 0.44f)
      val maxRadius = size.minDimension * 0.48f

      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(coralAccent.copy(alpha = 0.16f), Color.Transparent),
            center = Offset(center.x - maxRadius * 0.35f, center.y - maxRadius * 0.3f),
            radius = maxRadius * 1.15f,
          ),
        radius = maxRadius * 1.15f,
        center = center,
      )
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(cyanAccent.copy(alpha = 0.14f), Color.Transparent),
            center = Offset(center.x + maxRadius * 0.35f, center.y + maxRadius * 0.3f),
            radius = maxRadius * 1.1f,
          ),
        radius = maxRadius * 1.1f,
        center = center,
      )

      rotate(degrees = orbitAngle, pivot = center) {
        drawCircle(
          brush =
            Brush.sweepGradient(
              listOf(
                coralAccent.copy(alpha = 0.65f),
                Color.Transparent,
                cyanAccent.copy(alpha = 0.65f),
                Color.Transparent,
              ),
              center = center,
            ),
          radius = maxRadius * 0.56f,
          center = center,
          style =
            Stroke(
              width = 2.dp.toPx(),
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f),
            ),
        )
      }

      rotate(degrees = -orbitAngle * 0.6f, pivot = center) {
        drawCircle(
          color = Color.White.copy(alpha = 0.08f),
          radius = maxRadius * 0.74f,
          center = center,
          style = Stroke(width = 1.dp.toPx()),
        )
      }
    }

    // Center brand stage
    Column(
      modifier = Modifier.align(Alignment.Center).alpha(contentAlpha),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(50),
        color = cyanAccent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, cyanAccent.copy(alpha = 0.42f)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Bolt,
            contentDescription = null,
            tint = cyanAccent,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = "PRO MEDIA ENGINE",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = cyanAccent,
            letterSpacing = 0.8.sp,
          )
        }
      }

      Box(
        modifier =
          Modifier
            .size(116.dp)
            .scale(emblemScale * pulseScale)
            .clip(RoundedCornerShape(30.dp))
            .background(Color(0xFF181F31))
            .border(
              width = 1.6.dp,
              brush = Brush.linearGradient(listOf(coralAccent, cyanAccent)),
              shape = RoundedCornerShape(30.dp),
            )
            .padding(6.dp),
        contentAlignment = Alignment.Center,
      ) {
        Image(
          painter = painterResource(id = R.drawable.dr_downloader_icon_fg_1797116558654),
          contentDescription = "دکتر دانلودر",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)),
        )
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "دکتر دانلودر",
          style = MaterialTheme.typography.displaySmall,
          fontWeight = FontWeight.Bold,
          color = Color.White,
        )
        Text(
          text = "موتور هوشمند تحلیل و دانلود پرسرعت از ۷ شبکه اجتماعی",
          style = MaterialTheme.typography.bodyMedium,
          color = Color(0xFFB8C2DF),
          textAlign = TextAlign.Center,
        )
      }

      // Precision progress track
      Column(
        modifier = Modifier.fillMaxWidth(0.72f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(5.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.1f)),
        ) {
          Box(
            modifier =
              Modifier
                .fillMaxWidth(animatedProgress)
                .height(5.dp)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(coralAccent, cyanAccent))),
          )
        }
        Text(
          text = "YouTube • Instagram • Aparat • TikTok • X • Pinterest • Rubika",
          style = MaterialTheme.typography.labelSmall,
          color = Color(0xFF8390B5),
          textAlign = TextAlign.Center,
        )
      }
    }

    // Bottom Dr. Unlock Studio badge
    Surface(
      modifier = Modifier.align(Alignment.BottomCenter).alpha(contentAlpha),
      shape = RoundedCornerShape(16.dp),
      color = Color(0xFF191E33),
      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.SportsEsports,
          contentDescription = null,
          tint = coralAccent,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "استدیو بازی‌سازی دکتر انلاک  •  Dr. Unlock Studio",
          style = MaterialTheme.typography.labelMedium,
          color = Color(0xFFD5DCF0),
        )
      }
    }
  }
}
