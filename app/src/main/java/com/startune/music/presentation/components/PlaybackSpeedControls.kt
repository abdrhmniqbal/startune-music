package com.startune.music.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.startune.music.R
import com.startune.music.utils.PlaybackPitchUtils
import com.startune.music.utils.PlaybackSpeedUtils
import java.util.Locale

const val PLAYBACK_SPEED_SLIDER_TEST_TAG = "playback_speed_slider"
const val PLAYBACK_PITCH_SLIDER_TEST_TAG = "playback_pitch_slider"

/**
 * Everything that differs between the speed and pitch pickers: their strings, range, presets
 * and the hundredths arithmetic behind them. The controls themselves are shared, so the two
 * parameters behave identically.
 */
private class PlaybackParameterConfig(
    val titleRes: Int,
    val descriptionRes: Int,
    val decreaseRes: Int,
    val increaseRes: Int,
    val presetsRes: Int,
    val customActionRes: Int,
    val stateDescriptionRes: Int,
    val dialogTitleRes: Int,
    val dialogFieldLabelRes: Int,
    val dialogSupportingRes: Int,
    val dialogErrorRes: Int,
    val sliderTestTag: String,
    val minValue: Float,
    val maxValue: Float,
    val sliderSteps: Int,
    val presets: List<Float>,
    val normalize: (Float) -> Float,
    val matches: (Float, Float) -> Boolean,
    val stepBy: (Float, Int) -> Float,
    val canStep: (Float, Int) -> Boolean,
    val snapToFineStep: (Float) -> Float,
    val formatFixed: (Float, Locale) -> String,
    val formatCompact: (Float, Locale) -> String,
    val parse: (String) -> Float?,
    val isEditableInput: (String) -> Boolean,
    val valueText: @Composable (Float, Locale) -> String,
    val presetLabel: @Composable (Float, Locale) -> String,
)

private val playbackSpeedConfig = PlaybackParameterConfig(
    titleRes = R.string.setcat_playback_speed,
    descriptionRes = R.string.playback_speed_description,
    decreaseRes = R.string.playback_speed_decrease,
    increaseRes = R.string.playback_speed_increase,
    presetsRes = R.string.playback_speed_presets,
    customActionRes = R.string.playback_speed_custom_action,
    stateDescriptionRes = R.string.playback_speed_state_description,
    dialogTitleRes = R.string.playback_speed_custom_title,
    dialogFieldLabelRes = R.string.playback_speed_custom_field_label,
    dialogSupportingRes = R.string.playback_speed_custom_supporting,
    dialogErrorRes = R.string.playback_speed_custom_error,
    sliderTestTag = PLAYBACK_SPEED_SLIDER_TEST_TAG,
    minValue = PlaybackSpeedUtils.MIN_SPEED,
    maxValue = PlaybackSpeedUtils.MAX_SPEED,
    sliderSteps = PlaybackSpeedUtils.SLIDER_STEPS,
    presets = PlaybackSpeedUtils.PRESETS,
    normalize = PlaybackSpeedUtils::normalize,
    matches = PlaybackSpeedUtils::matches,
    stepBy = PlaybackSpeedUtils::stepBy,
    canStep = PlaybackSpeedUtils::canStep,
    snapToFineStep = PlaybackSpeedUtils::snapToFineStep,
    formatFixed = PlaybackSpeedUtils::formatFixed,
    formatCompact = PlaybackSpeedUtils::formatCompact,
    parse = PlaybackSpeedUtils::parse,
    isEditableInput = PlaybackSpeedUtils::isEditableInput,
    valueText = { value, locale ->
        stringResource(R.string.playback_speed_value, PlaybackSpeedUtils.formatFixed(value, locale))
    },
    presetLabel = { preset, locale ->
        stringResource(R.string.playback_speed_value, PlaybackSpeedUtils.formatCompact(preset, locale))
    },
)

