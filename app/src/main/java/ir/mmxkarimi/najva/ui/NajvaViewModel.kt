package ir.mmxkarimi.najva.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.mmxkarimi.najva.data.KeyboardSetupHelper
import ir.mmxkarimi.najva.data.KeyboardSetupState
import ir.mmxkarimi.najva.data.NajvaPreferences
import ir.mmxkarimi.najva.data.NajvaPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NajvaSettingsUiState(
    val preferences: NajvaPreferences = NajvaPreferences(),
    val keyboardSetup: KeyboardSetupState = KeyboardSetupState(),
    val hasMicPermission: Boolean = false,
)

class NajvaViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = NajvaPreferencesRepository(application.applicationContext)
    private val keyboardSetupState = MutableStateFlow(
        KeyboardSetupHelper.readState(application.applicationContext)
    )
    private val micPermissionState = MutableStateFlow(readMicPermission(application))

    val uiState: StateFlow<NajvaSettingsUiState> = combine(
        repository.preferences,
        keyboardSetupState,
        micPermissionState,
    ) { prefs, setup, hasMic ->
        NajvaSettingsUiState(
            preferences = prefs,
            keyboardSetup = setup,
            hasMicPermission = hasMic,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NajvaSettingsUiState(
            keyboardSetup = keyboardSetupState.value,
            hasMicPermission = micPermissionState.value,
        ),
    )

    fun refreshKeyboardStatus() {
        val app = getApplication<Application>()
        keyboardSetupState.value = KeyboardSetupHelper.readState(app)
        micPermissionState.value = readMicPermission(app)
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHapticsEnabled(enabled)
        }
    }

    private fun readMicPermission(app: Application): Boolean =
        ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
}
