package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.UserPreferences
import com.example.ui.auth.GoogleSignInButton
import com.example.ui.components.DrUnlockStudioCard
import com.example.ui.components.StudioCard
import com.example.ui.theme.AppFontStyle

@Composable
fun SettingsScreen(
  isSignedIn: Boolean,
  userDisplayName: String,
  userEmail: String?,
  userPhotoUrl: String?,
  preferences: UserPreferences,
  onToggleAutoClipboard: (Boolean) -> Unit,
  onToggleAutoShare: (Boolean) -> Unit,
  onToggleWifiOnly: (Boolean) -> Unit,
  onSelectFontStyle: (AppFontStyle) -> Unit,
  onSignOutClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        Text(
          text = "حساب کاربری و تنظیمات",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      item {
        if (isSignedIn) {
          AccountProfileCard(
            displayName = userDisplayName,
            email = userEmail,
            photoUrl = userPhotoUrl,
            onSignOutClick = onSignOutClick,
          )
        } else {
          SignedOutAccountCard()
        }
      }

      item {
        StudioCard {
          Column(modifier = Modifier.fillMaxWidth()) {
            SettingSwitchRow(
              icon = Icons.Rounded.ContentPaste,
              iconTint = MaterialTheme.colorScheme.secondary,
              title = "تشخیص خودکار کلیپ‌بورد",
              subtitle = "هنگام ورود یا بازگشت به دکتر دانلودر، لینک کپی‌شده خودکار شناسایی شود",
              checked = preferences.autoClipboardDetect,
              testTag = "toggle_auto_clipboard",
              onCheckedChange = onToggleAutoClipboard,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            SettingSwitchRow(
              icon = Icons.Rounded.Share,
              iconTint = MaterialTheme.colorScheme.primary,
              title = "آنالیز فوری لینک اشتراک‌گذاری",
              subtitle =
                "وقتی لینک را از اینستاگرام یا یوتیوب Share می‌کنید، گزینه‌های دانلود خودکار باز شوند",
              checked = preferences.autoAnalyzeOnShare,
              testTag = "toggle_auto_share",
              onCheckedChange = onToggleAutoShare,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            SettingSwitchRow(
              icon = Icons.Rounded.Wifi,
              iconTint = MaterialTheme.colorScheme.tertiary,
              title = "دانلود فقط با Wi-Fi",
              subtitle = "جلوگیری از مصرف اینترنت همراه برای فایل‌های حجیم",
              checked = preferences.wifiOnlyDownload,
              testTag = "toggle_wifi_only",
              onCheckedChange = onToggleWifiOnly,
            )
          }
        }
      }

      item {
        FontSelectionCard(
          selectedFontStyle = preferences.fontStyle,
          onSelectFontStyle = onSelectFontStyle,
        )
      }

      item {
        StudioCard {
          Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier =
                Modifier.size(42.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "مسیر ذخیره فایل‌ها",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "پوشه Downloads / DrDownloader در حافظه دستگاه",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      item { DrUnlockStudioCard() }

      item {
        StudioCard {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
              )
              Text(
                text = "راهنمای استفاده سریع",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Text(
              text =
                "• روش اول (اشتراک‌گذاری مستقیم): در اینستاگرام، یوتیوب، آپارات، تیک‌تاک، X، پینترست یا روبیکا روی دکمه Share بزنید و «دکتر دانلودر» را انتخاب کنید. لینک فوراً تحلیل شده و لیست کیفیت‌ها نمایش داده می‌شود.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text =
                "• روش دوم (کپی و ورود): لینک ریلز، پست، ویدیو یا پین را کپی کنید و وارد «دکتر دانلودر» شوید. به محض فعال شدن صفحه، لینک کلیپ‌بورد خودکار شناسایی می‌شود.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      item { Spacer(modifier = Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun SignedOutAccountCard() {
  var authError by remember { mutableStateOf<String?>(null) }

  StudioCard(highlighted = true, modifier = Modifier.testTag("signed_out_account_card")) {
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
            Modifier.size(48.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.CloudQueue,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(26.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "ورود به حساب کاربری",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "برای ذخیره ابری سابقه دانلودها و بازیابی در دستگاه‌های دیگر وارد شوید",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (authError != null) {
        Text(
          text = authError ?: "",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      GoogleSignInButton(
        onAuthSuccess = { authError = null },
        onAuthError = { authError = it },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun AccountProfileCard(
  displayName: String,
  email: String?,
  photoUrl: String?,
  onSignOutClick: () -> Unit,
) {
  StudioCard(highlighted = true, modifier = Modifier.testTag("account_profile_card")) {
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
            Modifier.size(52.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
              model = photoUrl,
              contentDescription = displayName,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.Person,
              contentDescription = displayName,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(28.dp),
            )
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = displayName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (!email.isNullOrBlank()) {
            Text(
              text = email,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.CloudDone,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = "همگام‌سازی ابری سابقه فعال",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.secondary,
            )
          }
        }
      }

      OutlinedButton(
        onClick = onSignOutClick,
        modifier =
          Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("sign_out_button"),
        shape = MaterialTheme.shapes.medium,
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.Logout,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("خروج از حساب کاربری", color = MaterialTheme.colorScheme.error)
      }
    }
  }
}

@Composable
private fun FontSelectionCard(
  selectedFontStyle: AppFontStyle,
  onSelectFontStyle: (AppFontStyle) -> Unit,
) {
  StudioCard {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(38.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.FontDownload,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(20.dp),
          )
        }
        Column {
          Text(
            text = "فونت نرم‌افزار",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "ترکیب فونت وزیرمتن و سنس مدرن فارسی",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = selectedFontStyle == AppFontStyle.VAZIR_AND_SANS,
          onClick = { onSelectFontStyle(AppFontStyle.VAZIR_AND_SANS) },
          label = { Text("ترکیب وزیر و سنس") },
          modifier = Modifier.testTag("font_chip_combined"),
        )
        FilterChip(
          selected = selectedFontStyle == AppFontStyle.VAZIR_ONLY,
          onClick = { onSelectFontStyle(AppFontStyle.VAZIR_ONLY) },
          label = { Text("فقط وزیرمتن") },
          modifier = Modifier.testTag("font_chip_vazir"),
        )
        FilterChip(
          selected = selectedFontStyle == AppFontStyle.SANS_ONLY,
          onClick = { onSelectFontStyle(AppFontStyle.SANS_ONLY) },
          label = { Text("سنس مدرن") },
          modifier = Modifier.testTag("font_chip_sans"),
        )
      }
    }
  }
}

@Composable
private fun SettingSwitchRow(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  subtitle: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier =
        Modifier.size(40.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(iconTint.copy(alpha = 0.14f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(22.dp),
      )
    }

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}