private val playbackPitchConfig = PlaybackParameterConfig(
    titleRes = R.string.setcat_playback_pitch,
    descriptionRes = R.string.playback_pitch_description,
    decreaseRes = R.string.playback_pitch_decrease,
    increaseRes = R.string.playback_pitch_increase,
    presetsRes = R.string.playback_pitch_presets,
    customActionRes = R.string.playback_pitch_custom_action,
    stateDescriptionRes = R.string.playback_pitch_state_description,
    dialogTitleRes = R.string.playback_pitch_custom_title,
    dialogFieldLabelRes = R.string.playback_pitch_custom_field_label,
    dialogSupportingRes = R.string.playback_pitch_custom_supporting,
    dialogErrorRes = R.string.playback_pitch_custom_error,
    sliderTestTag = PLAYBACK_PITCH_SLIDER_TEST_TAG,
    minValue = PlaybackPitchUtils.MIN_PITCH,
    maxValue = PlaybackPitchUtils.MAX_PITCH,
    sliderSteps = PlaybackPitchUtils.SLIDER_STEPS,
    presets = PlaybackPitchUtils.PRESETS,
    normalize = PlaybackPitchUtils::normalize,
    matches = PlaybackPitchUtils::matches,
    stepBy = PlaybackPitchUtils::stepBy,
    canStep = PlaybackPitchUtils::canStep,
    snapToFineStep = PlaybackPitchUtils::snapToFineStep,
    formatFixed = PlaybackPitchUtils::formatFixed,
    formatCompact = PlaybackPitchUtils::formatCompact,
    parse = PlaybackPitchUtils::parse,
    isEditableInput = PlaybackPitchUtils::isEditableInput,
    valueText = { value, locale ->
        if (PlaybackPitchUtils.isNormal(value)) {
            stringResource(
                R.string.playback_pitch_value,
                PlaybackPitchUtils.formatFixed(value, locale)
            )
        } else {
            stringResource(
                R.string.playback_pitch_value_semitones,
                PlaybackPitchUtils.formatFixed(value, locale),
                PlaybackPitchUtils.formatSemitones(value, locale)
            )
        }
    },
    presetLabel = { preset, locale ->
        stringResource(
            R.string.playback_pitch_preset_semitones,
            PlaybackPitchUtils.formatSemitones(preset, locale)
        )
    },
)

/** Playback speed picker. Pitch is untouched; see [PlaybackPitchControls]. */
@Composable
fun PlaybackSpeedControls(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.titleMedium,
) {
    PlaybackParameterControls(
        value = speed,
        onValueChange = onSpeedChange,
        config = playbackSpeedConfig,
        modifier = modifier,
        titleStyle = titleStyle
    )
}

/** Pitch picker, independent of speed: 1× keeps the original key, 2× is an octave up. */
@Composable
fun PlaybackPitchControls(
    pitch: Float,
    onPitchChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.titleMedium,
) {
    PlaybackParameterControls(
        value = pitch,
        onValueChange = onPitchChange,
        config = playbackPitchConfig,
        modifier = modifier,
        titleStyle = titleStyle
    )
}

