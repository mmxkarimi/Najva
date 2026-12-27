package com.example.data

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager

data class KeyboardSetupState(
    val isEnabled: Boolean = false,
    val isSelected: Boolean = false,
)

object KeyboardSetupHelper {

    private const val IME_SERVICE_CLASS = "com.example.ime.NajvaInputMethodService"

    fun readState(context: Context): KeyboardSetupState {
        val imm = context.getSystemService(InputMethodManager::class.java) ?: return KeyboardSetupState()
        val packageName = context.packageName

        val isEnabled = imm.enabledInputMethodList.any { info ->
            info.packageName == packageName && info.serviceName == IME_SERVICE_CLASS
        }

        return KeyboardSetupState(
            isEnabled = isEnabled,
            isSelected = isSelected(context),
        )
    }

    fun isSelected(context: Context): Boolean {
        val packageName = context.packageName
        val defaultIme = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.DEFAULT_INPUT_METHOD,
            )
        }.getOrNull().orEmpty()

        return defaultIme.startsWith("$packageName/") &&
            (defaultIme.endsWith(IME_SERVICE_CLASS) || defaultIme.endsWith("NajvaInputMethodService"))
    }

    fun openInputMethodSettings(context: Context) {
        val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun showInputMethodPicker(context: Context) {
        val imm = context.getSystemService(InputMethodManager::class.java)
        imm?.showInputMethodPicker()
    }
}
