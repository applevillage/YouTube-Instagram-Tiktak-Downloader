package com.example

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.data.cloud.CloudHistoryRepository
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.domain.model.DownloadStatus
import com.example.ui.MainViewModel
import com.example.ui.UiEvent
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutFromGoogle
import com.example.ui.components.AiAssistantSheet
import com.example.ui.components.StudioLaunchOverlay
import com.example.ui.navigation.DownloadsRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.DrDownloaderTheme
import com.example.ui.theme.isEffectiveDarkTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {

  private var pendingShareText by mutableStateOf<String?>(null)
  private var focusTriggerCount by mutableStateOf(0)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    enableEdgeToEdge()
    extractIncomingIntent(intent)

    setContent {
      val appPrefsRepo = remember { UserPreferencesRepository(applicationContext) }
      val rootPreferences by
        appPrefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = UserPreferences())
      val isDarkTheme = isEffectiveDarkTheme(rootPreferences.themeMode)
      var showLaunchSplash by remember { mutableStateOf(pendingShareText.isNullOrBlank()) }
      val currentUser by
        Firebase.auth
          .authStateFlow()
          .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

      val context = LocalContext.current
      val scope = rememberCoroutineScope()
      val credentialManager = remember { CredentialManager.create(context) }

      val effectiveDarkSystemBars = isDarkTheme || showLaunchSplash
      LaunchedEffect(effectiveDarkSystemBars) {
        if (effectiveDarkSystemBars) {
          enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
          )
        } else {
          enableEdgeToEdge(
            statusBarStyle =
              SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle =
              SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
          )
        }
      }

      LaunchedEffect(Unit) {
        attemptAutoSignIn(
          context = context,
          credentialManager = credentialManager,
          scope = scope,
          onAuthSuccess = {},
          onUnauthenticated = {},
        )
      }

      DrDownloaderTheme(darkTheme = isDarkTheme) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          Box(modifier = Modifier.fillMaxSize()) {
            val sessionKey = currentUser?.uid ?: "guest"
            key(sessionKey) {
              AppSessionContent(
                user = currentUser,
                prefsRepo = appPrefsRepo,
                isDarkTheme = isDarkTheme,
                pendingShareText = pendingShareText,
                onConsumePendingShare = { pendingShareText = null },
                focusTriggerCount = focusTriggerCount,
                readClipboard = { readClipboardText() },
              )
            }

            AnimatedVisibility(
              visible = showLaunchSplash && pendingShareText.isNullOrBlank(),
              exit =
                fadeOut(animationSpec = tween(durationMillis = 420)) +
                  scaleOut(targetScale = 1.04f, animationSpec = tween(durationMillis = 420)),
            ) {
              StudioLaunchOverlay(onFinished = { showLaunchSplash = false })
            }
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractIncomingIntent(intent)
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) {
      focusTriggerCount++
    }
  }

  private fun extractIncomingIntent(intent: Intent?) {
    if (intent == null) return
    if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
      val sharedText =
        intent.getStringExtra(Intent.EXTRA_TEXT)
          ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
      if (!sharedText.isNullOrBlank()) {
        pendingShareText = sharedText
        intent.removeExtra(Intent.EXTRA_TEXT)
      }
    }
  }

  private fun readClipboardText(): String? {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    if (!clipboard.hasPrimaryClip()) return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0)?.coerceToText(this)?.toString()
  }
}