/**
 * One playback parameter picker: a slider with one stop per 0.05×, ± buttons, presets and an
 * exact-value dialog. Every value it reports is normalized to hundredths. A drag only
 * reports once, when it ends, so the preference is not rewritten on every frame.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaybackParameterControls(
    value: Float,
    onValueChange: (Float) -> Unit,
    config: PlaybackParameterConfig,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.titleMedium,
) {
    val locale = LocalConfiguration.current.locales[0]
    val colors = MaterialTheme.colorScheme
    // The last value reported through onValueChange that [value] has not echoed back yet.
    // Each report is its own preference write, so echoes of older writes can still arrive
    // after a newer pick; while this is set they are ignored instead of rewinding the controls.
    var pending by remember { mutableStateOf<Float?>(null) }
    // The snapped slider position while a drag is in progress.
    var dragValue by remember { mutableStateOf<Float?>(null) }
    var showInputDialog by rememberSaveable { mutableStateOf(false) }
    val currentValue by rememberUpdatedState(value)

    LaunchedEffect(value) {
        val awaited = pending
        if (awaited != null && config.matches(value, awaited)) pending = null
    }

    // What the label, slider and chips show. A change made elsewhere, such as from the queue
    // sheet, shows straight away when nothing is in flight.
    val draft = dragValue ?: pending ?: config.normalize(value)

    // Read when a click is handled rather than captured in [draft]: two quick taps can both land
    // before the next recomposition, and stepping from the captured value would drop one of them.
    fun latestValue(): Float = dragValue ?: pending ?: config.normalize(currentValue)

    val commit: (Float) -> Unit = { value ->
        val normalized = config.normalize(value)
        // Compared with the newest pick rather than [value], which may still be an older value.
        if (!config.matches(normalized, pending ?: currentValue)) {
            pending = normalized
            onValueChange(normalized)
        }
    }

    val title = stringResource(config.titleRes)
    val valueText = config.valueText(draft, locale)
    val customActionLabel = stringResource(config.customActionRes)
    val sliderStateDescription = stringResource(
        config.stateDescriptionRes,
        config.formatCompact(draft, locale)
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                // Long single-word titles such as "Wiedergabegeschwindigkeit" break at a hyphen.
                style = titleStyle.copy(hyphens = Hyphens.Auto),
                color = colors.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = { showInputDialog = true },
                modifier = Modifier.semantics {
                    onClick(label = customActionLabel) {
                        showInputDialog = true
                        true
                    }
                    liveRegion = LiveRegionMode.Polite
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalIconButton(
                onClick = { commit(config.stepBy(latestValue(), -1)) },
                enabled = config.canStep(draft, -1)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = stringResource(config.decreaseRes)
                )
            }
            // M3 1.5.0-alpha25's state-based Slider takes no onValueChange callbacks
            // (beta02 added them); the value-based overload is stable on both, and
            // `draft` already carries the synced position.
            Slider(
                state = rememberSyncedSliderState(
                    value = draft,
                    // One stop per 0.05×, so TalkBack and keyboard increments move exactly one step.
                    steps = config.sliderSteps,
                    valueRange = config.minValue..config.maxValue
                ),
                onValueChange = { dragValue = config.snapToFineStep(it) },
                onValueChangeFinished = {
                    dragValue?.let(commit)
                    dragValue = null
                },
                // 54 tick dots would only add noise to the track.
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        drawTick = { _, _ -> }
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag(config.sliderTestTag)
                    .semantics {
                        contentDescription = title
                        stateDescription = sliderStateDescription
                    }
            )
            FilledTonalIconButton(
                onClick = { commit(config.stepBy(latestValue(), 1)) },
                enabled = config.canStep(draft, 1)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(config.increaseRes)
                )
            }
        }

        Text(
            text = stringResource(config.presetsRes),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            config.presets.forEach { preset ->
                FilterChip(
                    selected = config.matches(draft, preset),
                    onClick = { commit(preset) },
                    label = {
                        Text(config.presetLabel(preset, locale))
                    }
                )
            }
        }

        Text(
            text = stringResource(config.descriptionRes),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )
    }

    if (showInputDialog) {
        PlaybackParameterInputDialog(
            initialValue = draft,
            config = config,
            onConfirm = { value ->
                showInputDialog = false
                commit(value)
            },
            onDismiss = { showInputDialog = false }
        )
    }
}

/** Lets the user type an exact value to 0.01×, with a comma or a dot as the separator. */
@Composable
private fun PlaybackParameterInputDialog(
    initialValue: Float,
    config: PlaybackParameterConfig,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    var fieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val text = config.formatFixed(initialValue, locale)
        // Selected so typing replaces the current value straight away.
        mutableStateOf(TextFieldValue(text = text, selection = TextRange(0, text.length)))
    }
    val parsed = config.parse(fieldValue.text)
    val isError = fieldValue.text.isNotBlank() && parsed == null
    val minText = config.formatCompact(config.minValue, locale)
    val maxText = config.formatCompact(config.maxValue, locale)

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Wait a frame so the dialog window exists before asking the IME to show.
        withFrameNanos { }
        focusRequester.requestFocus()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(config.dialogTitleRes)) },
        text = {
            OutlinedTextField(
                value = fieldValue,
                onValueChange = { candidate ->
                    if (config.isEditableInput(candidate.text)) fieldValue = candidate
                },
                label = { Text(stringResource(config.dialogFieldLabelRes)) },
                suffix = { Text(stringResource(R.string.playback_speed_multiplier_suffix)) },
                supportingText = {
                    Text(
                        if (isError) {
                            stringResource(config.dialogErrorRes, minText, maxText)
                        } else {
                            stringResource(config.dialogSupportingRes, minText, maxText)
                        }
                    )
                },
                isError = isError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { parsed?.let(onConfirm) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
        },
        confirmButton = {
            TextButton(
                onClick = { parsed?.let(onConfirm) },
                enabled = parsed != null
            ) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
