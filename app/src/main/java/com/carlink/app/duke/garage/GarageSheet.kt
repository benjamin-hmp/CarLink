package com.carlink.app.duke.garage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.carlink.app.R
import com.carlink.app.ui.settings.GroupDivider
import com.carlink.app.ui.settings.LinkRow
import com.carlink.app.ui.settings.SettingsSheet
import com.carlink.app.ui.settings.SheetTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

internal enum class GaragePage(val label: Int) {
    HOME(R.string.carlink_duke_garage), PRESSURE(R.string.carlink_duke_pressure),
    CHAIN(R.string.carlink_duke_chain), PARTS(R.string.carlink_duke_parts),
    WARNINGS(R.string.carlink_duke_warnings),
}

internal fun garageTime(time: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.forLanguageTag("vi-VN")).format(Date(time))

internal fun Context.openGarageIntent(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        Toast.makeText(this, R.string.carlink_duke_no_viewer, Toast.LENGTH_LONG).show()
    } catch (_: SecurityException) {
        Toast.makeText(this, R.string.carlink_duke_no_viewer, Toast.LENGTH_LONG).show()
    }
}

@Composable
internal fun GarageSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    var page by rememberSaveable { mutableStateOf(GaragePage.HOME) }
    var entries by remember { mutableStateOf<List<GarageEntry>>(emptyList()) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    var generation by rememberSaveable { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        busy = true
        try {
            entries = withContext(Dispatchers.IO) { GarageStore(app).use { it.entries() } }
            error = false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = true
        } finally {
            busy = false
        }
    }

    fun write(resetForm: Boolean, update: (GarageStore) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                entries = withContext(Dispatchers.IO) {
                    GarageStore(app).use { store -> update(store); store.entries() }
                }
                if (resetForm) generation++
                error = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = true
            } finally {
                busy = false
            }
        }
    }

    val save: (GarageEntry, Uri?) -> Unit = { entry, uri -> write(true) { it.add(entry, uri) } }
    key(page) {
        SettingsSheet(onDismiss) {
            if (page != GaragePage.HOME) TextButton(onClick = { page = GaragePage.HOME }) {
                Text(stringResource(R.string.carlink_duke_back_garage))
            }
            SheetTitle(stringResource(page.label), null, false)
            if (error) {
                Text(stringResource(R.string.carlink_duke_storage_error), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { reload++ }, enabled = !busy) { Text(stringResource(R.string.carlink_duke_retry)) }
            }
            val pending = pendingChain(entries)
            if (page == GaragePage.HOME) {
                GaragePage.entries.filter { it != GaragePage.HOME }.forEach { section ->
                    val detail = when (section) {
                        GaragePage.CHAIN -> pending?.let { stringResource(R.string.carlink_duke_chain_due, stringResource(it.kind.label), garageTime(it.time)) }
                        GaragePage.PRESSURE -> entries.firstOrNull { it.kind == GarageKind.PRESSURE }?.let {
                            stringResource(R.string.carlink_duke_last_pressure, pressureValue(it.front), pressureValue(it.rear), garageTime(it.time))
                        } ?: stringResource(R.string.carlink_duke_manual)
                        else -> null
                    }
                    LinkRow(stringResource(section.label), { page = section }, detail)
                    GroupDivider()
                }
                LinkRow(stringResource(R.string.carlink_duke_ecu), {
                    context.openGarageIntent(Intent().setClassName(context.packageName, "com.carlink.app.duke.DukeDiagnosticsActivity"))
                })
            } else {
                key(generation) {
                    when (page) {
                        GaragePage.PRESSURE -> PressureForm(!busy, save)
                        GaragePage.CHAIN -> {
                            ManualSection(R.string.carlink_duke_chain_reference, 62)
                            if (pending != null) Text(stringResource(R.string.carlink_duke_chain_due,
                                stringResource(pending.kind.label), garageTime(pending.time)))
                            else Text(stringResource(R.string.carlink_duke_chain_clear))
                            listOf(GarageKind.RAIN, GarageKind.WASH, GarageKind.CHAIN_DONE).forEach { event ->
                                Button(onClick = { save(GarageEntry(event), null) }, enabled = !busy) {
                                    Text(stringResource(event.label))
                                }
                            }
                        }
                        GaragePage.PARTS -> PartForm(!busy, save)
                        GaragePage.WARNINGS -> WarningsForm(!busy, save)
                        GaragePage.HOME -> Unit
                    }
                }
                Spacer(Modifier.height(14.dp))
                val history = entries.filter { entry ->
                    when (page) {
                        GaragePage.PRESSURE -> entry.kind == GarageKind.PRESSURE
                        GaragePage.PARTS -> entry.kind == GarageKind.PART
                        GaragePage.WARNINGS -> entry.kind == GarageKind.WARNING
                        GaragePage.CHAIN -> entry.kind in listOf(GarageKind.RAIN, GarageKind.WASH, GarageKind.CHAIN_DONE)
                        GaragePage.HOME -> false
                    }
                }
                GarageHistory(history, busy, onRemove = { entry -> write(false) { it.remove(entry) } })
            }
        }
    }
}
