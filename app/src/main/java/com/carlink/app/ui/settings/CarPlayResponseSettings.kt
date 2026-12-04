package com.carlink.app.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.carlink.app.R
import com.carlink.app.ui.flow.FlowMaterial
import com.carlink.core.settings.AdvancedSettings

@Composable
internal fun CarPlayResponseSettings(values: Map<String, String>?, actions: SettingsActions) {
    val profile = ResponseProfile.from(values)
    var measuring by rememberSaveable { mutableStateOf(false) }
    SettingsGroup(stringResource(R.string.carlink_response_title)) {
        SwitchRow(stringResource(R.string.carlink_response_low), profile?.timing == VideoTiming.DIRECT, { low ->
            // Use the same writers as the individual switches. Editing direct output also makes
            // Picture Custom, so the next Automatic picture decision cannot undo this choice.
            actions.setLowTouchLatency(low)
        }, enabled = profile != null, description = stringResource(R.string.carlink_response_low_detail))
        GroupDivider()
        ChoiceRow(stringResource(R.string.carlink_response_compare), profile?.let { profileText(it) }.orEmpty(),
            { measuring = true }, enabled = profile != null, description = stringResource(R.string.carlink_response_compare_detail))
    }
    if (measuring && profile != null) ResponseDialog(profile) { measuring = false }
}

internal fun SettingsActions.setLowTouchLatency(low: Boolean) {
    if (low) setAdvanced(AdvancedSettings.all.first { it.id == "cp_smooth" }, "false")
    setAdvanced(AdvancedSettings.all.first { it.id == "cp_direct_output" }, low.toString())
}

@Composable
private fun profileText(profile: ResponseProfile): String {
    val mode = when (profile.timing) {
        VideoTiming.STANDARD -> R.string.carlink_response_standard
        VideoTiming.DIRECT -> R.string.carlink_response_direct
        VideoTiming.PACED -> R.string.carlink_response_paced
    }
    return stringResource(R.string.carlink_response_profile, profile.fps, profile.scale, stringResource(mode))
}

@Composable
private fun ResponseDialog(profile: ResponseProfile, close: () -> Unit) = FlowMaterial {
    val context = LocalContext.current.applicationContext
    val store = remember(context) {
        TouchResponseMeasurements(context.getSharedPreferences("carlink_touch_trials", Context.MODE_PRIVATE))
    }
    var trials by remember(store) { mutableStateOf(store.load()) }
    var rate by rememberSaveable { mutableStateOf("") }
    var contact by rememberSaveable { mutableStateOf("") }
    var change by rememberSaveable { mutableStateOf("") }
    val trial = CameraTrial.from(profile, rate.replace(',', '.').toDoubleOrNull(), contact.toIntOrNull(), change.toIntOrNull())
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.carlink_response_compare)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.carlink_response_instructions))
                Text(stringResource(R.string.carlink_response_recorded_profile, profileText(profile)))
                NumberField(R.string.carlink_response_capture_rate, rate, { rate = it }, KeyboardType.Decimal)
                NumberField(R.string.carlink_response_contact, contact, { contact = it })
                NumberField(R.string.carlink_response_change, change, { change = it })
                if (trial != null) Text(stringResource(R.string.carlink_response_trial, trial.elapsedMs, trial.frameMs))
                if (trials.isNotEmpty()) {
                    Text(stringResource(R.string.carlink_response_history))
                    trials.groupBy { it.profile }.forEach { (tested, samples) ->
                        Text(stringResource(R.string.carlink_response_median, profileText(tested), samples.medianMs(), samples.size))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = trial != null, onClick = {
                if (trial != null) {
                    trials = store.append(trial)
                    contact = ""
                    change = ""
                }
            }) { Text(stringResource(R.string.carlink_response_save)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.carlink_settings_done)) } },
    )
}

@Composable
private fun NumberField(label: Int, value: String, update: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Number) {
    OutlinedTextField(value, update, label = { Text(stringResource(label)) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard), modifier = Modifier.fillMaxWidth())
}
