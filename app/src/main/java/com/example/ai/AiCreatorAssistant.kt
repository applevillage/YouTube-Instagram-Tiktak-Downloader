package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "AiCreatorAssistant"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES =
  listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
  )

enum class AiSpeedMode(val label: String) {
  PRO_SMART("هوشمند"),
  ULTRA_FAST("سریع"),
}

data class AiChatMessage(
  val id: String = UUID.randomUUID().toString(),
  val isUser: Boolean,
  val text: String,
  val attachedImage: Bitmap? = null,
)

sealed interface AiChatStatus {
  data object Idle : AiChatStatus

  data object Loading : AiChatStatus

  data class Streaming(val partialText: String) : AiChatStatus

  data class Error(val message: String) : AiChatStatus
}

class AiCreatorAssistant {

  private val systemInstructionContent = content {
    text(
      """
      تو دستیار هوشمند رسمی اپلیکیشن «دکتر دانلودر» (ساخت استدیو بازی‌سازی دکتر انلاک) هستی.
      وظیفه تو کمک به کاربران و تولیدکنندگان محتوا در اینستاگرام، یوتیوب، آپارات، تیک‌تاک، X، پینترست و روبیکا است:
      ۱) نوشتن کپشن‌های جذاب و ویروسی فارسی/انگلیسی و پیشنهاد ۱۰ تا ۱۵ هشتگ هدفمند.
      ۲) طراحی قلاب (Hook) ۳ ثانیه اول برای ریلز، شورتس و تیک‌تاک.
      ۳) پیشنهاد تیتر و توضیحات سئو برای ویدیوهای یوتیوب و آپارات.
      ۴) تحلیل تصویر ارسال‌شده توسط کاربر و پیشنهاد ایده محتوا، کپشن یا سناریو و استوری‌بورد ویدیویی (۹:۱۶ عمودی یا ۱۶:۹ افقی).
      ۵) ترجمه یا خلاصه‌سازی متن پست‌ها به فارسی روان.

      قوانین پاسخ‌دهی:
      - به زبان فارسی روان، کاربردی و منظم بنویس (مگر کاربر زبان دیگری بخواهد).
      - مستقیم و بدون حاشیه پاسخ بده تا کاربر بتواند سریع کپشن یا متن را کپی و منتشر کند.
      """.trimIndent()
    )
  }

  private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig =
        generationConfig {
          thinkingConfig = thinkingConfig { thinkingLevel = level }
          maxOutputTokens = 2048
        },
      systemInstruction = systemInstructionContent,
    )

  private val primarySmartModel: GenerativeModel by lazy {
    createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
  }

  private val fastLiteModel: GenerativeModel by lazy {
    createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  fun buildUserContent(userText: String, userImage: Bitmap?): Content = content("user") {
    if (userImage != null) {
      image(shrinkForInlineLimit(userImage))
    }
    text(userText)
  }

  suspend fun streamReply(
    history: List<Content>,
    userContent: Content,
    speedMode: AiSpeedMode,
    onLoadingStart: () -> Unit,
    onStreamChunk: (String) -> Unit,
  ): String {
    suspend fun executeWithModel(model: GenerativeModel): String {
      onLoadingStart()
      val chat = model.startChat(history = history)
      val accumulated = StringBuilder()
      chat.sendMessageStream(userContent).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          accumulated.append(delta)
          onStreamChunk(accumulated.toString())
        }
      }
      val finalReply = accumulated.toString().trim()
      if (finalReply.isEmpty()) {
        throw IllegalStateException("پاسخی از سرویس هوش مصنوعی دریافت نشد.")
      }
      return finalReply
    }

    if (speedMode == AiSpeedMode.ULTRA_FAST) {
      return withTimeout(FALLBACK_TIMEOUT_MS) { executeWithModel(fastLiteModel) }
    }

    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { executeWithModel(primarySmartModel) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary model hit transient failure; falling back to fast model", e)
    }

    return withTimeout(FALLBACK_TIMEOUT_MS) { executeWithModel(fastLiteModel) }
  }

  private fun shrinkForInlineLimit(source: Bitmap): Bitmap {
    val maxDim = 1024
    val w = source.width
    val h = source.height
    val scaled =
      if (w > maxDim || h > maxDim) {
        val ratio = maxDim.toFloat() / max(w, h).toFloat()
        Bitmap.createScaledBitmap(
          source,
          (w * ratio).toInt().coerceAtLeast(1),
          (h * ratio).toInt().coerceAtLeast(1),
          true,
        )
      } else {
        source
      }
    // Verify compressed size stays well below 20MB inline limit
    val baos = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
    return if (baos.size() > 4_000_000) {
      Bitmap.createScaledBitmap(
        scaled,
        (scaled.width * 0.6f).toInt().coerceAtLeast(1),
        (scaled.height * 0.6f).toInt().coerceAtLeast(1),
        true,
      )
    } else {
      scaled
    }
  }

  companion object {
    fun decodeSampledBitmap(context: Context, uri: Uri, maxDimension: Int = 1024): Bitmap? {
      return runCatching {
          val bounds =
            BitmapFactory.Options().apply { inJustDecodeBounds = true }
          context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
          }
          var sampleSize = 1
          while (
            bounds.outWidth / sampleSize > maxDimension ||
              bounds.outHeight / sampleSize > maxDimension
          ) {
            sampleSize *= 2
          }
          val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
          context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
          }
        }
        .onFailure { Log.e(TAG, "Failed to decode picked image", it) }
        .getOrNull()
    }

    fun formatAiError(error: Throwable): String {
      return when (error) {
        is TimeoutCancellationException ->
          "پاسخ‌گویی دستیار هوشمند بیش از حد طول کشید. لطفاً اتصال اینترنت را بررسی کرده و دوباره تلاش کنید."
        is QuotaExceededException ->
          "سهمیه موقت هوش مصنوعی پر شده است؛ لطفاً چند لحظه دیگر دوباره امتحان کنید."
        else -> {
          val raw = error.localizedMessage.orEmpty()
          if (raw.contains("403") || raw.contains("App Check", ignoreCase = true)) {
            "احراز هویت امنیتی سرویس هوش مصنوعی (App Check) تأیید نشد ($raw)."
          } else {
            "خطا در دریافت پاسخ از هوش مصنوعی: ${raw.ifBlank { "اتصال ناموفق" }}"
          }
        }
      }
    }
  }
}
