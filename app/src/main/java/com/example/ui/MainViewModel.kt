package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiChatMessage
import com.example.ai.AiChatStatus
import com.example.ai.AiCreatorAssistant
import com.example.ai.AiSpeedMode
import com.example.data.cloud.CloudHistoryItem
import com.example.data.cloud.CloudHistoryRepository
import com.example.data.download.SystemDownloadRepository
import com.example.data.local.AppDatabase
import com.example.data.local.DownloadRecordEntity
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.network.ExtractionResult
import com.example.data.network.MediaExtractorRepository
import com.example.domain.model.DetectionSource
import com.example.domain.model.DownloadOption
import com.example.domain.model.DownloadStatus
import com.example.domain.model.ExtractedMedia
import com.example.domain.model.MediaPlatform
import com.example.domain.model.ParsedMediaUrl
import com.example.domain.parser.MediaUrlParser
import com.example.ui.theme.AppThemeMode
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class AnalysisUiState {
  data object Idle : AnalysisUiState()

  data class Loading(
    val url: String,
    val platform: MediaPlatform,
    val source: DetectionSource,
  ) : AnalysisUiState()

  data class Success(val media: ExtractedMedia, val source: DetectionSource) : AnalysisUiState()

  data class Error(val message: String, val url: String) : AnalysisUiState()
}

sealed interface CloudHistoryUiState {
  data object SignedOut : CloudHistoryUiState

  data object Loading : CloudHistoryUiState

  data class Success(val items: List<CloudHistoryItem>) : CloudHistoryUiState

  data class Error(val message: String) : CloudHistoryUiState
}

data class AutoDetectBanner(
  val url: String,
  val platform: MediaPlatform,
  val source: DetectionSource,
)

enum class DownloadFilter {
  ALL,
  ACTIVE,
  INSTAGRAM,
  YOUTUBE,
  APARAT,
  TIKTOK,
  TWITTER_X,
  PINTEREST,
  RUBIKA,
}

sealed class UiEvent {
  data class ShowSnackbar(val message: String) : UiEvent()

  data object NavigateToHome : UiEvent()
}

