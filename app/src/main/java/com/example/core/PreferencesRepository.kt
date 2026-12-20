package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.AssistantMode
import com.example.data.ResponseStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.abhiPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "abhi_ai_prefs"
)

enum class LanguagePreference(val code: String, val label: String) {
    AUTO("auto", "Auto (Hindi / English / Maithili)"),
    HINDI("hi-IN", "हिन्दी (Hindi)"),
    MAITHILI("mai-IN", "मैथिली (Maithili)"),
    ENGLISH("en-IN", "English")
}

data class UserSettings(
    val speechRate: Float = 1.0f,
    val languagePreference: LanguagePreference = LanguagePreference.AUTO,
    val continuousMode: Boolean = false,
    val autoSpeakReplies: Boolean = true,
    val darkTheme: Boolean = false,
    val memoryEnabled: Boolean = true,
    val assistantMode: AssistantMode = AssistantMode.GENERAL,
    val responseStyle: ResponseStyle = ResponseStyle.BALANCED
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val LANGUAGE = stringPreferencesKey("language_pref")
        val CONTINUOUS_MODE = booleanPreferencesKey("continuous_mode")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val ASSISTANT_MODE = stringPreferencesKey("assistant_mode")
        val RESPONSE_STYLE = stringPreferencesKey("response_style")
    }

    val settings: Flow<UserSettings> = context.abhiPreferencesDataStore.data.map { prefs ->
        val langCode = prefs[Keys.LANGUAGE] ?: LanguagePreference.AUTO.code
        UserSettings(
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.65f, 1.5f),
            languagePreference = LanguagePreference.entries.firstOrNull { it.code == langCode }
                ?: LanguagePreference.AUTO,
            continuousMode = prefs[Keys.CONTINUOUS_MODE] ?: false,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK] ?: true,
            darkTheme = prefs[Keys.DARK_THEME] ?: false,
            memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true,
            assistantMode = AssistantMode.fromId(prefs[Keys.ASSISTANT_MODE]),
            responseStyle = ResponseStyle.fromId(prefs[Keys.RESPONSE_STYLE])
        )
    }

    suspend fun setSpeechRate(rate: Float) {
        context.abhiPreferencesDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.65f, 1.5f) }
    }

    suspend fun setLanguagePreference(pref: LanguagePreference) {
        context.abhiPreferencesDataStore.edit { it[Keys.LANGUAGE] = pref.code }
    }

    suspend fun setContinuousMode(enabled: Boolean) {
        context.abhiPreferencesDataStore.edit { it[Keys.CONTINUOUS_MODE] = enabled }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.abhiPreferencesDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.abhiPreferencesDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setMemoryEnabled(enabled: Boolean) {
        context.abhiPreferencesDataStore.edit { it[Keys.MEMORY_ENABLED] = enabled }
    }

    suspend fun setAssistantMode(mode: AssistantMode) {
        context.abhiPreferencesDataStore.edit { it[Keys.ASSISTANT_MODE] = mode.id }
    }

    suspend fun setResponseStyle(style: ResponseStyle) {
        context.abhiPreferencesDataStore.edit { it[Keys.RESPONSE_STYLE] = style.id }
    }
}
