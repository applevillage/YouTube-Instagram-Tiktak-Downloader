package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadRecordEntity
import com.example.domain.model.DetectionSource
import com.example.domain.model.DownloadOption
import com.example.domain.model.DownloadStatus
import com.example.domain.model.ExtractedMedia
import com.example.domain.model.MediaPlatform
import com.example.domain.model.MediaStreamKind
import com.example.ui.AnalysisUiState
import com.example.ui.AutoDetectBanner
import com.example.ui.components.DrUnlockStudioCard
import com.example.ui.components.PlatformBadge
import com.example.ui.components.StudioCard
import com.example.ui.components.ThemeToggleButton
import com.example.ui.theme.SuccessGreen
import com.example.ui.util.formatDuration
import com.example.ui.util.formatFileSize

@Composable
fun HomeScreen(
  urlInput: String,
  analysisState: AnalysisUiState,
  activeBanner: AutoDetectBanner?,
  autoClipboardEnabled: Boolean,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  downloads: List<DownloadRecordEntity>,
  onUrlChange: (String) -> Unit,
  onClearUrl: () -> Unit,
  onPasteClick: () -> Unit,
  onAnalyzeClick: () -> Unit,
  onRetryClick: () -> Unit,
  onDismissBanner: () -> Unit,
  onDownloadOptionClick: (ExtractedMedia, DownloadOption) -> Unit,
  onOpenExistingRecord: (DownloadRecordEntity) -> Unit,
  onOpenAiAssistant: (title: String?, platform: MediaPlatform?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val keyboardController = LocalSoftwareKeyboardController.current

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        StudioHeaderBanner(
          autoClipboardEnabled = autoClipboardEnabled,
          compact = analysisState !is AnalysisUiState.Idle,
          isDarkTheme = isDarkTheme,
          onToggleTheme = onToggleTheme,
          onOpenAiClick = { onOpenAiAssistant(null, null) },
        )
      }

      item { SupportedPlatformsStrip() }

      item {
        AnimatedVisibility(
          visible = activeBanner != null,
          enter = expandVertically() + fadeIn(),
          exit = shrinkVertically() + fadeOut(),
        ) {
          activeBanner?.let { banner ->
            AutoDetectedBannerCard(banner = banner, onDismiss = onDismissBanner)
          }
        }
      }

      item {
        UrlInputCard(
          urlInput = urlInput,
          isLoading = analysisState is AnalysisUiState.Loading,
          onUrlChange = onUrlChange,
          onClearClick = onClearUrl,
          onPasteClick = onPasteClick,
          onAnalyzeClick = {
            keyboardController?.hide()
            onAnalyzeClick()
          },
        )
      }

      when (analysisState) {
        is AnalysisUiState.Idle -> {
          item { HowItWorksSection() }
          item { DrUnlockStudioCard() }
        }

        is AnalysisUiState.Loading -> {
          item { LoadingExtractionCard(state = analysisState) }
        }

        is AnalysisUiState.Error -> {
          item {
            ErrorExtractionCard(
              message = analysisState.message,
              url = analysisState.url,
              onRetry = onRetryClick,
              onOpenBrowser = {
                val safeUrl =
                  if (analysisState.url.startsWith("http")) analysisState.url
                  else return@ErrorExtractionCard
                runCatching {
                  context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
                }
              },
            )
          }
        }

        is AnalysisUiState.Success -> {
          item {
            ExtractedMediaOptionsCard(
              media = analysisState.media,
              downloads = downloads,
              onDownloadOption = { opt -> onDownloadOptionClick(analysisState.media, opt) },
              onOpenExisting = onOpenExistingRecord,
              onOpenAiForMedia = {
                onOpenAiAssistant(analysisState.media.title, analysisState.media.platform)
              },
            )
          }
        }
      }

      item { Spacer(modifier = Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun StudioHeaderBanner(
  autoClipboardEnabled: Boolean,
  compact: Boolean,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onOpenAiClick: () -> Unit,
) {
  StudioCard(
    shape = MaterialTheme.shapes.extraLarge,
    highlighted = true,
  ) {
    Box(modifier = Modifier.fillMaxWidth().heightIn(min = if (compact) 112.dp else 158.dp)) {
      Image(
        painter = painterResource(id = R.drawable.img_media_hero_1797108402513),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize(),
      )
      Box(
        modifier =
          Modifier.matchParentSize()
            .background(
              Brush.verticalGradient(
                listOf(
                  Color(0x990D101B),
                  Color(0xEB0D101B),
                )
              )
            )
      )
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "دکتر دانلودر",
              style = MaterialTheme.typography.headlineMedium,
              color = Color.White,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = "دانلود هوشمند و خودکار از ۷ شبکه اجتماعی",
              style = MaterialTheme.typography.bodyMedium,
              color = Color(0xFFD5DCF0),
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          ThemeToggleButton(
            isDarkTheme = isDarkTheme,
            onToggle = onToggleTheme,
            onBanner = true,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            onClick = onOpenAiClick,
            shape = RoundedCornerShape(50),
            color = Color(0xCC1E2646),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f)),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("open_ai_assistant_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(15.dp),
              )
              Text(
                text = "دستیار هوشمند AI",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
              )
            }
          }

          if (!compact) {
            StatusPill(
              icon = Icons.Rounded.ContentPaste,
              text = if (autoClipboardEnabled) "کلیپ‌بورد خودکار فعال" else "کلیپ‌بورد دستی",
              accent =
                if (autoClipboardEnabled) MaterialTheme.colorScheme.secondary
                else Color(0xFFA7B0CC),
            )
            StatusPill(
              icon = Icons.Rounded.Share,
              text = "دریافت از Share",
              accent = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StatusPill(icon: ImageVector, text: String, accent: Color) {
  Surface(
    shape = RoundedCornerShape(50),
    color = Color(0xAA141828),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(14.dp),
      )
      Text(text = text, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
  }
}

@Composable
private fun AutoDetectedBannerCard(banner: AutoDetectBanner, onDismiss: () -> Unit) {
  val sourceLabel =
    when (banner.source) {
      DetectionSource.CLIPBOARD_AUTO -> "لینک جدید از کلیپ‌بورد خودکار شناسایی شد"
      DetectionSource.SHARE_INTENT -> "لینک مستقیماً از اشتراک‌گذاری دریافت شد"
      DetectionSource.MANUAL_PASTE -> "لینک جایگذاری و شناسایی شد"
    }

  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.secondaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
    tonalElevation = 3.dp,
    modifier = Modifier.fillMaxWidth().testTag("auto_detected_banner"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      PlatformBadge(platform = banner.platform)
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = sourceLabel,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Text(
            text = banner.url,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      IconButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("dismiss_banner_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Clear,
          contentDescription = "بستن اعلان",
          tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
      }
    }
  }
}

@Composable
private fun UrlInputCard(
  urlInput: String,
  isLoading: Boolean,
  onUrlChange: (String) -> Unit,
  onClearClick: () -> Unit,
  onPasteClick: () -> Unit,
  onAnalyzeClick: () -> Unit,
) {
  StudioCard(shape = MaterialTheme.shapes.extraLarge) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        OutlinedTextField(
          value = urlInput,
          onValueChange = onUrlChange,
          modifier = Modifier.fillMaxWidth().testTag("url_input_field"),
          placeholder = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
              Text(
                text = "لینک اینستاگرام، یوتیوب، آپارات، تیک‌تاک، X، پینترست یا روبیکا...",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Link,
              contentDescription = "لینک",
              tint = MaterialTheme.colorScheme.primary,
            )
          },
          trailingIcon = {
            if (urlInput.isNotEmpty()) {
              IconButton(
                onClick = onClearClick,
                modifier = Modifier.testTag("clear_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Clear,
                  contentDescription = "پاک کردن لینک",
                )
              }
            }
          },
          singleLine = true,
          textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Uri,
              imeAction = ImeAction.Go,
            ),
          keyboardActions = KeyboardActions(onGo = { onAnalyzeClick() }),
          shape = MaterialTheme.shapes.medium,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = MaterialTheme.colorScheme.primary,
              unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FilledTonalButton(
          onClick = onPasteClick,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("paste_button"),
          shape = MaterialTheme.shapes.medium,
        ) {
          Icon(
            imageVector = Icons.Rounded.ContentPaste,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("جایگذاری")
        }

        Button(
          onClick = onAnalyzeClick,
          enabled = !isLoading && urlInput.isNotBlank(),
          modifier =
            Modifier.weight(1f).minimumInteractiveComponentSize().testTag("analyze_button"),
          shape = MaterialTheme.shapes.medium,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
          if (isLoading) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("در حال بررسی...")
          } else {
            Icon(
              imageVector = Icons.Rounded.Download,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("بررسی و دریافت گزینه‌ها")
          }
        }
      }
    }
  }
}

@Composable
private fun LoadingExtractionCard(state: AnalysisUiState.Loading) {
  StudioCard(
    shape = MaterialTheme.shapes.extraLarge,
    highlighted = true,
    modifier = Modifier.testTag("loading_extraction_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      PlatformBadge(platform = state.platform)
      LinearProgressIndicator(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
      )
      Text(
        text = "در حال استخراج اطلاعات و کیفیت‌های دانلود...",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
          text = state.url,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun ErrorExtractionCard(
  message: String,
  url: String,
  onRetry: () -> Unit,
  onOpenBrowser: () -> Unit,
) {
  StudioCard(
    shape = MaterialTheme.shapes.extraLarge,
    modifier = Modifier.testTag("error_extraction_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.ErrorOutline,
          contentDescription = "خطا",
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(26.dp),
        )
        Text(
          text = "عدم موفقیت در استخراج مستقیم",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.error,
        )
      }
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onRetry,
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("retry_button"),
          shape = MaterialTheme.shapes.medium,
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("تلاش مجدد")
        }
        if (url.startsWith("http")) {
          OutlinedButton(
            onClick = onOpenBrowser,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("open_browser_button"),
            shape = MaterialTheme.shapes.medium,
          ) {
            Icon(
              imageVector = Icons.Rounded.OpenInBrowser,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("مرورگر")
          }
        }
      }
    }
  }
}

@Composable
private fun ExtractedMediaOptionsCard(
  media: ExtractedMedia,
  downloads: List<DownloadRecordEntity>,
  onDownloadOption: (DownloadOption) -> Unit,
  onOpenExisting: (DownloadRecordEntity) -> Unit,
  onOpenAiForMedia: () -> Unit,
) {
  val durationText = formatDuration(media.durationSeconds)
  val videoMuxed = media.options.filter { it.kind == MediaStreamKind.VIDEO_WITH_AUDIO }
  val audioOnly = media.options.filter { it.kind == MediaStreamKind.AUDIO_ONLY }
  val images = media.options.filter { it.kind == MediaStreamKind.IMAGE }
  val videoOnly = media.options.filter { it.kind == MediaStreamKind.VIDEO_ONLY }

  StudioCard(
    shape = MaterialTheme.shapes.extraLarge,
    highlighted = true,
    modifier = Modifier.testTag("extracted_media_card"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(modifier = Modifier.fillMaxWidth()) {
        if (!media.thumbnailUrl.isNullOrBlank()) {
          AsyncImage(
            model = media.thumbnailUrl,
            contentDescription = media.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
          )
        } else {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Videocam,
              contentDescription = null,
              modifier = Modifier.size(48.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Box(
          modifier =
            Modifier.fillMaxWidth()
              .aspectRatio(16f / 9f)
              .background(
                Brush.verticalGradient(
                  listOf(Color.Transparent, Color(0xBB0D101B)),
                  startY = 120f,
                )
              )
        )

        PlatformBadge(
          platform = media.platform,
          contentType = media.contentType,
          modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
        )

        if (durationText != null) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xCC0D101B),
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
          ) {
            Text(
              text = durationText,
              style = MaterialTheme.typography.labelMedium,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }

      val cardContext = LocalContext.current
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = media.title,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = media.author,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          IconButton(
            onClick = {
              val clipboard =
                cardContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
              clipboard?.setPrimaryClip(ClipData.newPlainText("title", media.title))
              Toast.makeText(cardContext, "عنوان کپی شد", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("copy_media_title_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.ContentCopy,
              contentDescription = "کپی عنوان",
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        FilledTonalButton(
          onClick = onOpenAiForMedia,
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("open_ai_for_media_button"),
          shape = MaterialTheme.shapes.medium,
        ) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("ساخت کپشن، هشتگ و استوری‌بورد AI")
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

        Text(
          text = "گزینه‌های دانلود در دسترس",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.primary,
        )

        if (videoMuxed.isNotEmpty()) {
          OptionSection(
            title = "ویدیو با صدا (آماده پخش)",
            icon = Icons.Rounded.Videocam,
            options = videoMuxed,
            media = media,
            downloads = downloads,
            onDownloadOption = onDownloadOption,
            onOpenExisting = onOpenExisting,
          )
        }

        if (images.isNotEmpty()) {
          OptionSection(
            title = "تصاویر باکیفیت",
            icon = Icons.Rounded.Image,
            options = images,
            media = media,
            downloads = downloads,
            onDownloadOption = onDownloadOption,
            onOpenExisting = onOpenExisting,
          )
        }

        if (audioOnly.isNotEmpty()) {
          OptionSection(
            title = "فقط صدا (موزیک / پادکست)",
            icon = Icons.Rounded.GraphicEq,
            options = audioOnly,
            media = media,
            downloads = downloads,
            onDownloadOption = onDownloadOption,
            onOpenExisting = onOpenExisting,
          )
        }

        if (videoOnly.isNotEmpty()) {
          OptionSection(
            title = "کیفیت‌های استریم ویدیو (بدون صدا)",
            icon = Icons.Rounded.Videocam,
            options = videoOnly,
            media = media,
            downloads = downloads,
            onDownloadOption = onDownloadOption,
            onOpenExisting = onOpenExisting,
          )
        }
      }
    }
  }
}

@Composable
private fun OptionSection(
  title: String,
  icon: ImageVector,
  options: List<DownloadOption>,
  media: ExtractedMedia,
  downloads: List<DownloadRecordEntity>,
  onDownloadOption: (DownloadOption) -> Unit,
  onOpenExisting: (DownloadRecordEntity) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    options.forEach { option ->
      val matchingRecord =
        downloads.firstOrNull {
          it.sourceUrl == media.normalizedUrl &&
            it.qualityLabel == option.qualityLabel &&
            it.formatExt == option.formatExt
        }
      DownloadOptionRow(
        option = option,
        record = matchingRecord,
        onDownload = { onDownloadOption(option) },
        onOpen = { matchingRecord?.let(onOpenExisting) },
      )
    }
  }
}

@Composable
private fun DownloadOptionRow(
  option: DownloadOption,
  record: DownloadRecordEntity?,
  onDownload: () -> Unit,
  onOpen: () -> Unit,
) {
  val accentColor =
    when (option.kind) {
      MediaStreamKind.VIDEO_WITH_AUDIO -> MaterialTheme.colorScheme.primary
      MediaStreamKind.AUDIO_ONLY -> MaterialTheme.colorScheme.secondary
      MediaStreamKind.IMAGE -> MaterialTheme.colorScheme.tertiary
      MediaStreamKind.VIDEO_ONLY -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = accentColor.copy(alpha = 0.16f),
          border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
        ) {
          Text(
            text = option.qualityLabel,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = option.label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val sizeText =
            if (option.sizeBytes != null && option.sizeBytes > 0) {
              formatFileSize(option.sizeBytes)
            } else {
              "آماده دانلود"
            }
          Text(
            text = "${option.formatExt.uppercase()} • $sizeText",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        when (record?.status) {
          DownloadStatus.COMPLETED -> {
            FilledTonalButton(
              onClick = onOpen,
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .testTag("download_option_button_${option.id}"),
              shape = MaterialTheme.shapes.small,
            ) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = SuccessGreen,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("باز کردن")
            }
          }
          DownloadStatus.QUEUED,
          DownloadStatus.RUNNING,
          DownloadStatus.PAUSED -> {
            val pct =
              if (record.totalBytes > 0) {
                ((record.bytesDownloaded * 100) / record.totalBytes).toInt().coerceIn(0, 100)
              } else {
                0
              }
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
              Text(
                text = if (pct > 0) "$pct%" else "در صف...",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              )
            }
          }
          else -> {
            Button(
              onClick = onDownload,
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .testTag("download_option_button_${option.id}"),
              shape = MaterialTheme.shapes.small,
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text("دانلود")
            }
          }
        }
      }

      if (record != null &&
        (record.status == DownloadStatus.RUNNING || record.status == DownloadStatus.QUEUED)
      ) {
        Spacer(modifier = Modifier.height(8.dp))
        val progress =
          if (record.totalBytes > 0) {
            (record.bytesDownloaded.toFloat() / record.totalBytes.toFloat()).coerceIn(0f, 1f)
          } else {
            null
          }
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
    }
  }
}

@Composable
private fun HowItWorksSection() {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      text = "روش‌های سریع دانلود خودکار",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.padding(horizontal = 4.dp),
    )

    GuideCard(
      icon = Icons.Rounded.Share,
      iconTint = MaterialTheme.colorScheme.primary,
      title = "۱. اشتراک‌گذاری مستقیم (Share)",
      description =
        "داخل اینستاگرام، یوتیوب، آپارات، تیک‌تاک، X، پینترست یا روبیکا روی دکمه Share بزنید و «دکتر دانلودر» را انتخاب کنید تا لینک بلافاصله شناسایی و کیفیت‌ها نمایش داده شوند.",
    )

    GuideCard(
      icon = Icons.Rounded.ContentPaste,
      iconTint = MaterialTheme.colorScheme.secondary,
      title = "۲. کپی لینک و تشخیص خودکار",
      description =
        "کافی است لینک پست، ریلز، شورتس یا ویدیو را کپی کنید و وارد برنامه شوید؛ دکتر دانلودر لینک کلیپ‌بورد را خودکار تشخیص می‌دهد.",
    )
  }
}

@Composable
private fun SupportedPlatformsStrip() {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .testTag("supported_platforms_strip"),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    MediaPlatform.entries.forEach { platform ->
      PlatformBadge(platform = platform)
    }
  }
}

@Composable
private fun GuideCard(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  description: String,
) {
  StudioCard {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(42.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(iconTint.copy(alpha = 0.16f)),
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
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
