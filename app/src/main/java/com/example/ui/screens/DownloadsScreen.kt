package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.cloud.CloudHistoryItem
import com.example.data.local.DownloadRecordEntity
import com.example.domain.model.DownloadStatus
import com.example.domain.model.MediaPlatform
import com.example.ui.CloudHistoryUiState
import com.example.ui.DownloadFilter
import com.example.ui.auth.GoogleSignInButton
import com.example.ui.components.PlatformBadge
import com.example.ui.components.StudioCard
import com.example.ui.components.ThemeToggleButton
import com.example.ui.theme.SuccessGreen
import com.example.ui.util.formatFileSize

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
  downloads: List<DownloadRecordEntity>,
  allDownloadsCount: Int,
  completedDownloadsCount: Int,
  cloudHistoryState: CloudHistoryUiState,
  selectedFilter: DownloadFilter,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onSelectFilter: (DownloadFilter) -> Unit,
  onOpenFile: (DownloadRecordEntity) -> Unit,
  onShareFile: (DownloadRecordEntity) -> Unit,
  onDeleteRecord: (DownloadRecordEntity) -> Unit,
  onClearFinished: () -> Unit,
  onReanalyzeCloudItem: (CloudHistoryItem) -> Unit,
  onDeleteCloudItem: (CloudHistoryItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by remember { mutableIntStateOf(0) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.fillMaxSize().widthIn(max = 640.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "مدیریت دانلودها و سابقه",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.weight(1f),
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (selectedTab == 0 &&
            downloads.any {
              it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.FAILED
            }
          ) {
            TextButton(
              onClick = onClearFinished,
              modifier = Modifier.testTag("clear_finished_button"),
            ) {
              Text("پاک‌سازی")
            }
          }
          ThemeToggleButton(
            isDarkTheme = isDarkTheme,
            onToggle = onToggleTheme,
          )
        }
      }

      PrimaryTabRow(
        selectedTabIndex = selectedTab,
        containerColor = MaterialTheme.colorScheme.background,
      ) {
        Tab(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          text = { Text("دانلودهای دستگاه") },
          icon = { Icon(Icons.Rounded.Smartphone, contentDescription = null) },
          modifier = Modifier.testTag("tab_device_downloads"),
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          text = { Text("سابقه ابری حساب") },
          icon = { Icon(Icons.Rounded.CloudDone, contentDescription = null) },
          modifier = Modifier.testTag("tab_cloud_history"),
        )
      }

      if (selectedTab == 0) {
        if (allDownloadsCount > 0) {
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SummaryStatPill(
              label = "کل دانلودها",
              value = "$allDownloadsCount",
              modifier = Modifier.weight(1f),
            )
            SummaryStatPill(
              label = "تکمیل شده",
              value = "$completedDownloadsCount",
              modifier = Modifier.weight(1f),
            )
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChipItem(
            label = "همه",
            selected = selectedFilter == DownloadFilter.ALL,
            tag = "filter_chip_all",
            onClick = { onSelectFilter(DownloadFilter.ALL) },
          )
          FilterChipItem(
            label = "در حال انجام",
            selected = selectedFilter == DownloadFilter.ACTIVE,
            tag = "filter_chip_active",
            onClick = { onSelectFilter(DownloadFilter.ACTIVE) },
          )
          FilterChipItem(
            label = "اینستاگرام",
            selected = selectedFilter == DownloadFilter.INSTAGRAM,
            tag = "filter_chip_instagram",
            onClick = { onSelectFilter(DownloadFilter.INSTAGRAM) },
          )
          FilterChipItem(
            label = "یوتیوب",
            selected = selectedFilter == DownloadFilter.YOUTUBE,
            tag = "filter_chip_youtube",
            onClick = { onSelectFilter(DownloadFilter.YOUTUBE) },
          )
          FilterChipItem(
            label = "آپارات",
            selected = selectedFilter == DownloadFilter.APARAT,
            tag = "filter_chip_aparat",
            onClick = { onSelectFilter(DownloadFilter.APARAT) },
          )
          FilterChipItem(
            label = "تیک‌تاک",
            selected = selectedFilter == DownloadFilter.TIKTOK,
            tag = "filter_chip_tiktok",
            onClick = { onSelectFilter(DownloadFilter.TIKTOK) },
          )
          FilterChipItem(
            label = "ایکس (X)",
            selected = selectedFilter == DownloadFilter.TWITTER_X,
            tag = "filter_chip_twitter_x",
            onClick = { onSelectFilter(DownloadFilter.TWITTER_X) },
          )
          FilterChipItem(
            label = "پینترست",
            selected = selectedFilter == DownloadFilter.PINTEREST,
            tag = "filter_chip_pinterest",
            onClick = { onSelectFilter(DownloadFilter.PINTEREST) },
          )
          FilterChipItem(
            label = "روبیکا",
            selected = selectedFilter == DownloadFilter.RUBIKA,
            tag = "filter_chip_rubika",
            onClick = { onSelectFilter(DownloadFilter.RUBIKA) },
          )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (downloads.isEmpty()) {
          EmptyStateBox(
            title = "هنوز دانلودی در دستگاه ثبت نشده است",
            subtitle =
              "ویدیوها، ریلزها و فایل‌های صوتی دانلود شده در اینجا با وضعیت زنده نمایش داده می‌شوند.",
            modifier = Modifier.fillMaxSize().padding(24.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(items = downloads, key = { it.id }) { item ->
              DownloadHistoryCard(
                record = item,
                onOpen = { onOpenFile(item) },
                onShare = { onShareFile(item) },
                onDelete = { onDeleteRecord(item) },
              )
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
          }
        }
      } else {
        CloudHistoryTabContent(
          state = cloudHistoryState,
          onReanalyze = onReanalyzeCloudItem,
          onDelete = onDeleteCloudItem,
        )
      }
    }
  }
}

@Composable
private fun CloudHistoryTabContent(
  state: CloudHistoryUiState,
  onReanalyze: (CloudHistoryItem) -> Unit,
  onDelete: (CloudHistoryItem) -> Unit,
) {
  var authError by remember { mutableStateOf<String?>(null) }

  when (state) {
    is CloudHistoryUiState.SignedOut -> {
      Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        StudioCard(highlighted = true) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.CloudDone,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(44.dp),
            )
            Text(
              text = "ذخیره ابری سابقه دانلودها",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                "برای همگام‌سازی خودکار سابقه لینک‌ها و دسترسی به آن‌ها در دستگاه‌های دیگر، با حساب گوگل وارد شوید.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
    }
    is CloudHistoryUiState.Loading -> {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    }
    is CloudHistoryUiState.Error -> {
      EmptyStateBox(
        title = "خطا در بارگذاری سابقه ابری",
        subtitle = state.message,
        modifier = Modifier.fillMaxSize().padding(24.dp),
      )
    }
    is CloudHistoryUiState.Success -> {
      if (state.items.isEmpty()) {
        EmptyStateBox(
          title = "سابقه ابری شما خالی است",
          subtitle =
            "هر ویدیو یا ریلزی که دانلود کنید، به‌طور خودکار در حساب کاربری گوگل شما ذخیره می‌شود.",
          modifier = Modifier.fillMaxSize().padding(24.dp),
        )
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(items = state.items, key = { it.id }) { item ->
            CloudHistoryItemCard(
              item = item,
              onReanalyze = { onReanalyze(item) },
              onDelete = { onDelete(item) },
            )
          }
          item { Spacer(modifier = Modifier.height(12.dp)) }
        }
      }
    }
  }
}

