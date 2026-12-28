package ir.mmxkarimi.najva.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.najvaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "najva_preferences"
)

enum class SttLanguage(
    val code: String,
    val displayName: String,
    val isRtl: Boolean,
) {
    AUTO(
        code = "auto",
        displayName = "Auto",
        isRtl = false,
    ),
    ENGLISH(
        code = "en",
        displayName = "English",
        isRtl = false,
    ),
    PERSIAN(
        code = "fa",
        displayName = "فارسی",
        isRtl = true,
    );

    fun toggled(): SttLanguage = when (this) {
        AUTO -> ENGLISH
        ENGLISH -> PERSIAN
        PERSIAN -> AUTO
    }

    companion object {
        fun fromCode(code: String?): SttLanguage? = entries.firstOrNull { it.code == code }

        fun systemDefault(): SttLanguage = AUTO
    }
}

data class NajvaPreferences(
    val sttLanguage: SttLanguage = SttLanguage.systemDefault(),
    val hapticsEnabled: Boolean = true,
)

class NajvaPreferencesRepository(private val context: Context) {

    private object Keys {
        val STT_LANGUAGE = stringPreferencesKey("stt_language")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    }

    val preferences: Flow<NajvaPreferences> = context.najvaDataStore.data.map { prefs ->
        val language = SttLanguage.fromCode(prefs[Keys.STT_LANGUAGE]) ?: SttLanguage.systemDefault()
        val haptics = prefs[Keys.HAPTICS_ENABLED] ?: true
        NajvaPreferences(
            sttLanguage = language,
            hapticsEnabled = haptics,
        )
    }

    suspend fun setLanguage(language: SttLanguage) {
        context.najvaDataStore.edit { prefs ->
            prefs[Keys.STT_LANGUAGE] = language.code
        }
    }

    suspend fun toggleLanguage(): SttLanguage {
        var next = SttLanguage.systemDefault()
        context.najvaDataStore.edit { prefs ->
            val current = SttLanguage.fromCode(prefs[Keys.STT_LANGUAGE]) ?: SttLanguage.systemDefault()
            next = current.toggled()
            prefs[Keys.STT_LANGUAGE] = next.code
        }
        return next
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.najvaDataStore.edit { prefs ->
            prefs[Keys.HAPTICS_ENABLED] = enabled
        }
    }
}
