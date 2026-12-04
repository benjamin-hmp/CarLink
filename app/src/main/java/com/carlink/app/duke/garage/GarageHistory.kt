package com.carlink.app.duke.garage

import android.content.Intent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import com.carlink.app.R
import com.carlink.app.diagnostics.CarLinkFileProvider
import com.carlink.app.ui.settings.GroupDivider
import java.io.File
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

private val VIETNAMESE = Locale.forLanguageTag("vi-VN")

internal fun garageDate(time: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM, VIETNAMESE).format(Date(time))

internal fun pressureValue(value: Double?): String = value?.let {
    NumberFormat.getNumberInstance(VIETNAMESE).apply { maximumFractionDigits = 3 }.format(it)
}.orEmpty()

@Composable
internal fun GarageHistory(entries: List<GarageEntry>, busy: Boolean, onRemove: (GarageEntry) -> Unit) {
    val context = LocalContext.current
    var limit by rememberSaveable { mutableIntStateOf(10) }
    var removing by remember { mutableStateOf<GarageEntry?>(null) }
    Text(stringResource(R.string.carlink_duke_history), style = MaterialTheme.typography.titleLarge)
    if (entries.isEmpty() && !busy) Text(stringResource(R.string.carlink_duke_empty))
    entries.take(limit).forEach { entry ->
        GroupDivider()
        val title = when (entry.kind) {
            GarageKind.PRESSURE -> stringResource(R.string.carlink_duke_pressures, pressureValue(entry.front), pressureValue(entry.rear))
            GarageKind.PART -> entry.title
            GarageKind.WARNING -> stringResource(DukeWarning.entries.firstOrNull { it.name == entry.title }?.title ?: R.string.carlink_duke_other)
            else -> stringResource(entry.kind.label)
        }
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(if (entry.kind == GarageKind.PART) garageDate(entry.time) else garageTime(entry.time))
        if (entry.kind == GarageKind.PRESSURE) {
            Text(stringResource(when {
                entry.frontBle && entry.rearBle -> R.string.carlink_duke_src_ble
                entry.frontBle -> R.string.carlink_duke_src_front
                entry.rearBle -> R.string.carlink_duke_src_rear
                else -> R.string.carlink_duke_manual
            }))
        }
        if (entry.reference.isNotEmpty()) Text(stringResource(R.string.carlink_duke_show_reference, entry.reference))
        if (entry.size.isNotEmpty()) Text(stringResource(R.string.carlink_duke_show_size, entry.size))
        if (entry.note.isNotEmpty()) Text(entry.note)
        if (entry.photoMime != null) TextButton(onClick = {
            val file = File(File(context.filesDir, "duke-photos"), entry.id)
            val uri = FileProvider.getUriForFile(context, CarLinkFileProvider.authority(context), file)
            context.openGarageIntent(Intent(Intent.ACTION_VIEW).setDataAndType(uri, entry.photoMime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }) { Text(stringResource(if (entry.kind == GarageKind.PART) R.string.carlink_duke_open_receipt else R.string.carlink_duke_open_photo)) }
        TextButton(onClick = { removing = entry }, enabled = !busy) { Text(stringResource(R.string.carlink_duke_delete)) }
    }
    if (entries.size > limit) TextButton(onClick = { limit += 10 }) { Text(stringResource(R.string.carlink_duke_more)) }
    removing?.let { entry ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text(stringResource(R.string.carlink_duke_confirm_delete)) },
            text = { Text(stringResource(R.string.carlink_duke_delete_detail)) },
            confirmButton = { TextButton(onClick = { removing = null; onRemove(entry) }) { Text(stringResource(R.string.carlink_duke_delete)) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.carlink_duke_keep)) } })
    }
}
