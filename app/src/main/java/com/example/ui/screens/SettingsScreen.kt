package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.KeyboardSetupHelper
import com.example.data.KeyboardSetupState
import com.example.data.SttLanguage
import com.example.ui.NajvaSettingsUiState
import com.example.ui.components.ExpressiveGroupShapes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: NajvaSettingsUiState,
    onSelectLanguage: (SttLanguage) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val isDark = isSystemInDarkTheme()
    val screenBackground = if (isDark) {
        MaterialTheme.colorScheme.background
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val itemContainerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    val performSubtleTick = {
        if (uiState.preferences.hapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = screenBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = screenBackground,
                    scrolledContainerColor = screenBackground,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .testTag("settings_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(key = "subtitle") {
                    Text(
                        text = stringResource(R.string.settings_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 18.dp),
                    )
                }

                // Keyboard setup status
                item(key = "section_keyboard") {
                    SectionLabel(text = stringResource(R.string.section_keyboard_setup))
                }
                item(key = "keyboard_status") {
                    KeyboardSetupCard(
                        state = uiState.keyboardSetup,
                        containerColor = itemContainerColor,
                        onOpenSettings = {
                            performSubtleTick()
                            KeyboardSetupHelper.openInputMethodSettings(context)
                        },
                        onSelectKeyboard = {
                            performSubtleTick()
                            KeyboardSetupHelper.showInputMethodPicker(context)
                        },
                    )
                }

                item(key = "spacer_speech") {
                    Spacer(modifier = Modifier.height(22.dp))
                }

                // Speech input language choice
                item(key = "section_speech") {
                    SectionLabel(text = stringResource(R.string.section_speech_input))
                }
                item(key = "lang_en") {
                    LanguageOptionRow(
                        label = stringResource(R.string.language_english_label),
                        description = stringResource(R.string.language_english_desc),
                        selected = uiState.preferences.sttLanguage == SttLanguage.ENGLISH,
                        shape = ExpressiveGroupShapes.First,
                        containerColor = itemContainerColor,
                        testTag = "language_english_row",
                        onClick = {
                            if (uiState.preferences.sttLanguage != SttLanguage.ENGLISH) {
                                performSubtleTick()
                                onSelectLanguage(SttLanguage.ENGLISH)
                            }
                        },
                    )
                }
                item(key = "lang_fa") {
                    LanguageOptionRow(
                        label = stringResource(R.string.language_persian_label),
                        description = stringResource(R.string.language_persian_desc),
                        selected = uiState.preferences.sttLanguage == SttLanguage.PERSIAN,
                        shape = ExpressiveGroupShapes.Last,
                        containerColor = itemContainerColor,
                        testTag = "language_persian_row",
                        onClick = {
                            if (uiState.preferences.sttLanguage != SttLanguage.PERSIAN) {
                                performSubtleTick()
                                onSelectLanguage(SttLanguage.PERSIAN)
                            }
                        },
                    )
                }
                item(key = "language_note") {
                    Text(
                        text = stringResource(R.string.language_footer_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    )
                }

                item(key = "spacer_feel") {
                    Spacer(modifier = Modifier.height(22.dp))
                }

                // Subtle haptics toggle
                item(key = "section_feel") {
                    SectionLabel(text = stringResource(R.string.section_feel))
                }
                item(key = "haptics_toggle") {
                    HapticsSettingRow(
                        enabled = uiState.preferences.hapticsEnabled,
                        containerColor = itemContainerColor,
                        onCheckedChange = { newValue ->
                            onToggleHaptics(newValue)
                            if (newValue) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        },
                    )
                }

                item(key = "spacer_more") {
                    Spacer(modifier = Modifier.height(22.dp))
                }

                // About navigation
                item(key = "section_more") {
                    SectionLabel(text = stringResource(R.string.section_more))
                }
                item(key = "about_row") {
                    AboutNavigationRow(
                        containerColor = itemContainerColor,
                        onClick = {
                            performSubtleTick()
                            onOpenAbout()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun KeyboardSetupCard(
    state: KeyboardSetupState,
    containerColor: Color,
    onOpenSettings: () -> Unit,
    onSelectKeyboard: () -> Unit,
) {
    val isReady = state.isEnabled && state.isSelected
    val highlightColor = when {
        isReady -> MaterialTheme.colorScheme.primaryContainer
        state.isEnabled -> MaterialTheme.colorScheme.secondaryContainer
        else -> containerColor
    }
    val onHighlightColor = when {
        isReady -> MaterialTheme.colorScheme.onPrimaryContainer
        state.isEnabled -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val iconTint = when {
        isReady -> MaterialTheme.colorScheme.primary
        state.isEnabled -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    val titleRes = when {
        isReady -> R.string.setup_status_active_title
        state.isEnabled -> R.string.setup_status_enabled_title
        else -> R.string.setup_status_disabled_title
    }
    val descRes = when {
        isReady -> R.string.setup_status_active_desc
        state.isEnabled -> R.string.setup_status_enabled_desc
        else -> R.string.setup_status_disabled_desc
    }
    val statusIcon = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.Keyboard
    val statusCd = stringResource(
        if (isReady) R.string.cd_keyboard_ready else R.string.cd_keyboard_pending
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("keyboard_setup_card"),
        shape = ExpressiveGroupShapes.Single,
        color = highlightColor,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            color = if (isReady || state.isEnabled) {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            shape = RoundedCornerShape(14.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = statusCd,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleMedium,
                        color = onHighlightColor,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(descRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onHighlightColor.copy(alpha = 0.8f),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!state.isEnabled) {
                    Button(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_keyboard_settings_button"),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_enable_keyboard),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                } else {
                    Button(
                        onClick = onSelectKeyboard,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("switch_keyboard_button"),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isReady) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.action_select_keyboard),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_keyboard_settings_secondary_button"),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_enable_keyboard),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageOptionRow(
    label: String,
    description: String,
    selected: Boolean,
    shape: Shape,
    containerColor: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    val indicatorContainer by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "lang_indicator_bg",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .testTag(testTag),
        shape = shape,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(indicatorContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.cd_selected),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HapticsSettingRow(
    enabled: Boolean,
    containerColor: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ExpressiveGroupShapes.Single)
            .clickable(role = Role.Switch) { onCheckedChange(!enabled) }
            .testTag("haptics_setting_row"),
        shape = ExpressiveGroupShapes.Single,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Vibration,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.haptics_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.haptics_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Switch(
                checked = enabled,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag("haptics_switch"),
                thumbContent = if (enabled) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun AboutNavigationRow(
    containerColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ExpressiveGroupShapes.Single)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("about_navigation_row"),
        shape = ExpressiveGroupShapes.Single,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.cd_about_icon),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.about_row_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.about_row_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = stringResource(R.string.cd_open),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
