package com.example.ime

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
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
import com.example.asr.NajvaSpeechEngine
import com.example.data.KeyboardSetupHelper
import com.example.data.NajvaPreferences
import com.example.data.NajvaPreferencesRepository
import com.example.data.SttLanguage
import com.example.ui.theme.NajvaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Real Android InputMethodService presenting Najva's Material 3 Expressive voice input bar
 * backed by on-device `tinyasr` + `tinylid` + Silero VAD.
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
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var preferencesRepository: NajvaPreferencesRepository
    private lateinit var speechEngine: NajvaSpeechEngine

    private var currentPrefs by mutableStateOf(NajvaPreferences())
    private var trayState by mutableStateOf<VoiceTrayState>(VoiceTrayState.Idle)
    private var detectedLanguage by mutableStateOf<SttLanguage?>(null)
    private var amplitude by mutableFloatStateOf(0f)
    private var isSwitchingInputMethod = false
    private var hasActiveComposing = false
    private var composingLeadingSpace = false

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private val speechListener = object : NajvaSpeechEngine.Listener {
        override fun onLoadingModels() {
            mainHandler.post {
                trayState = VoiceTrayState.Loading
            }
        }

        override fun onListeningStarted() {
            mainHandler.post {
                trayState = VoiceTrayState.Listening
            }
        }

        override fun onDetectedLanguage(language: SttLanguage) {
            mainHandler.post {
                detectedLanguage = language
            }
        }

        override fun onAmplitude(amplitude: Float) {
            mainHandler.post {
                this@NajvaInputMethodService.amplitude = amplitude
            }
        }

        override fun onPartial(text: String) {
            mainHandler.post {
                applyPartialText(text)
            }
        }

        override fun onCommit(text: String) {
            mainHandler.post {
                applyCommittedText(text)
            }
        }

        override fun onStopped() {
            mainHandler.post {
                amplitude = 0f
                if (trayState !is VoiceTrayState.Error && trayState !is VoiceTrayState.PermissionRequired) {
                    trayState = VoiceTrayState.Idle
                }
                finishComposingIfNeeded()
            }
        }

        override fun onError(message: String) {
            mainHandler.post {
                amplitude = 0f
                trayState = VoiceTrayState.Error(message)
                finishComposingIfNeeded()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        preferencesRepository = NajvaPreferencesRepository(applicationContext)
        speechEngine = NajvaSpeechEngine(applicationContext)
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
                        detectedLanguage = detectedLanguage,
                        trayState = trayState,
                        amplitude = amplitude,
                        hapticsEnabled = currentPrefs.hapticsEnabled,
                        onToggleListening = { handleToggleListening() },
                        onSelectLanguage = { selected -> handleSelectLanguage(selected) },
                        onSwitchKeyboard = {
                            speechEngine.stop(flush = true)
                            switchToNextIme(fallbackToPicker = true)
                        },
                        onOpenSettings = {
                            speechEngine.stop(flush = true)
                            openSettingsActivity(requestMicPermission = false)
                        },
                        onBackspace = { performBackspace() },
                        onDone = {
                            speechEngine.stop(flush = true)
                            performDoneAction()
                        },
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
        if (trayState is VoiceTrayState.PermissionRequired && hasMicPermission()) {
            trayState = VoiceTrayState.Idle
        }
    }

    override fun onWindowHidden() {
        speechEngine.stop(flush = true)
        detectedLanguage = null
        amplitude = 0f
        trayState = VoiceTrayState.Idle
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
        speechEngine.stop(flush = true)
        detectedLanguage = null
        amplitude = 0f
        trayState = VoiceTrayState.Idle
        super.onFinishInput()
    }

    override fun onDestroy() {
        speechEngine.release()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun handleToggleListening() {
        if (trayState is VoiceTrayState.Listening || trayState is VoiceTrayState.Loading) {
            speechEngine.stop(flush = true)
            return
        }
        if (!hasMicPermission()) {
            trayState = VoiceTrayState.PermissionRequired
            openSettingsActivity(requestMicPermission = true)
            return
        }
        detectedLanguage = null
        trayState = VoiceTrayState.Loading
        speechEngine.start(currentPrefs.sttLanguage, speechListener)
    }

    private fun handleSelectLanguage(selected: SttLanguage) {
        if (selected == currentPrefs.sttLanguage) return
        val wasListening = trayState is VoiceTrayState.Listening || trayState is VoiceTrayState.Loading
        if (wasListening) {
            speechEngine.stop(flush = true)
        }
        detectedLanguage = null
        serviceScope.launch {
            preferencesRepository.setLanguage(selected)
        }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun openSettingsActivity(requestMicPermission: Boolean) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (requestMicPermission) {
                putExtra(MainActivity.EXTRA_REQUEST_MIC_PERMISSION, true)
            }
        }
        runCatching { startActivity(intent) }
    }

    private fun applyPartialText(rawText: String) {
        val connection = currentInputConnection ?: return
        if (rawText.isEmpty()) {
            if (hasActiveComposing) {
                connection.setComposingText("", 1)
                hasActiveComposing = false
                composingLeadingSpace = false
            }
            return
        }
        if (!hasActiveComposing) {
            composingLeadingSpace = needsLeadingSpace(rawText)
        }
        val textToSet = if (composingLeadingSpace) " $rawText" else rawText
        connection.setComposingText(textToSet, 1)
        hasActiveComposing = true
    }

    private fun applyCommittedText(rawText: String) {
        val connection = currentInputConnection ?: return
        if (rawText.isEmpty()) return
        val addSpace = if (hasActiveComposing) composingLeadingSpace else needsLeadingSpace(rawText)
        val textToCommit = if (addSpace) " $rawText" else rawText
        connection.commitText(textToCommit, 1)
        hasActiveComposing = false
        composingLeadingSpace = false
    }

    private fun finishComposingIfNeeded() {
        if (hasActiveComposing) {
            currentInputConnection?.finishComposingText()
            hasActiveComposing = false
            composingLeadingSpace = false
        }
    }

    private fun needsLeadingSpace(nextText: String): Boolean {
        val first = nextText.firstOrNull() ?: return false
        if (first.isWhitespace() || first in LEADING_NO_SPACE_PUNCT) return false
        val before = currentInputConnection?.getTextBeforeCursor(1, 0) ?: return false
        if (before.isEmpty()) return false
        return !before.last().isWhitespace()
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
        finishComposingIfNeeded()
        val editorAction = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
            ?: EditorInfo.IME_ACTION_NONE
        if (editorAction != EditorInfo.IME_ACTION_NONE && editorAction != EditorInfo.IME_ACTION_UNSPECIFIED) {
            val handled = connection.performEditorAction(editorAction)
            if (handled) return
        }
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }

    private companion object {
        const val LEADING_NO_SPACE_PUNCT = ".,?!;:،؛؟)]}"
    }
}
