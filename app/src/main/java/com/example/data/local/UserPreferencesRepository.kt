package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppFontStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "dr_settings")

data class UserPreferences(
  val autoClipboardDetect: Boolean = true,
  val autoAnalyzeOnShare: Boolean = true,
  val wifiOnlyDownload: Boolean = false,
  val fontStyle: AppFontStyle = AppFontStyle.VAZIR_AND_SANS,
)

class UserPreferencesRepository(private val context: Context) {

  private object Keys {
    val AUTO_CLIPBOARD = booleanPreferencesKey("auto_clipboard_detect")
    val AUTO_ANALYZE_SHARE = booleanPreferencesKey("auto_analyze_share")
    val WIFI_ONLY = booleanPreferencesKey("wifi_only_download")
    val FONT_STYLE = stringPreferencesKey("app_font_style")
  }

  val preferencesFlow: Flow<UserPreferences> =
    context.dataStore.data.map { prefs ->
      val fontName = prefs[Keys.FONT_STYLE]
      val fontStyle =
        AppFontStyle.entries.firstOrNull { it.name == fontName } ?: AppFontStyle.VAZIR_AND_SANS
      UserPreferences(
        autoClipboardDetect = prefs[Keys.AUTO_CLIPBOARD] ?: true,
        autoAnalyzeOnShare = prefs[Keys.AUTO_ANALYZE_SHARE] ?: true,
        wifiOnlyDownload = prefs[Keys.WIFI_ONLY] ?: false,
        fontStyle = fontStyle,
      )
    }

  suspend fun setAutoClipboardDetect(enabled: Boolean) {
    context.dataStore.edit { it[Keys.AUTO_CLIPBOARD] = enabled }
  }

  suspend fun setAutoAnalyzeOnShare(enabled: Boolean) {
    context.dataStore.edit { it[Keys.AUTO_ANALYZE_SHARE] = enabled }
  }

  suspend fun setWifiOnlyDownload(enabled: Boolean) {
    context.dataStore.edit { it[Keys.WIFI_ONLY] = enabled }
  }

  suspend fun setFontStyle(fontStyle: AppFontStyle) {
    context.dataStore.edit { it[Keys.FONT_STYLE] = fontStyle.name }
  }
}
