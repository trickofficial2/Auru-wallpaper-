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
    private val keyLaunchCycle = intPreferencesKey("feed_launch_cycle")

    // Persistent background AdMob counters (preserved from existing app)
    private val keyDownloadCount = intPreferencesKey("ad_download_count")
    private val keyFavoritesSinceAd = intPreferencesKey("ad_favorites_since_last")
    private val keyGlobalClickCount = intPreferencesKey("ad_global_click_count")

    val themePreference: Flow<Boolean?> = context.settingsDataStore.data.map { prefs ->
        if (prefs[keyHasSetTheme] == true) prefs[keyDarkMode] else null
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[keyHasSetTheme] = true
            prefs[keyDarkMode] = enabled
        }
    }

    /**
     * Increments launch rotation index on every cold start so reopening the app
     * always pulls fresh API pages & query pools instead of repeating old wallpapers.
     */
    suspend fun incrementAndGetLaunchCycle(): Int {
        var nextCycle = 1
        context.settingsDataStore.edit { prefs ->
            nextCycle = ((prefs[keyLaunchCycle] ?: 0) + 1).mod(10_000)
            prefs[keyLaunchCycle] = nextCycle
        }
        return nextCycle
    }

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
