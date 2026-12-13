package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiChatMessage
import com.example.ai.AiChatStatus
import com.example.ai.AiCreatorAssistant
import com.example.ai.AiSpeedMode
import com.example.domain.model.MediaPlatform

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantSheet(
  messages: List<AiChatMessage>,
  status: AiChatStatus,
  speedMode: AiSpeedMode,
  contextTitle: String?,
  contextPlatform: MediaPlatform?,
  onSelectSpeedMode: (AiSpeedMode) -> Unit,
  onSendMessage: (String, Bitmap?) -> Unit,
  onClearChat: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val listState = rememberLazyListState()

  var promptInput by remember { mutableStateOf("") }
  var pickedBitmap by remember { mutableStateOf<Bitmap?>(null) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
      if (uri != null) {
        pickedBitmap = AiCreatorAssistant.decodeSampledBitmap(context, uri)
      }
    }

  LaunchedEffect(messages.size, status) {
    val total = messages.size + if (status is AiChatStatus.Streaming || status is AiChatStatus.Loading) 1 else 0
    if (total > 0) {
      listState.animateScrollToItem(total - 1)
    }
  }

  val isBusy = status is AiChatStatus.Loading || status is AiChatStatus.Streaming

  val sendCurrent: () -> Unit = {
    val clean = promptInput.trim()
    if (!isBusy && (clean.isNotEmpty() || pickedBitmap != null)) {
      val finalPrompt =
        clean.ifEmpty { "این تصویر را تحلیل کن و یک کپشن جذاب به همراه هشتگ فارسی پیشنهاد بده." }
      onSendMessage(finalPrompt, pickedBitmap)
      promptInput = ""
      pickedBitmap = null
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("ai_assistant_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .fillMaxHeight(0.88f)
          .imePadding()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Sheet Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(8.dp).size(22.dp),
            )
          }
          Column {
            Text(
              text = "دستیار هوشمند تولید محتوا",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "کپشن، هشتگ، قلاب ریلز و تحلیل عکس",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        if (messages.isNotEmpty()) {
          IconButton(
            onClick = onClearChat,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_clear_chat_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteSweep,
              contentDescription = "پاک کردن گفتگو",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // Speed Mode selector + Active Context pill
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AiSpeedMode.entries.forEach { mode ->
          FilterChip(
            selected = speedMode == mode,
            onClick = { onSelectSpeedMode(mode) },
            label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
            modifier = Modifier.testTag("ai_speed_${mode.name.lowercase()}"),
          )
        }
        if (contextPlatform != null) {
          Spacer(modifier = Modifier.weight(1f))
          PlatformBadge(platform = contextPlatform)
        }
      }

      if (!contextTitle.isNullOrBlank()) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "محتوای انتخاب‌شده: $contextTitle",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }

      // Quick Creator Prompts
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val quickPrompts =
          buildList {
            val subject = contextTitle?.take(80)?.let { "برای «$it»" } ?: "برای پست دانلودشده‌ام"
            add("کپشن و هشتگ" to "$subject یک کپشن جذاب فارسی و ۱۲ هشتگ پربازدید بنویس.")
            add("قلاب ۳ ثانیه ریلز" to "$subject سه تا قلاب (Hook) شروع ویدیو برای ریلز و شورتس پیشنهاد بده.")
            add("تیتر و سئو یوتیوب" to "$subject ۵ عنوان کلیک‌خور و توضیحات سئو شده یوتیوب بنویس.")
            add(
              "سناریو ۹:۱۶ از عکس" to
                "می‌خواهم از این عکس یا موضوع یک ریلز کوتاه عمودی ۹:۱۶ بسازم؛ استوری‌بورد ثانیه به ثانیه و متن روی تصویر پیشنهاد بده."
            )
          }
        quickPrompts.forEachIndexed { idx, (label, prompt) ->
          AssistChip(
            onClick = { if (!isBusy) onSendMessage(prompt, pickedBitmap).also { pickedBitmap = null } },
            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
            modifier = Modifier.testTag("ai_quick_prompt_$idx"),
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

      // Multi-turn Chat Thread
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        if (messages.isEmpty() && status is AiChatStatus.Idle) {
          Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(44.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "آماده ایده‌پردازی و ساخت کپشن",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text =
                "پیام بنویسید، از گزینه‌های سریع بالا انتخاب کنید یا یک عکس از گالری بفرستید تا کپشن، هشتگ و سناریو بگیرید.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().testTag("ai_chat_thread"),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(items = messages, key = { it.id }) { msg ->
              AiChatBubble(
                message = msg,
                onCopy = {
                  val clipboard =
                    context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                  clipboard?.setPrimaryClip(ClipData.newPlainText("ai_reply", msg.text))
                  Toast.makeText(context, "متن کپی شد", Toast.LENGTH_SHORT).show()
                },
              )
            }

            when (status) {
              is AiChatStatus.Loading -> {
                item(key = "ai_loading") {
                  Row(
                    modifier = Modifier.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                      text = "در حال نگارش پاسخ هوشمند...",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
              is AiChatStatus.Streaming -> {
                item(key = "ai_streaming") {
                  AiChatBubble(
                    message = AiChatMessage(id = "streaming", isUser = false, text = status.partialText),
                    onCopy = {},
                    showCopy = false,
                  )
                }
              }
              is AiChatStatus.Error -> {
                item(key = "ai_error") {
                  Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().testTag("ai_error_banner"),
                  ) {
                    Row(
                      modifier = Modifier.padding(12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                      )
                      Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                      )
                    }
                  }
                }
              }
              AiChatStatus.Idle -> Unit
            }
          }
        }
      }

      // Attached Image Preview Chip
      pickedBitmap?.let { bmp ->
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Image(
              bitmap = bmp.asImageBitmap(),
              contentDescription = "تصویر انتخاب‌شده",
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
            )
            Text(
              text = "تصویر آماده تحلیل با پیام بعدی",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = { pickedBitmap = null },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(imageVector = Icons.Rounded.Close, contentDescription = "حذف تصویر")
            }
          }
        }
      }

      // Composer Row
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        IconButton(
          onClick = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          enabled = !isBusy,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_pick_image_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.AddPhotoAlternate,
            contentDescription = "انتخاب عکس از گالری",
            tint = MaterialTheme.colorScheme.secondary,
          )
        }

        OutlinedTextField(
          value = promptInput,
          onValueChange = { promptInput = it },
          placeholder = {
            Text(
              text = "سوال یا درخواست کپشن بنویسید...",
              style = MaterialTheme.typography.bodyMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          singleLine = false,
          maxLines = 3,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
          keyboardActions = KeyboardActions(onSend = { sendCurrent() }),
          shape = MaterialTheme.shapes.large,
          modifier = Modifier.weight(1f).testTag("ai_prompt_input"),
        )

        FilledIconButton(
          onClick = sendCurrent,
          enabled = !isBusy && (promptInput.isNotBlank() || pickedBitmap != null),
          colors =
            IconButtonDefaults.filledIconButtonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          modifier = Modifier.size(48.dp).testTag("ai_send_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Send,
            contentDescription = "ارسال پیام",
          )
        }
      }
    }
  }
}

@Composable
private fun AiChatBubble(
  message: AiChatMessage,
  onCopy: () -> Unit,
  showCopy: Boolean = true,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start,
  ) {
    Surface(
      shape =
        RoundedCornerShape(
          topStart = 18.dp,
          topEnd = 18.dp,
          bottomStart = if (message.isUser) 18.dp else 4.dp,
          bottomEnd = if (message.isUser) 4.dp else 18.dp,
        ),
      color =
        if (message.isUser) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
      border =
        BorderStroke(
          width = 1.dp,
          color =
            if (message.isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
        ),
      modifier = Modifier.widthIn(max = 320.dp),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        message.attachedImage?.let { bmp ->
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "تصویر پیوست‌شده",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)),
          )
        }
        Text(
          text = message.text,
          style = MaterialTheme.typography.bodyMedium,
          color =
            if (message.isUser) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
        )
        if (!message.isUser && showCopy && message.text.isNotBlank()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
          ) {
            TextButton(
              onClick = onCopy,
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("کپی متن", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }
    }
  }
}
