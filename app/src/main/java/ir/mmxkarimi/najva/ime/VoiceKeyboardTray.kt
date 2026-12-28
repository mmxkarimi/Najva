package ir.mmxkarimi.najva.ime

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ir.mmxkarimi.najva.R
import ir.mmxkarimi.najva.data.SttLanguage
import ir.mmxkarimi.najva.ui.components.WhisperBars
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface VoiceTrayState {
    data object Idle : VoiceTrayState
    data object Loading : VoiceTrayState
    data object Listening : VoiceTrayState
    data object PermissionRequired : VoiceTrayState
    data class Error(val message: String) : VoiceTrayState
}

@Composable
fun VoiceKeyboardTray(
    activeLanguage: SttLanguage,
    detectedLanguage: SttLanguage?,
    trayState: VoiceTrayState,
    amplitude: Float,
    hapticsEnabled: Boolean,
    onToggleListening: () -> Unit,
    onSelectLanguage: (SttLanguage) -> Unit,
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

    val isListening = trayState is VoiceTrayState.Listening
    val isLoading = trayState is VoiceTrayState.Loading
    val effectiveLanguage = if (activeLanguage == SttLanguage.AUTO) {
        detectedLanguage ?: SttLanguage.AUTO
    } else {
        activeLanguage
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
            // Top utility bar: switch keyboard (keyboard icon), Auto/EN/فا pill, settings gear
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
                    onSelectLanguage = { selected ->
                        performTick()
                        onSelectLanguage(selected)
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
                LocalLayoutDirection provides if (effectiveLanguage.isRtl) {
                    LayoutDirection.Rtl
                } else {
                    LayoutDirection.Ltr
                },
            ) {
                AnimatedContent(
                    targetState = Triple(effectiveLanguage, trayState, Unit),
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "ime_status_prompt",
                ) { (lang, state, _) ->
                    val promptText = when (state) {
                        is VoiceTrayState.Loading -> stringResource(R.string.ime_loading_hint)
                        is VoiceTrayState.PermissionRequired -> stringResource(R.string.ime_permission_hint)
                        is VoiceTrayState.Error -> state.message
                        is VoiceTrayState.Listening -> when (lang) {
                            SttLanguage.PERSIAN -> stringResource(R.string.ime_listening_hint_fa)
                            SttLanguage.ENGLISH -> stringResource(R.string.ime_listening_hint_en)
                            SttLanguage.AUTO -> stringResource(R.string.ime_listening_hint_auto)
                        }
                        is VoiceTrayState.Idle -> when (lang) {
                            SttLanguage.PERSIAN -> stringResource(R.string.ime_idle_hint_fa)
                            SttLanguage.ENGLISH -> stringResource(R.string.ime_idle_hint_en)
                            SttLanguage.AUTO -> stringResource(R.string.ime_idle_hint_auto)
                        }
                    }
                    val promptColor = when (state) {
                        is VoiceTrayState.Listening, is VoiceTrayState.Loading ->
                            MaterialTheme.colorScheme.primary
                        is VoiceTrayState.Error, is VoiceTrayState.PermissionRequired ->
                            MaterialTheme.colorScheme.error
                        is VoiceTrayState.Idle ->
                            MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = promptText,
                        style = MaterialTheme.typography.titleMedium,
                        color = promptColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                RepeatingTrayActionKey(
                    icon = Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = stringResource(R.string.cd_backspace),
                    testTag = "ime_backspace_button",
                    onAction = {
                        performTick()
                        onBackspace()
                    },
                )

                ExpressiveMicButton(
                    isListening = isListening,
                    isLoading = isLoading,
                    amplitude = amplitude,
                    onClick = {
                        if (hapticsEnabled) {
                            view.performHapticFeedback(
                                if (isListening || isLoading) {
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
    onSelectLanguage: (SttLanguage) -> Unit,
) {
    // Keep pill visually deterministic (Auto | EN | فا) regardless of host app locale so muscle memory stays consistent.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            modifier = Modifier
                .height(48.dp)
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
                    label = stringResource(R.string.ime_lang_auto),
                    selected = activeLanguage == SttLanguage.AUTO,
                    testTag = "ime_lang_auto_chip",
                    onClick = { onSelectLanguage(SttLanguage.AUTO) },
                )
                LanguageSegmentChip(
                    label = stringResource(R.string.ime_toggle_to_persian),
                    selected = activeLanguage == SttLanguage.ENGLISH,
                    testTag = "ime_lang_en_chip",
                    onClick = { onSelectLanguage(SttLanguage.ENGLISH) },
                )
                LanguageSegmentChip(
                    label = stringResource(R.string.ime_toggle_to_english),
                    selected = activeLanguage == SttLanguage.PERSIAN,
                    testTag = "ime_lang_fa_chip",
                    onClick = { onSelectLanguage(SttLanguage.PERSIAN) },
                )
            }
        }
    }
}

@Composable
private fun LanguageSegmentChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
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
            .widthIn(min = 50.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(color = bgColor, shape = RoundedCornerShape(20.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun ExpressiveMicButton(
    isListening: Boolean,
    isLoading: Boolean,
    amplitude: Float,
    onClick: () -> Unit,
) {
    val isActive = isListening || isLoading
    val buttonWidth by animateDpAsState(
        targetValue = if (isActive) 112.dp else 80.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "mic_width",
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (isActive) 28.dp else 40.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "mic_corner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "mic_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "mic_fg",
    )
    val cdText = stringResource(
        if (isActive) R.string.cd_microphone_stop else R.string.cd_microphone_start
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
        val visualMode = when {
            isLoading -> 2
            isListening -> 1
            else -> 0
        }
        AnimatedContent(
            targetState = visualMode,
            transitionSpec = {
                (fadeIn(tween(150)) + scaleIn(initialScale = 0.85f)) togetherWith
                    (fadeOut(tween(120)) + scaleOut(targetScale = 0.85f))
            },
            label = "mic_inner_content",
        ) { mode ->
            when (mode) {
                2 -> CircularProgressIndicator(
                    color = contentColor,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(28.dp),
                )
                1 -> ListeningWaveform(color = contentColor, amplitude = amplitude)
                else -> Icon(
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
private fun ListeningWaveform(
    color: androidx.compose.ui.graphics.Color,
    amplitude: Float,
) {
    val smoothAmp by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 90),
        label = "mic_amp",
    )
    val transition = rememberInfiniteTransition(label = "whisper_waveform")
    val p0 by transition.animateFloat(
        initialValue = 0.20f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar0",
    )
    val p1 by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.56f,
        animationSpec = infiniteRepeatable(tween(430, delayMillis = 90, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar1",
    )
    val p2 by transition.animateFloat(
        initialValue = 0.36f,
        targetValue = 0.64f,
        animationSpec = infiniteRepeatable(tween(480, delayMillis = 40, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar2",
    )
    val p3 by transition.animateFloat(
        initialValue = 0.26f,
        targetValue = 0.52f,
        animationSpec = infiniteRepeatable(tween(410, delayMillis = 150, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar3",
    )
    val p4 by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.40f,
        animationSpec = infiniteRepeatable(tween(540, delayMillis = 120, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar4",
    )

    val bars = listOf(
        (p0 + smoothAmp * 0.55f).coerceIn(0.18f, 1f),
        (p1 + smoothAmp * 0.72f).coerceIn(0.22f, 1f),
        (p2 + smoothAmp * 0.85f).coerceIn(0.26f, 1f),
        (p3 + smoothAmp * 0.70f).coerceIn(0.22f, 1f),
        (p4 + smoothAmp * 0.52f).coerceIn(0.18f, 1f),
    )

    WhisperBars(
        barHeightFractions = bars,
        color = color,
        modifier = Modifier.size(width = 48.dp, height = 30.dp),
    )
}

@Composable
private fun RepeatingTrayActionKey(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    onAction: () -> Unit,
    containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val currentOnAction by rememberUpdatedState(onAction)
    val interactionSource = remember { MutableInteractionSource() }
    val coroutineScope = rememberCoroutineScope()

    Surface(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .indication(interactionSource, ripple(bounded = true))
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = contentDescription) {
                    currentOnAction()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val press = PressInteraction.Press(down.position)
                    interactionSource.tryEmit(press)
                    currentOnAction()

                    val repeatJob = coroutineScope.launch {
                        delay(400L)
                        var repeatCount = 0
                        while (isActive) {
                            currentOnAction()
                            repeatCount++
                            delay(if (repeatCount >= 10) 45L else 75L)
                        }
                    }

                    val up = try {
                        waitForUpOrCancellation()
                    } finally {
                        repeatJob.cancel()
                    }
                    if (up != null) {
                        interactionSource.tryEmit(PressInteraction.Release(press))
                    } else {
                        interactionSource.tryEmit(PressInteraction.Cancel(press))
                    }
                }
            }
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
