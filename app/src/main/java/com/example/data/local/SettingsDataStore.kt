package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "pubudu_settings")

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val SHOP_NAME = stringPreferencesKey("shop_name")
        val SHOP_SUBTITLE = stringPreferencesKey("shop_subtitle")
        val SHOP_ADDRESS = stringPreferencesKey("shop_address")
        val SHOP_PHONE = stringPreferencesKey("shop_phone")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            shopName = prefs[Keys.SHOP_NAME]?.takeIf { it.isNotBlank() } ?: "Galewela Pubudu Sweets House",
            shopSubtitle = prefs[Keys.SHOP_SUBTITLE]?.takeIf { it.isNotBlank() } ?: "Vehicle & Payment Management System",
            shopAddress = prefs[Keys.SHOP_ADDRESS] ?: "Galewela, Matale District, Sri Lanka",
            shopPhone = prefs[Keys.SHOP_PHONE] ?: "",
            themeMode = ThemeMode.fromName(prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name),
        )
    }

    suspend fun updateSettings(settings: AppSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SHOP_NAME] = settings.shopName.trim().ifBlank { "Galewela Pubudu Sweets House" }
            prefs[Keys.SHOP_SUBTITLE] = settings.shopSubtitle.trim().ifBlank { "Vehicle & Payment Management System" }
            prefs[Keys.SHOP_ADDRESS] = settings.shopAddress.trim()
            prefs[Keys.SHOP_PHONE] = settings.shopPhone.trim()
            prefs[Keys.THEME_MODE] = settings.themeMode.name
        }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }
}
