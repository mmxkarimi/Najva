package com.example.ime

import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.data.KeyboardSetupHelper
import com.example.data.NajvaPreferences
import com.example.data.NajvaPreferencesRepository
import com.example.ui.theme.NajvaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Real Android InputMethodService presenting Najva's Material 3 Expressive voice input bar.
 * This preview build hosts the interactive UI mockup (no microphone capture or STT backend).
 */
class NajvaInputMethodService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var preferencesRepository: NajvaPreferencesRepository

    private var currentPrefs by mutableStateOf(NajvaPreferences())
    private var isListeningMockup by mutableStateOf(false)
    private var isSwitchingInputMethod = false

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        preferencesRepository = NajvaPreferencesRepository(applicationContext)
        serviceScope.launch {
            preferencesRepository.preferences.collectLatest { prefs ->
                currentPrefs = prefs
            }
        }
    }

    override fun onCreateInputView(): View {
        // Attach Compose tree owners to the IME window decorView so Recomposer finds them reliably.
        window?.window?.decorView?.let { decorView ->
            decorView.setViewTreeLifecycleOwner(this)
            decorView.setViewTreeViewModelStoreOwner(this)
            decorView.setViewTreeSavedStateRegistryOwner(this)
        }

        return ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@NajvaInputMethodService)
            setViewTreeViewModelStoreOwner(this@NajvaInputMethodService)
            setViewTreeSavedStateRegistryOwner(this@NajvaInputMethodService)

            setContent {
                NajvaTheme {
                    VoiceKeyboardTray(
                        activeLanguage = currentPrefs.sttLanguage,
                        isListening = isListeningMockup,
                        hapticsEnabled = currentPrefs.hapticsEnabled,
                        onToggleListening = {
                            isListeningMockup = !isListeningMockup
                        },
                        onToggleLanguage = {
                            serviceScope.launch {
                                preferencesRepository.toggleLanguage()
                            }
                        },
                        onSwitchKeyboard = {
                            switchToNextIme(fallbackToPicker = true)
                        },
                        onOpenSettings = {
                            val intent = Intent(this@NajvaInputMethodService, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                            runCatching { startActivity(intent) }
                        },
                        onBackspace = { performBackspace() },
                        onDone = { performDoneAction() },
                    )
                }
            }
        }
    }

    override fun onWindowShown() {
        isSwitchingInputMethod = false
        super.onWindowShown()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onWindowHidden() {
        isListeningMockup = false
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.onWindowHidden()

        val alreadySwitching = isSwitchingInputMethod
        isSwitchingInputMethod = false
        if (!alreadySwitching && KeyboardSetupHelper.isSelected(this)) {
            switchToNextIme(fallbackToPicker = false)
        }
    }

    override fun onFinishInput() {
        isListeningMockup = false
        super.onFinishInput()
    }

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun switchToNextIme(fallbackToPicker: Boolean): Boolean {
        isSwitchingInputMethod = true
        val switched = runCatching { switchToNextInputMethod(false) }.getOrDefault(false)
        if (!switched) {
            isSwitchingInputMethod = false
            if (fallbackToPicker) {
                val imm = getSystemService(InputMethodManager::class.java)
                imm?.showInputMethodPicker()
            }
        }
        return switched
    }

    private fun performBackspace() {
        val connection = currentInputConnection ?: return
        val selectedText = connection.getSelectedText(0)
        if (!selectedText.isNullOrEmpty()) {
            connection.commitText("", 1)
        } else {
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
        }
    }

    private fun performDoneAction() {
        val connection = currentInputConnection ?: return
        val editorAction = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
            ?: EditorInfo.IME_ACTION_NONE
        if (editorAction != EditorInfo.IME_ACTION_NONE && editorAction != EditorInfo.IME_ACTION_UNSPECIFIED) {
            val handled = connection.performEditorAction(editorAction)
            if (handled) return
        }
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }
}
