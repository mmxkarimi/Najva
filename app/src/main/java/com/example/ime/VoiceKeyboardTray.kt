package com.example.ime

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SttLanguage
import com.example.ui.components.WhisperBars

@Composable
fun VoiceKeyboardTray(
    activeLanguage: SttLanguage,
    isListening: Boolean,
    hapticsEnabled: Boolean,
    onToggleListening: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSwitchKeyboard: () -> Unit,
    onOpenSettings: () -> Unit,
    onBackspace: () -> Unit,
    onDone: () -> Unit,
) {
    val view = LocalView.current
    val performTick = {
        if (hapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("najva_ime_tray"),
        color = surfaceColor,
        shape = RectangleShape,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top utility bar: switch keyboard (keyboard icon), quick EN/FA toggle pill, settings gear
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = {
                        performTick()
                        onSwitchKeyboard()
                    },
                    modifier = Modifier.testTag("ime_switch_keyboard_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Keyboard,
                        contentDescription = stringResource(R.string.cd_switch_keyboard),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }

                QuickLanguageTogglePill(
                    activeLanguage = activeLanguage,
                    onClick = {
                        performTick()
                        onToggleLanguage()
                    },
                )

                IconButton(
                    onClick = {
                        performTick()
                        onOpenSettings()
                    },
                    modifier = Modifier.testTag("ime_open_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.cd_open_settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Prompt label synced to active dictation language directionality
            CompositionLocalProvider(
                LocalLayoutDirection provides if (activeLanguage.isRtl) {
                    LayoutDirection.Rtl
                } else {
                    LayoutDirection.Ltr
                },
            ) {
                AnimatedContent(
                    targetState = Triple(activeLanguage, isListening, Unit),
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "ime_status_prompt",
                ) { (lang, listening, _) ->
                    val promptText = when {
                        lang == SttLanguage.PERSIAN && listening ->
                            stringResource(R.string.ime_listening_hint_fa)
                        lang == SttLanguage.PERSIAN ->
                            stringResource(R.string.ime_idle_hint_fa)
                        listening ->
                            stringResource(R.string.ime_listening_hint_en)
                        else ->
                            stringResource(R.string.ime_idle_hint_en)
                    }
                    Text(
                        text = promptText,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (listening) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("ime_prompt_label"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Focal row: Backspace — Expressive Mic Button — Done/Enter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TrayActionKey(
                    icon = Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = stringResource(R.string.cd_backspace),
                    testTag = "ime_backspace_button",
                    onClick = {
                        performTick()
                        onBackspace()
                    },
                )

                ExpressiveMicButton(
                    isListening = isListening,
                    onClick = {
                        if (hapticsEnabled) {
                            view.performHapticFeedback(
                                if (isListening) {
                                    HapticFeedbackConstants.CLOCK_TICK
                                } else {
                                    HapticFeedbackConstants.VIRTUAL_KEY
                                }
                            )
                        }
                        onToggleListening()
                    },
                )

                TrayActionKey(
                    icon = Icons.AutoMirrored.Rounded.KeyboardReturn,
                    contentDescription = stringResource(R.string.cd_done),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    testTag = "ime_done_button",
                    onClick = {
                        performTick()
                        onDone()
                    },
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun QuickLanguageTogglePill(
    activeLanguage: SttLanguage,
    onClick: () -> Unit,
) {
    // Keep pill visually deterministic (EN | فا) regardless of host app locale so muscle memory stays consistent.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            modifier = Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable(role = Role.Switch, onClick = onClick)
                .testTag("ime_language_toggle_pill"),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(24.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                LanguageSegmentChip(
                    label = stringResource(R.string.ime_toggle_to_persian),
                    selected = activeLanguage == SttLanguage.ENGLISH,
                )
                LanguageSegmentChip(
                    label = stringResource(R.string.ime_toggle_to_english),
                    selected = activeLanguage == SttLanguage.PERSIAN,
                )
            }
        }
    }
}

@Composable
private fun LanguageSegmentChip(
    label: String,
    selected: Boolean,
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "lang_chip_bg",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "lang_chip_fg",
    )

    Box(
        modifier = Modifier
            .height(40.dp)
            .width(56.dp)
            .background(color = bgColor, shape = RoundedCornerShape(20.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = textColor,
        )
    }
}

@Composable
private fun ExpressiveMicButton(
    isListening: Boolean,
    onClick: () -> Unit,
) {
    val buttonWidth by animateDpAsState(
        targetValue = if (isListening) 112.dp else 80.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "mic_width",
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (isListening) 28.dp else 40.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "mic_corner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (isListening) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "mic_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isListening) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "mic_fg",
    )
    val cdText = stringResource(
        if (isListening) R.string.cd_microphone_stop else R.string.cd_microphone_start
    )

    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = Modifier
            .size(width = buttonWidth, height = 76.dp)
            .clip(shape)
            .background(color = containerColor, shape = shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                role = Role.Button,
                onClickLabel = cdText,
                onClick = onClick,
            )
            .testTag("ime_mic_button"),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = isListening,
            transitionSpec = {
                (fadeIn(tween(150)) + scaleIn(initialScale = 0.85f)) togetherWith
                    (fadeOut(tween(120)) + scaleOut(targetScale = 0.85f))
            },
            label = "mic_inner_content",
        ) { listening ->
            if (listening) {
                ListeningWaveform(color = contentColor)
            } else {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = cdText,
                    tint = contentColor,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Composable
private fun ListeningWaveform(color: androidx.compose.ui.graphics.Color) {
    val transition = rememberInfiniteTransition(label = "whisper_waveform")
    val bar0 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar0",
    )
    val bar1 by transition.animateFloat(
        initialValue = 0.48f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(tween(430, delayMillis = 90, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 0.44f,
        animationSpec = infiniteRepeatable(tween(480, delayMillis = 40, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.36f,
        targetValue = 0.86f,
        animationSpec = infiniteRepeatable(tween(410, delayMillis = 150, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar3",
    )
    val bar4 by transition.animateFloat(
        initialValue = 0.6f,
        targetValue = 0.24f,
        animationSpec = infiniteRepeatable(tween(540, delayMillis = 120, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar4",
    )

    WhisperBars(
        barHeightFractions = listOf(bar0, bar1, bar2, bar3, bar4),
        color = color,
        modifier = Modifier.size(width = 48.dp, height = 30.dp),
    )
}

@Composable
private fun TrayActionKey(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Surface(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        color = containerColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
