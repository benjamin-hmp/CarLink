package com.carlink.app.duke.garage

import android.app.Activity
import android.app.DatePickerDialog
import android.content.Intent
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.carlink.app.R
import java.util.Calendar
import java.util.UUID

internal typealias SaveEntry = (GarageEntry, Uri?) -> Unit

@Composable
internal fun EntryField(label: Int, value: String, onChange: (String) -> Unit, decimal: Boolean = false, multiline: Boolean = false) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(stringResource(label)) },
        singleLine = !multiline, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Text))
    Spacer(Modifier.height(8.dp))
}

@Composable
internal fun PressureForm(enabled: Boolean, save: SaveEntry) {
    var front by rememberSaveable { mutableStateOf("") }
    var rear by rememberSaveable { mutableStateOf("") }
    var frontBle by rememberSaveable { mutableStateOf(false) }
    var rearBle by rememberSaveable { mutableStateOf(false) }
    var coldConfirmed by rememberSaveable { mutableStateOf(false) }
    val id = rememberSaveable { UUID.randomUUID().toString() }
    val context = LocalContext.current
    val sensor = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            fun reading(name: String): String? = data.getDoubleExtra(name, Double.NaN)
                .takeIf { it.isFinite() && it >= 0.0 }
                ?.let { pressureValue(it) }
            reading("frontBar")?.let { front = it; frontBle = true }
            reading("rearBar")?.let { rear = it; rearBle = true }
            coldConfirmed = false
        }
    }
    Text(stringResource(R.string.carlink_duke_pressure_hint))
    ManualSection(R.string.carlink_duke_pressure_reference, 82)
    OutlinedButton(onClick = {
        sensor.launch(Intent().setClassName(context.packageName, "com.carlink.app.duke.DukeTpmsActivity"))
    }, enabled = enabled) { Text(stringResource(R.string.carlink_duke_tpms)) }
    EntryField(R.string.carlink_duke_front, front, { front = it; frontBle = false }, decimal = true)
    EntryField(R.string.carlink_duke_rear, rear, { rear = it; rearBle = false }, decimal = true)
    val hasBle = frontBle || rearBle
    if (hasBle) Row(Modifier.fillMaxWidth().toggleable(value = coldConfirmed, role = Role.Checkbox,
        onValueChange = { coldConfirmed = it }), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(coldConfirmed, onCheckedChange = null)
        Text(stringResource(R.string.carlink_duke_confirm_cold))
    }
    val f = coldBar(front)
    val r = coldBar(rear)
    if ((front.isNotBlank() && f == null) || (rear.isNotBlank() && r == null)) {
        Text(stringResource(R.string.carlink_duke_pressure_invalid))
    }
    Button(onClick = { save(GarageEntry(GarageKind.PRESSURE, id = id, front = f, rear = r,
        frontBle = frontBle, rearBle = rearBle), null) },
        enabled = enabled && f != null && r != null && (!hasBle || coldConfirmed)) {
        Text(stringResource(R.string.carlink_duke_save_pressure))
    }
}

@Composable
internal fun PhotoChoice(selected: String?, onSelect: (String?) -> Unit, label: Int) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onSelect(uri.toString())
    }
    OutlinedButton(onClick = {
        try {
            launcher.launch(arrayOf("image/*"))
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(context, R.string.carlink_duke_no_picker, Toast.LENGTH_LONG).show()
        }
    }) { Text(stringResource(if (selected == null) label else R.string.carlink_duke_change_photo)) }
    if (selected != null) TextButton(onClick = { onSelect(null) }) { Text(stringResource(R.string.carlink_duke_remove_photo)) }
}

@Composable
internal fun PartForm(enabled: Boolean, save: SaveEntry) {
    var name by rememberSaveable { mutableStateOf("") }
    var reference by rememberSaveable { mutableStateOf("") }
    var size by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var uri by rememberSaveable { mutableStateOf<String?>(null) }
    var date by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    val id = rememberSaveable { UUID.randomUUID().toString() }
    val context = LocalContext.current
    EntryField(R.string.carlink_duke_part_name, name, { name = it })
    EntryField(R.string.carlink_duke_part_reference, reference, { reference = it })
    EntryField(R.string.carlink_duke_part_size, size, { size = it })
    OutlinedButton(onClick = {
        val day = Calendar.getInstance().apply { timeInMillis = date }
        DatePickerDialog(context, { _, year, month, dayOfMonth ->
            day.set(year, month, dayOfMonth)
            date = day.timeInMillis
        }, day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH)).show()
    }) { Text(stringResource(R.string.carlink_duke_part_date, garageDate(date))) }
    EntryField(R.string.carlink_duke_note, note, { note = it }, multiline = true)
    PhotoChoice(uri, { uri = it }, R.string.carlink_duke_receipt)
    Button(onClick = { save(GarageEntry(GarageKind.PART, id = id, time = date, title = name.trim(),
        reference = reference.trim(), size = size.trim(), note = note.trim()), uri?.let(Uri::parse)) },
        enabled = enabled && name.isNotBlank()) {
        Text(stringResource(R.string.carlink_duke_save_part))
    }
}
