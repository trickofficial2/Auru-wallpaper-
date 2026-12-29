package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AuraWallsConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aurawalls_prefs"
)

class ThemePreferences(private val context: Context) {
    private val keyDarkMode = booleanPreferencesKey("dark_mode_enabled")
    private val keyHasSetTheme = booleanPreferencesKey("has_set_theme")

    // Persistent background AdMob counters
    private val keyDownloadCount = intPreferencesKey("ad_download_count")
    private val keyFavoritesSinceAd = intPreferencesKey("ad_favorites_since_last")
    private val keyGlobalClickCount = intPreferencesKey("ad_global_click_count")

    val themePreference: Flow<Boolean?> = context.settingsDataStore.data.map { prefs ->
        if (prefs[keyHasSetTheme] == true) prefs[keyDarkMode] else null
    }

    val downloadCount: Flow<Int> = context.settingsDataStore.data.map { prefs ->
        prefs[keyDownloadCount] ?: 0
    }

    val favoritesSinceAd: Flow<Int> = context.settingsDataStore.data.map { prefs ->
        prefs[keyFavoritesSinceAd] ?: 0
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[keyHasSetTheme] = true
            prefs[keyDarkMode] = enabled
        }
    }

    /**
     * Increments the background download counter and returns true every 5th download
     * (5, 10, 15, ...) to trigger a single interstitial ad.
     */
    suspend fun recordDownloadAndShouldShowAd(): Boolean {
        var shouldShow = false
        context.settingsDataStore.edit { prefs ->
            val next = (prefs[keyDownloadCount] ?: 0) + 1
            prefs[keyDownloadCount] = next
            shouldShow = next >= AuraWallsConfig.DOWNLOADS_PER_AD &&
                next % AuraWallsConfig.DOWNLOADS_PER_AD == 0
        }
        return shouldShow
    }

    /**
     * Increments the background favorite counter when adding a new favorite.
     * Users can favorite up to 10 freely; trying to add more triggers an interstitial ad
     * and resets the batch counter so the next 10 are free again.
     */
    suspend fun recordFavoriteAddAndShouldShowAd(): Boolean {
        var shouldShow = false
        context.settingsDataStore.edit { prefs ->
            val next = (prefs[keyFavoritesSinceAd] ?: 0) + 1
            if (next > AuraWallsConfig.FREE_FAVORITES_BEFORE_AD) {
                prefs[keyFavoritesSinceAd] = 0
                shouldShow = true
            } else {
                prefs[keyFavoritesSinceAd] = next
                shouldShow = false
            }
        }
        return shouldShow
    }

    /**
     * Increments the global tap/click counter across the entire app.
     * Returns true every 40th tap (40, 80, 120, ...) to trigger an interstitial ad.
     */
    suspend fun recordGlobalClickAndShouldShowAd(): Boolean {
        var shouldShow = false
        context.settingsDataStore.edit { prefs ->
            val next = (prefs[keyGlobalClickCount] ?: 0) + 1
            prefs[keyGlobalClickCount] = next
            shouldShow = next >= AuraWallsConfig.GLOBAL_CLICKS_PER_AD &&
                next % AuraWallsConfig.GLOBAL_CLICKS_PER_AD == 0
        }
        return shouldShow
    }
}