@Composable
private fun CloudHistoryItemCard(
  item: CloudHistoryItem,
  onReanalyze: () -> Unit,
  onDelete: () -> Unit,
) {
  val platform =
    MediaPlatform.entries.firstOrNull { it.name == item.platform } ?: MediaPlatform.YOUTUBE
  val status =
    DownloadStatus.entries.firstOrNull { it.name == item.status } ?: DownloadStatus.COMPLETED

  StudioCard(modifier = Modifier.testTag("cloud_history_item_${item.id}")) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(width = 88.dp, height = 64.dp)
              .clip(MaterialTheme.shapes.small)
              .background(MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = Alignment.Center,
        ) {
          if (!item.thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
              model = item.thumbnailUrl,
              contentDescription = item.title,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.Videocam,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            PlatformBadge(platform = platform)
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
              Text(
                text = "${item.qualityLabel} • ${item.formatExt.uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
          Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              when (status) {
                DownloadStatus.COMPLETED -> "ذخیره شده در سابقه • تکمیل‌شده"
                DownloadStatus.FAILED -> "تلاش ناموفق"
                else -> "ثبت شده در سابقه ابری"
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FilledTonalButton(
          onClick = onReanalyze,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("reanalyze_cloud_button_${item.id}"),
          shape = MaterialTheme.shapes.small,
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("دریافت مجدد لینک")
        }

        IconButton(
          onClick = onDelete,
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("delete_cloud_button_${item.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = "حذف از سابقه ابری",
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }
    }
  }
}

@Composable
private fun FilterChipItem(
  label: String,
  selected: Boolean,
  tag: String,
  onClick: () -> Unit,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    label = { Text(label) },
    modifier = Modifier.testTag(tag),
  )
}

@Composable
private fun DownloadHistoryCard(
  record: DownloadRecordEntity,
  onOpen: () -> Unit,
  onShare: () -> Unit,
  onDelete: () -> Unit,
) {
  val isRunning =
    record.status == DownloadStatus.RUNNING ||
      record.status == DownloadStatus.QUEUED ||
      record.status == DownloadStatus.PAUSED
  val progress =
    if (record.totalBytes > 0) {
      (record.bytesDownloaded.toFloat() / record.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
      null
    }

  StudioCard(modifier = Modifier.testTag("download_item_${record.id}")) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(width = 96.dp, height = 68.dp)
              .clip(MaterialTheme.shapes.small)
              .background(MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = Alignment.Center,
        ) {
          if (!record.thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
              model = record.thumbnailUrl,
              contentDescription = record.title,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.Videocam,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            PlatformBadge(platform = record.platform)
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
              Text(
                text = "${record.qualityLabel} • ${record.formatExt.uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }

          Text(
            text = record.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            when (record.status) {
              DownloadStatus.COMPLETED -> {
                Icon(
                  imageVector = Icons.Rounded.CheckCircle,
                  contentDescription = null,
                  tint = SuccessGreen,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = "تکمیل شده • ${formatFileSize(record.totalBytes)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = SuccessGreen,
                )
              }
              DownloadStatus.FAILED -> {
                Icon(
                  imageVector = Icons.Rounded.ErrorOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = "دانلود ناموفق",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.error,
                )
              }
              else -> {
                val pctText = progress?.let { "${(it * 100).toInt()}%" } ?: "در حال دریافت..."
                Text(
                  text =
                    "$pctText (${formatFileSize(record.bytesDownloaded)} / ${formatFileSize(record.totalBytes)})",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.secondary,
                )
              }
            }
          }
        }
      }

      if (isRunning) {
        if (progress != null) {
          LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)),
            color = MaterialTheme.colorScheme.secondary,
          )
        } else {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)),
            color = MaterialTheme.colorScheme.secondary,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (record.status == DownloadStatus.COMPLETED) {
          FilledTonalButton(
            onClick = onOpen,
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("open_file_button_${record.id}"),
            shape = MaterialTheme.shapes.small,
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("پخش / باز کردن")
          }

          OutlinedButton(
            onClick = onShare,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .testTag("share_file_button_${record.id}"),
            shape = MaterialTheme.shapes.small,
          ) {
            Icon(
              imageVector = Icons.Rounded.Share,
              contentDescription = "اشتراک‌گذاری",
              modifier = Modifier.size(18.dp),
            )
          }
        } else {
          Spacer(modifier = Modifier.weight(1f))
        }

        IconButton(
          onClick = onDelete,
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("delete_file_button_${record.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = if (isRunning) "لغو دانلود" else "حذف از لیست",
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }
    }
  }
}

@Composable
private fun EmptyStateBox(title: String, subtitle: String, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    ) {
      Icon(
        imageVector = Icons.Rounded.FolderOpen,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(24.dp).size(48.dp),
      )
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun SummaryStatPill(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}
