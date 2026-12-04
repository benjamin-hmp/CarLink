package com.carlink.app.duke.garage

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.carlink.app.R
import java.util.UUID

internal enum class DukeWarning(val title: Int, val advice: Int) {
    OIL(R.string.carlink_duke_oil, R.string.carlink_duke_oil_advice),
    ENGINE(R.string.carlink_duke_mil, R.string.carlink_duke_mil_advice),
    ABS(R.string.carlink_duke_abs, R.string.carlink_duke_abs_advice),
    HEAT(R.string.carlink_duke_heat, R.string.carlink_duke_heat_advice),
    FUEL(R.string.carlink_duke_fuel, R.string.carlink_duke_fuel_advice),
    GENERAL(R.string.carlink_duke_general, R.string.carlink_duke_general_advice),
    OTHER(R.string.carlink_duke_other, R.string.carlink_duke_other_advice),
}

private const val DUKE_MANUAL = "https://www.ktmshop.se/bike-manuals/22_3214572_en_OM.pdf"
private const val KTM_MANUALS = "https://www.ktm.com/en-int/service/manuals.html"

@Composable
internal fun ManualSection(label: Int, pdfPage: Int) {
    val context = LocalContext.current
    TextButton(onClick = {
        context.openGarageIntent(Intent(Intent.ACTION_VIEW, Uri.parse("$DUKE_MANUAL#page=$pdfPage")))
    }) { Text(stringResource(label)) }
}

@Composable
internal fun WarningsForm(enabled: Boolean, save: SaveEntry) {
    val context = LocalContext.current
    var warning by rememberSaveable { mutableStateOf(DukeWarning.OIL) }
    var expanded by remember { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    var uri by rememberSaveable { mutableStateOf<String?>(null) }
    val id = rememberSaveable { UUID.randomUUID().toString() }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text(stringResource(R.string.carlink_duke_select_warning, stringResource(warning.title)))
        }
        DropdownMenu(expanded, { expanded = false }) {
            DukeWarning.entries.forEach {
                DropdownMenuItem(text = { Text(stringResource(it.title)) }, onClick = {
                    warning = it
                    expanded = false
                })
            }
        }
    }
    Text(stringResource(warning.advice), style = MaterialTheme.typography.bodyLarge)
    TextButton(onClick = { context.openGarageIntent(Intent(Intent.ACTION_VIEW, Uri.parse(DUKE_MANUAL))) }) {
        Text(stringResource(R.string.carlink_duke_manual_pdf))
    }
    TextButton(onClick = { context.openGarageIntent(Intent(Intent.ACTION_VIEW, Uri.parse(KTM_MANUALS))) }) {
        Text(stringResource(R.string.carlink_duke_manual_market))
    }
    EntryField(R.string.carlink_duke_warning_note, note, { note = it }, multiline = true)
    PhotoChoice(uri, { uri = it }, R.string.carlink_duke_dashboard_photo)
    Button(onClick = { save(GarageEntry(GarageKind.WARNING, id = id, title = warning.name, note = note.trim()),
        uri?.let(Uri::parse)) }, enabled = enabled && (warning != DukeWarning.OTHER || note.isNotBlank() || uri != null)) {
        Text(stringResource(R.string.carlink_duke_save_warning))
    }
}