private data class NavTabItem(
  val route: Any,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

@Composable
private fun AppSessionContent(
  user: FirebaseUser?,
  prefsRepo: UserPreferencesRepository,
  isDarkTheme: Boolean,
  pendingShareText: String?,
  onConsumePendingShare: () -> Unit,
  focusTriggerCount: Int,
  readClipboard: () -> String?,
) {
  val sessionKey = user?.uid ?: "guest"
  val viewModel: MainViewModel =
    viewModel(
      key = sessionKey,
      factory =
        viewModelFactory {
          initializer {
            val app =
              checkNotNull(this[APPLICATION_KEY]) {
                "APPLICATION_KEY missing from CreationExtras"
              }
            val cloudRepo =
              if (user != null) {
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CloudHistoryRepository(db)
              } else {
                null
              }
            MainViewModel(
              appContext = app,
              currentUserId = user?.uid,
              cloudRepo = cloudRepo,
              prefsRepo = prefsRepo,
            )
          }
        },
    )

  LaunchedEffect(pendingShareText) {
    val text = pendingShareText
    if (!text.isNullOrBlank()) {
      viewModel.onShareIntentReceived(text)
      onConsumePendingShare()
    }
  }

  LaunchedEffect(focusTriggerCount) {
    if (focusTriggerCount > 0) {
      viewModel.onWindowFocusClipboardCheck(readClipboard())
    }
  }

  DrDownloaderApp(
    user = user,
    viewModel = viewModel,
    isDarkTheme = isDarkTheme,
    readClipboard = readClipboard,
  )
}

@Composable
fun DrDownloaderApp(
  user: FirebaseUser?,
  viewModel: MainViewModel,
  isDarkTheme: Boolean,
  readClipboard: () -> String?,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember { CredentialManager.create(context) }
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }

  val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
  val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
  val activeBanner by viewModel.activeBanner.collectAsStateWithLifecycle()
  val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
  val filteredDownloads by viewModel.filteredDownloads.collectAsStateWithLifecycle()
  val cloudHistoryState by viewModel.cloudHistoryState.collectAsStateWithLifecycle()
  val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
  val preferences by viewModel.preferences.collectAsStateWithLifecycle()

  val isAiSheetOpen by viewModel.isAiSheetOpen.collectAsStateWithLifecycle()
  val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
  val aiStatus by viewModel.aiStatus.collectAsStateWithLifecycle()
  val aiSpeedMode by viewModel.aiSpeedMode.collectAsStateWithLifecycle()
  val aiContextTitle by viewModel.aiContextTitle.collectAsStateWithLifecycle()
  val aiContextPlatform by viewModel.aiContextPlatform.collectAsStateWithLifecycle()

  val activeDownloadCount =
    allDownloads.count {
      it.status == DownloadStatus.QUEUED ||
        it.status == DownloadStatus.RUNNING ||
        it.status == DownloadStatus.PAUSED
    }

  LaunchedEffect(Unit) {
    viewModel.events.collect { event ->
      when (event) {
        is UiEvent.ShowSnackbar -> snackbarHostState.showSnackbar(event.message)
        UiEvent.NavigateToHome -> {
          navController.navigate(HomeRoute) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
          }
        }
      }
    }
  }

  val navItems =
    listOf(
      NavTabItem(
        route = HomeRoute,
        label = "خانه",
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_home",
      ),
      NavTabItem(
        route = DownloadsRoute,
        label = "دانلودها",
        selectedIcon = Icons.Rounded.DownloadForOffline,
        unselectedIcon = Icons.Outlined.DownloadForOffline,
        testTag = "nav_downloads",
      ),
      NavTabItem(
        route = SettingsRoute,
        label = "تنظیمات",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings",
      ),
    )

  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = backStackEntry?.destination

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useRail) {
          NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            navItems.forEach { item ->
              val selected =
                when (item.route) {
                  is HomeRoute -> currentDestination?.hasRoute<HomeRoute>() == true
                  is DownloadsRoute -> currentDestination?.hasRoute<DownloadsRoute>() == true
                  is SettingsRoute -> currentDestination?.hasRoute<SettingsRoute>() == true
                  else -> false
                }
              NavigationBarItem(
                selected = selected,
                onClick = {
                  navController.navigate(item.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                  }
                },
                icon = {
                  if (item.route is DownloadsRoute && activeDownloadCount > 0) {
                    BadgedBox(badge = { Badge { Text("$activeDownloadCount") } }) {
                      Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                      )
                    }
                  } else {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = item.label,
                    )
                  }
                },
                label = { Text(item.label) },
                modifier = Modifier.testTag(item.testTag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail(
            modifier = Modifier.fillMaxHeight(),
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            navItems.forEach { item ->
              val selected =
                when (item.route) {
                  is HomeRoute -> currentDestination?.hasRoute<HomeRoute>() == true
                  is DownloadsRoute -> currentDestination?.hasRoute<DownloadsRoute>() == true
                  is SettingsRoute -> currentDestination?.hasRoute<SettingsRoute>() == true
                  else -> false
                }
              NavigationRailItem(
                selected = selected,
                onClick = {
                  navController.navigate(item.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                  }
                },
                icon = {
                  if (item.route is DownloadsRoute && activeDownloadCount > 0) {
                    BadgedBox(badge = { Badge { Text("$activeDownloadCount") } }) {
                      Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                      )
                    }
                  } else {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = item.label,
                    )
                  }
                },
                label = { Text(item.label) },
                modifier = Modifier.testTag(item.testTag),
              )
            }
          }
        }

        val toggleTheme: () -> Unit = {
          viewModel.setThemeMode(if (isDarkTheme) AppThemeMode.LIGHT else AppThemeMode.DARK)
        }

        NavHost(
          navController = navController,
          startDestination = HomeRoute,
          modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
          composable<HomeRoute> {
            HomeScreen(
              urlInput = urlInput,
              analysisState = analysisState,
              activeBanner = activeBanner,
              autoClipboardEnabled = preferences.autoClipboardDetect,
              isDarkTheme = isDarkTheme,
              onToggleTheme = toggleTheme,
              downloads = allDownloads,
              onUrlChange = viewModel::onUrlInputChange,
              onClearUrl = viewModel::onClearInput,
              onPasteClick = { viewModel.onPasteClipboardText(readClipboard()) },
              onAnalyzeClick = viewModel::onManualAnalyze,
              onRetryClick = viewModel::onRetryAnalysis,
              onDismissBanner = viewModel::dismissBanner,
              onDownloadOptionClick = viewModel::onStartDownload,
              onOpenExistingRecord = viewModel::onOpenFile,
              onOpenAiAssistant = viewModel::openAiAssistant,
            )
          }

          composable<DownloadsRoute> {
            DownloadsScreen(
              downloads = filteredDownloads,
              allDownloadsCount = allDownloads.size,
              completedDownloadsCount =
                allDownloads.count { it.status == DownloadStatus.COMPLETED },
              cloudHistoryState = cloudHistoryState,
              selectedFilter = selectedFilter,
              isDarkTheme = isDarkTheme,
              onToggleTheme = toggleTheme,
              onSelectFilter = viewModel::onSelectFilter,
              onOpenFile = viewModel::onOpenFile,
              onShareFile = viewModel::onShareFile,
              onDeleteRecord = viewModel::onCancelOrDeleteDownload,
              onClearFinished = viewModel::onClearFinishedDownloads,
              onReanalyzeCloudItem = viewModel::onReanalyzeFromCloudHistory,
              onDeleteCloudItem = viewModel::onDeleteCloudHistory,
            )
          }

          composable<SettingsRoute> {
            SettingsScreen(
              isSignedIn = user != null,
              userDisplayName =
                user?.displayName?.takeIf { it.isNotBlank() }
                  ?: user?.email?.substringBefore("@")
                  ?: "کاربر دکتر دانلودر",
              userEmail = user?.email,
              userPhotoUrl = user?.photoUrl?.toString(),
              preferences = preferences,
              isDarkTheme = isDarkTheme,
              onToggleTheme = toggleTheme,
              onToggleAutoClipboard = viewModel::setAutoClipboardDetect,
              onToggleAutoShare = viewModel::setAutoAnalyzeOnShare,
              onToggleWifiOnly = viewModel::setWifiOnlyDownload,
              onSignOutClick = {
                signOutFromGoogle(credentialManager = credentialManager, scope = scope)
              },
            )
          }
        }
      }
    }

    if (isAiSheetOpen) {
      AiAssistantSheet(
        messages = aiMessages,
        status = aiStatus,
        speedMode = aiSpeedMode,
        contextTitle = aiContextTitle,
        contextPlatform = aiContextPlatform,
        onSelectSpeedMode = viewModel::setAiSpeedMode,
        onSendMessage = viewModel::sendAiMessage,
        onClearChat = viewModel::clearAiChat,
        onDismiss = viewModel::closeAiAssistant,
      )
    }
  }
}
