package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.StarRate
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun ThemeToggleButton(
  isDarkTheme: Boolean,
  onToggle: () -> Unit,
  onBanner: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val containerColor by
    animateColorAsState(
      targetValue =
        when {
          onBanner && isDarkTheme -> Color(0xCC1B2138)
          onBanner -> Color(0xCC141828)
          isDarkTheme -> MaterialTheme.colorScheme.surfaceVariant
          else -> MaterialTheme.colorScheme.surface
        },
      animationSpec = tween(250),
      label = "theme_toggle_bg",
    )
  val accentColor by
    animateColorAsState(
      targetValue =
        if (isDarkTheme) Color(0xFFFFC145) else Color(0xFF4F8DFF),
      animationSpec = tween(250),
      label = "theme_toggle_accent",
    )
  val contentColor =
    if (onBanner) Color.White else MaterialTheme.colorScheme.onSurface

  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .testTag("theme_toggle_button"),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(50),
      color = containerColor,
      border =
        BorderStroke(
          1.dp,
          Brush.linearGradient(
            listOf(
              accentColor.copy(alpha = 0.7f),
              MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
            )
          ),
        ),
      tonalElevation = if (onBanner) 0.dp else 3.dp,
      modifier =
        Modifier
          .clip(RoundedCornerShape(50))
          .clickable(onClick = onToggle),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier =
            Modifier
              .size(24.dp)
              .clip(CircleShape)
              .background(accentColor.copy(alpha = 0.18f)),
          contentAlignment = Alignment.Center,
        ) {
          AnimatedContent(
            targetState = isDarkTheme,
            transitionSpec = {
              (fadeIn(tween(220)) + scaleIn(initialScale = 0.7f))
                .togetherWith(fadeOut(tween(180)) + scaleOut(targetScale = 0.7f))
            },
            label = "theme_icon_anim",
          ) { dark ->
            Icon(
              imageVector = if (dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
              contentDescription = if (dark) "تغییر به حالت روز" else "تغییر به حالت شب",
              tint = accentColor,
              modifier = Modifier.size(15.dp),
            )
          }
        }
        Text(
          text = if (isDarkTheme) "روز" else "شب",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = contentColor,
        )
      }
    }
  }
}

@Composable
fun StudioCard(
  modifier: Modifier = Modifier,
  shape: Shape = MaterialTheme.shapes.large,
  highlighted: Boolean = false,
  content: @Composable ColumnScope.() -> Unit,
) {
  val borderBrush =
    if (highlighted) {
      Brush.linearGradient(
        listOf(
          MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
          MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f),
        )
      )
    } else {
      Brush.linearGradient(
        listOf(
          MaterialTheme.colorScheme.outline.copy(alpha = 0.75f),
          MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
        )
      )
    }

  Card(
    shape = shape,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, borderBrush),
    elevation = CardDefaults.cardElevation(defaultElevation = if (highlighted) 4.dp else 2.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.verticalGradient(
              listOf(
                MaterialTheme.colorScheme.surface,
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
              )
            )
          ),
      content = content,
    )
  }
}

@Composable
fun DrUnlockStudioCard(modifier: Modifier = Modifier) {
  val context = LocalContext.current

  StudioCard(
    modifier = modifier.testTag("dr_unlock_studio_card"),
    shape = MaterialTheme.shapes.extraLarge,
    highlighted = true,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier =
            Modifier.size(46.dp)
              .background(
                brush =
                  Brush.linearGradient(
                    listOf(
                      MaterialTheme.colorScheme.primary,
                      MaterialTheme.colorScheme.secondary,
                    )
                  ),
                shape = RoundedCornerShape(14.dp),
              ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.SportsEsports,
            contentDescription = "استودیو بازی‌سازی دکتر انلاک",
            tint = Color.White,
            modifier = Modifier.size(26.dp),
          )
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "استدیو بازی‌سازی دکتر انلاک",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "Dr. Unlock Game & App Studio",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
          )
        }

        Surface(
          shape = RoundedCornerShape(50),
          color = MaterialTheme.colorScheme.primaryContainer,
        ) {
          Text(
            text = "تیم سازنده",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Text(
        text =
          "دکتر دانلودر با عشق و وسواس مهندسی در استدیو بازی‌سازی دکتر انلاک طراحی شده است؛ تیمی خلاق که در زمینه ساخت بازی‌های موبایلی، ابزارهای هوشمند و تجربه‌های روان کاربری فعالیت می‌کند تا کارهای روزمره شما سریع‌تر و لذت‌بخش‌تر شوند.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FilledTonalButton(
          onClick = { openRateApp(context) },
          modifier =
            Modifier.weight(1f).minimumInteractiveComponentSize().testTag("rate_app_button"),
          shape = MaterialTheme.shapes.medium,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        ) {
          Icon(
            imageVector = Icons.Rounded.StarRate,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("نظردهی و امتیاز", maxLines = 1)
        }

        OutlinedButton(
          onClick = { openStudioPortfolio(context) },
          modifier =
            Modifier.weight(1f).minimumInteractiveComponentSize().testTag("studio_apps_button"),
          shape = MaterialTheme.shapes.medium,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Apps,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("دیگر بازی‌ها و اپ‌ها", maxLines = 1)
        }
      }

      OutlinedButton(
        onClick = { shareAppInvite(context) },
        modifier =
          Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("invite_friends_button"),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Share,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("معرفی دکتر دانلودر به دوستان")
      }
    }
  }
}

fun shareAppInvite(context: Context) {
  val pkg = context.packageName
  val message =
    "با «دکتر دانلودر» از استدیو دکتر انلاک، هر ویدیو، ریلز و موزیکی رو از اینستاگرام، یوتیوب، آپارات، تیک‌تاک، X، پینترست و روبیکا فقط با یک کپی یا Share با بالاترین کیفیت دانلود کن!\nhttps://play.google.com/store/apps/details?id=$pkg"
  val sendIntent =
    Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, "دکتر دانلودر — دانلود خودکار از ۷ پلتفرم")
      putExtra(Intent.EXTRA_TEXT, message)
    }
  val chooser =
    Intent.createChooser(sendIntent, "معرفی دکتر دانلودر به دوستان").apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  runCatching { context.startActivity(chooser) }
}

fun openRateApp(context: Context) {
  val pkg = context.packageName
  val marketIntent =
    Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  val webIntent =
    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
      .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
  runCatching { context.startActivity(marketIntent) }
    .onFailure { runCatching { context.startActivity(webIntent) } }
}

fun openStudioPortfolio(context: Context) {
  val marketIntent =
    Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=Dr+Unlock+Studio")).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  val webIntent =
    Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://play.google.com/store/apps/developer?id=Dr+Unlock+Studio"),
      )
      .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
  runCatching { context.startActivity(marketIntent) }
    .onFailure { runCatching { context.startActivity(webIntent) } }
}
