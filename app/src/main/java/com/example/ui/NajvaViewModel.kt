package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.KeyboardSetupHelper
import com.example.data.KeyboardSetupState
import com.example.data.NajvaPreferences
import com.example.data.NajvaPreferencesRepository
import com.example.data.SttLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NajvaSettingsUiState(
    val preferences: NajvaPreferences = NajvaPreferences(),
    val keyboardSetup: KeyboardSetupState = KeyboardSetupState(),
)

class NajvaViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = NajvaPreferencesRepository(application.applicationContext)
    private val keyboardSetupState = MutableStateFlow(
        KeyboardSetupHelper.readState(application.applicationContext)
    )

    val uiState: StateFlow<NajvaSettingsUiState> = combine(
        repository.preferences,
        keyboardSetupState,
    ) { prefs, setup ->
        NajvaSettingsUiState(
            preferences = prefs,
            keyboardSetup = setup,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NajvaSettingsUiState(keyboardSetup = keyboardSetupState.value),
    )

    fun refreshKeyboardStatus() {
        keyboardSetupState.value = KeyboardSetupHelper.readState(getApplication())
    }

    fun selectLanguage(language: SttLanguage) {
        viewModelScope.launch {
            repository.setLanguage(language)
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHapticsEnabled(enabled)
        }
    }
}