class MainViewModel(
  appContext: Context,
  private val currentUserId: String?,
  private val cloudRepo: CloudHistoryRepository?,
  private val prefsRepo: UserPreferencesRepository,
  private val extractorRepo: MediaExtractorRepository = MediaExtractorRepository(),
) : ViewModel() {

  private val db = AppDatabase.getInstance(appContext)
  private val downloadRepo =
    SystemDownloadRepository(
      context = appContext,
      dao = db.downloadRecordDao(),
      scope = viewModelScope,
      onCloudStatusUpdate = { cloudDocId, status ->
        if (!currentUserId.isNullOrBlank() && cloudRepo != null) {
          cloudRepo.updateHistoryStatus(currentUserId, cloudDocId, status)
        }
      },
    )

  private val _urlInput = MutableStateFlow("")
  val urlInput: StateFlow<String> = _urlInput.asStateFlow()

  private val _analysisState = MutableStateFlow<AnalysisUiState>(AnalysisUiState.Idle)
  val analysisState: StateFlow<AnalysisUiState> = _analysisState.asStateFlow()

  private val _activeBanner = MutableStateFlow<AutoDetectBanner?>(null)
  val activeBanner: StateFlow<AutoDetectBanner?> = _activeBanner.asStateFlow()

  private val _selectedFilter = MutableStateFlow(DownloadFilter.ALL)
  val selectedFilter: StateFlow<DownloadFilter> = _selectedFilter.asStateFlow()

  private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
  val events = _events.asSharedFlow()

  val preferences: StateFlow<UserPreferences> =
    prefsRepo.preferencesFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = UserPreferences(),
    )

  val allDownloads: StateFlow<List<DownloadRecordEntity>> =
    downloadRepo.downloadsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = emptyList(),
    )

  val filteredDownloads: StateFlow<List<DownloadRecordEntity>> =
    combine(allDownloads, _selectedFilter) { list, filter ->
        when (filter) {
          DownloadFilter.ALL -> list
          DownloadFilter.ACTIVE ->
            list.filter {
              it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.RUNNING ||
                it.status == DownloadStatus.PAUSED
            }
          DownloadFilter.INSTAGRAM -> list.filter { it.platform == MediaPlatform.INSTAGRAM }
          DownloadFilter.YOUTUBE -> list.filter { it.platform == MediaPlatform.YOUTUBE }
          DownloadFilter.APARAT -> list.filter { it.platform == MediaPlatform.APARAT }
          DownloadFilter.TIKTOK -> list.filter { it.platform == MediaPlatform.TIKTOK }
          DownloadFilter.TWITTER_X -> list.filter { it.platform == MediaPlatform.TWITTER_X }
          DownloadFilter.PINTEREST -> list.filter { it.platform == MediaPlatform.PINTEREST }
          DownloadFilter.RUBIKA -> list.filter { it.platform == MediaPlatform.RUBIKA }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList(),
      )

  val cloudHistoryState: StateFlow<CloudHistoryUiState> =
    if (currentUserId.isNullOrBlank() || cloudRepo == null) {
      flowOf<CloudHistoryUiState>(CloudHistoryUiState.SignedOut)
        .stateIn(
          scope = viewModelScope,
          started = SharingStarted.WhileSubscribed(5000L),
          initialValue = CloudHistoryUiState.SignedOut,
        )
    } else {
      cloudRepo
        .observeHistory(currentUserId)
        .map<List<CloudHistoryItem>, CloudHistoryUiState> { CloudHistoryUiState.Success(it) }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val rootError = firestoreError ?: error
          Log.w("MainVM", "Error observing cloud history", rootError)
          emit(
            CloudHistoryUiState.Error(
              rootError.localizedMessage ?: "خطا در دریافت سابقه ابری از سرور."
            )
          )
        }
        .stateIn(
          scope = viewModelScope,
          started = SharingStarted.WhileSubscribed(5000L),
          initialValue = CloudHistoryUiState.Loading,
        )
    }

  private val aiAssistant = AiCreatorAssistant()
  private val aiContentHistory = mutableListOf<Content>()

  private val _isAiSheetOpen = MutableStateFlow(false)
  val isAiSheetOpen: StateFlow<Boolean> = _isAiSheetOpen.asStateFlow()

  private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
  val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

  private val _aiStatus = MutableStateFlow<AiChatStatus>(AiChatStatus.Idle)
  val aiStatus: StateFlow<AiChatStatus> = _aiStatus.asStateFlow()

  private val _aiSpeedMode = MutableStateFlow(AiSpeedMode.PRO_SMART)
  val aiSpeedMode: StateFlow<AiSpeedMode> = _aiSpeedMode.asStateFlow()

  private val _aiContextTitle = MutableStateFlow<String?>(null)
  val aiContextTitle: StateFlow<String?> = _aiContextTitle.asStateFlow()

  private val _aiContextPlatform = MutableStateFlow<MediaPlatform?>(null)
  val aiContextPlatform: StateFlow<MediaPlatform?> = _aiContextPlatform.asStateFlow()

  private var lastAutoDetectedUrl: String? = null
  private var analysisJob: Job? = null
  private var aiChatJob: Job? = null

  init {
    if (!currentUserId.isNullOrBlank() && cloudRepo != null) {
      viewModelScope.launch { cloudRepo.ensureUserProfile() }
    }
  }

  fun onUrlInputChange(value: String) {
    _urlInput.value = value
  }

  fun onClearInput() {
    _urlInput.value = ""
    _activeBanner.value = null
    if (_analysisState.value !is AnalysisUiState.Loading) {
      _analysisState.value = AnalysisUiState.Idle
    }
  }

  fun dismissBanner() {
    _activeBanner.value = null
  }

  fun onWindowFocusClipboardCheck(clipboardText: String?) {
    if (!preferences.value.autoClipboardDetect) return
    val parsed = MediaUrlParser.extractFirstSupportedUrl(clipboardText) ?: return
    if (parsed.normalizedUrl == lastAutoDetectedUrl) return

    lastAutoDetectedUrl = parsed.normalizedUrl
    _urlInput.value = parsed.normalizedUrl
    _activeBanner.value =
      AutoDetectBanner(
        url = parsed.normalizedUrl,
        platform = parsed.platform,
        source = DetectionSource.CLIPBOARD_AUTO,
      )
    analyzeParsedUrl(parsed, DetectionSource.CLIPBOARD_AUTO)
  }

  fun onShareIntentReceived(sharedText: String?) {
    if (sharedText.isNullOrBlank()) return
    val parsed = MediaUrlParser.extractFirstSupportedUrl(sharedText)
    viewModelScope.launch { _events.emit(UiEvent.NavigateToHome) }

    if (parsed == null) {
      _urlInput.value = sharedText.trim()
      viewModelScope.launch {
        _events.emit(
          UiEvent.ShowSnackbar(
            "لینک معتبری از اینستاگرام، یوتیوب، آپارات، تیک‌تاک، X، پینترست یا روبیکا یافت نشد."
          )
        )
      }
      return
    }

    lastAutoDetectedUrl = parsed.normalizedUrl
    _urlInput.value = parsed.normalizedUrl
    _activeBanner.value =
      AutoDetectBanner(
        url = parsed.normalizedUrl,
        platform = parsed.platform,
        source = DetectionSource.SHARE_INTENT,
      )
    if (preferences.value.autoAnalyzeOnShare) {
      analyzeParsedUrl(parsed, DetectionSource.SHARE_INTENT)
    }
  }

  fun onPasteClipboardText(clipboardText: String?) {
    val parsed = MediaUrlParser.extractFirstSupportedUrl(clipboardText)
    if (parsed == null) {
      if (!clipboardText.isNullOrBlank()) {
        _urlInput.value = clipboardText.trim()
      }
      viewModelScope.launch {
        _events.emit(
          UiEvent.ShowSnackbar(
            "لینک معتبری از اینستاگرام، یوتیوب، آپارات، تیک‌تاک، X، پینترست یا روبیکا در کلیپ‌بورد پیدا نشد."
          )
        )
      }
      return
    }
    lastAutoDetectedUrl = parsed.normalizedUrl
    _urlInput.value = parsed.normalizedUrl
    _activeBanner.value =
      AutoDetectBanner(
        url = parsed.normalizedUrl,
        platform = parsed.platform,
        source = DetectionSource.MANUAL_PASTE,
      )
    analyzeParsedUrl(parsed, DetectionSource.MANUAL_PASTE)
  }

  fun onManualAnalyze() {
    val raw = _urlInput.value
    val parsed = MediaUrlParser.extractFirstSupportedUrl(raw)
    if (parsed == null) {
      _analysisState.value =
        AnalysisUiState.Error(
          message =
            "لطفاً یک لینک معتبر از اینستاگرام، یوتیوب، آپارات، تیک‌تاک، X، پینترست یا روبیکا وارد کنید.",
          url = raw,
        )
      return
    }
    lastAutoDetectedUrl = parsed.normalizedUrl
    _urlInput.value = parsed.normalizedUrl
    analyzeParsedUrl(parsed, DetectionSource.MANUAL_PASTE)
  }

  fun onReanalyzeFromCloudHistory(item: CloudHistoryItem) {
    val parsed = MediaUrlParser.extractFirstSupportedUrl(item.sourceUrl)
    viewModelScope.launch { _events.emit(UiEvent.NavigateToHome) }
    if (parsed != null) {
      lastAutoDetectedUrl = parsed.normalizedUrl
      _urlInput.value = parsed.normalizedUrl
      _activeBanner.value =
        AutoDetectBanner(
          url = parsed.normalizedUrl,
          platform = parsed.platform,
          source = DetectionSource.MANUAL_PASTE,
        )
      analyzeParsedUrl(parsed, DetectionSource.MANUAL_PASTE)
    }
  }

  fun onRetryAnalysis() {
    onManualAnalyze()
  }

  private fun analyzeParsedUrl(parsed: ParsedMediaUrl, source: DetectionSource) {
    analysisJob?.cancel()
    analysisJob =
      viewModelScope.launch {
        _analysisState.value =
          AnalysisUiState.Loading(
            url = parsed.normalizedUrl,
            platform = parsed.platform,
            source = source,
          )
        when (val result = extractorRepo.extract(parsed)) {
          is ExtractionResult.Success -> {
            _analysisState.value = AnalysisUiState.Success(result.media, source)
          }
          is ExtractionResult.Error -> {
            _analysisState.value = AnalysisUiState.Error(result.message, result.normalizedUrl)
          }
        }
      }
  }

  fun onStartDownload(media: ExtractedMedia, option: DownloadOption) {
    viewModelScope.launch {
      val cloudDocId =
        if (!currentUserId.isNullOrBlank() && cloudRepo != null) {
          cloudRepo
            .addHistoryItem(
              userId = currentUserId,
              media = media,
              option = option,
              status = DownloadStatus.QUEUED,
            )
            .getOrNull()
        } else {
          null
        }

      runCatching {
          downloadRepo.enqueueDownload(
            media = media,
            option = option,
            wifiOnly = preferences.value.wifiOnlyDownload,
            cloudDocId = cloudDocId,
          )
        }
        .onSuccess {
          val msg =
            if (cloudDocId != null) "دانلود «${option.qualityLabel}» شروع و در سابقه ذخیره شد."
            else "دانلود «${option.qualityLabel}» شروع شد."
          _events.emit(UiEvent.ShowSnackbar(msg))
        }
        .onFailure { err ->
          if (cloudDocId != null && !currentUserId.isNullOrBlank() && cloudRepo != null) {
            cloudRepo.updateHistoryStatus(currentUserId, cloudDocId, DownloadStatus.FAILED)
          }
          _events.emit(
            UiEvent.ShowSnackbar("خطا در شروع دانلود: ${err.localizedMessage ?: "نامشخص"}")
          )
        }
    }
  }

  fun onCancelOrDeleteDownload(record: DownloadRecordEntity) {
    viewModelScope.launch { downloadRepo.cancelOrDelete(record) }
  }

  fun onClearFinishedDownloads() {
    viewModelScope.launch { downloadRepo.clearFinished() }
  }

  fun onDeleteCloudHistory(item: CloudHistoryItem) {
    val uid = currentUserId ?: return
    val repo = cloudRepo ?: return
    viewModelScope.launch {
      repo.deleteHistoryItem(uid, item.id).onFailure {
        _events.emit(UiEvent.ShowSnackbar("خطا در حذف از سابقه ابری."))
      }
    }
  }

  fun onOpenFile(record: DownloadRecordEntity) {
    if (!downloadRepo.openDownloadedFile(record)) {
      viewModelScope.launch {
        _events.emit(
          UiEvent.ShowSnackbar("برنامه‌ای برای باز کردن این نوع فایل یافت نشد یا فایل حذف شده است.")
        )
      }
    }
  }

  fun onShareFile(record: DownloadRecordEntity) {
    if (!downloadRepo.shareDownloadedFile(record)) {
      viewModelScope.launch {
        _events.emit(UiEvent.ShowSnackbar("امکان اشتراک‌گذاری این فایل وجود ندارد."))
      }
    }
  }

  fun onSelectFilter(filter: DownloadFilter) {
    _selectedFilter.value = filter
  }

  fun setAutoClipboardDetect(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setAutoClipboardDetect(enabled) }
  }

  fun setAutoAnalyzeOnShare(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setAutoAnalyzeOnShare(enabled) }
  }

  fun setWifiOnlyDownload(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setWifiOnlyDownload(enabled) }
  }

  fun setThemeMode(themeMode: AppThemeMode) {
    viewModelScope.launch { prefsRepo.setThemeMode(themeMode) }
  }

  fun openAiAssistant(contextTitle: String? = null, platform: MediaPlatform? = null) {
    _aiContextTitle.value = contextTitle?.takeIf { it.isNotBlank() }
    _aiContextPlatform.value = platform
    _isAiSheetOpen.value = true
  }

  fun closeAiAssistant() {
    _isAiSheetOpen.value = false
  }

  fun setAiSpeedMode(mode: AiSpeedMode) {
    _aiSpeedMode.value = mode
  }

  fun clearAiChat() {
    aiChatJob?.cancel()
    aiChatJob = null
    aiContentHistory.clear()
    _aiMessages.value = emptyList()
    _aiStatus.value = AiChatStatus.Idle
  }

  fun sendAiMessage(userText: String, userImage: Bitmap?) {
    val cleanText = userText.trim()
    if (cleanText.isEmpty() && userImage == null) return
    val currentStatus = _aiStatus.value
    if (currentStatus is AiChatStatus.Loading || currentStatus is AiChatStatus.Streaming) return

    val finalText =
      cleanText.ifEmpty { "این تصویر را تحلیل کن و یک کپشن جذاب به همراه هشتگ فارسی پیشنهاد بده." }
    val userMsg = AiChatMessage(isUser = true, text = finalText, attachedImage = userImage)
    _aiMessages.value = _aiMessages.value + userMsg
    _aiStatus.value = AiChatStatus.Loading

    val historySnapshot = aiContentHistory.toList()
    val mode = _aiSpeedMode.value
    val activeTitle = _aiContextTitle.value
    val activePlatform = _aiContextPlatform.value
    val promptWithContext =
      if (aiContentHistory.isEmpty() && !activeTitle.isNullOrBlank()) {
        val platformName =
          when (activePlatform) {
            MediaPlatform.YOUTUBE -> "یوتیوب"
            MediaPlatform.INSTAGRAM -> "اینستاگرام"
            MediaPlatform.APARAT -> "آپارات"
            MediaPlatform.TIKTOK -> "تیک‌تاک"
            MediaPlatform.TWITTER_X -> "X"
            MediaPlatform.PINTEREST -> "پینترست"
            MediaPlatform.RUBIKA -> "روبیکا"
            null -> null
          }
        val platformLabel = platformName?.let { " در $it" }.orEmpty()
        "[زمینه محتوا$platformLabel: $activeTitle]\n\n$finalText"
      } else {
        finalText
      }

    aiChatJob?.cancel()
    aiChatJob =
      viewModelScope.launch {
        try {
          val userContent = aiAssistant.buildUserContent(promptWithContext, userImage)
          val reply =
            aiAssistant.streamReply(
              history = historySnapshot,
              userContent = userContent,
              speedMode = mode,
              onLoadingStart = { _aiStatus.value = AiChatStatus.Loading },
              onStreamChunk = { partial -> _aiStatus.value = AiChatStatus.Streaming(partial) },
            )
          aiContentHistory.add(userContent)
          aiContentHistory.add(content("model") { text(reply) })
          _aiMessages.value = _aiMessages.value + AiChatMessage(isUser = false, text = reply)
          _aiStatus.value = AiChatStatus.Idle
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w("MainVM", "AI assistant reply failed", e)
          _aiStatus.value = AiChatStatus.Error(AiCreatorAssistant.formatAiError(e))
        }
      }
  }
}
