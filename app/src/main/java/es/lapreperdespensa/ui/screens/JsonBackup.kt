package es.lapreperdespensa.ui.screens

import android.content.Context
import es.lapreperdespensa.i18n.userError
import es.lapreperdespensa.ui.components.productTypeLabel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.lapreperdespensa.R
import es.lapreperdespensa.PreperApp
import es.lapreperdespensa.data.ConflictKind
import es.lapreperdespensa.data.ConflictResolution
import es.lapreperdespensa.data.ExportBundle
import es.lapreperdespensa.data.ImportSummary
import es.lapreperdespensa.data.JsonBackup
import es.lapreperdespensa.data.Member
import es.lapreperdespensa.data.ProductConflict
import es.lapreperdespensa.ui.components.FieldShape
import es.lapreperdespensa.ui.theme.Muted
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Writes the whole pantry to a user-chosen JSON file. Central screen only. */
@Composable
fun JsonExportButton(app: PreperApp, onStatus: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            onStatus(context.getString(R.string.backup_exporting))
            try {
                val json = withContext(Dispatchers.IO) { JsonBackup.toJson(app.repository.exportBundle()) }
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri)
                        ?: error(context.getString(R.string.backup_open_destination_failed))
                    output.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
                onStatus(context.getString(R.string.backup_exported))
            } catch (e: Exception) {
                onStatus(context.getString(R.string.backup_export_failed, context.userError(e, R.string.error_unknown)))
            } finally { busy = false }
        }
    }
    OutlinedButton(
        onClick = { launcher.launch("preper-despensa-${LocalDate.now()}.json") },
        enabled = !busy, shape = FieldShape,
    ) { Text(stringResource(R.string.backup_export)) }
}

/**
 * Reads a JSON file, contrasts it with the local pantry asking the user about
 * every conflicting product, and applies the merge in a single transaction.
 */
@Composable
fun JsonImportButton(app: PreperApp, actor: Member, role: String, onStatus: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<ExportBundle?>(null) }
    var conflicts by remember { mutableStateOf<List<ProductConflict>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }
    var resolutions by remember { mutableStateOf<Map<String, ConflictResolution>>(emptyMap()) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            onStatus(context.getString(R.string.backup_reading))
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: error(context.getString(R.string.backup_open_source_failed))
                }
                val bundle = JsonBackup.parse(text)
                val found = app.repository.detectImportConflicts(bundle)
                if (found.isEmpty()) {
                    val summary = app.repository.importBundle(bundle, emptyMap(), actor)
                    onStatus(summaryText(context, summary, role))
                } else {
                    pending = bundle
                    conflicts = found
                    index = 0
                    resolutions = emptyMap()
                    onStatus(context.getString(R.string.backup_conflicts_found, found.size))
                }
            } catch (e: Exception) {
                onStatus(context.getString(R.string.backup_import_failed, context.userError(e, R.string.error_unknown)))
            } finally { busy = false }
        }
    }
    OutlinedButton(
        onClick = { launcher.launch(arrayOf("*/*")) },
        enabled = !busy, shape = FieldShape,
    ) { Text(stringResource(R.string.backup_import)) }

    LaunchedEffect(pending, index) {
        val bundle = pending ?: return@LaunchedEffect
        if (index < conflicts.size) return@LaunchedEffect
        busy = true
        onStatus(context.getString(R.string.backup_applying))
        try {
            val summary = app.repository.importBundle(bundle, resolutions, actor)
            onStatus(summaryText(context, summary, role))
        } catch (e: Exception) {
            onStatus(context.getString(R.string.backup_import_failed, context.userError(e, R.string.error_unknown)))
        } finally {
            pending = null
            conflicts = emptyList()
            resolutions = emptyMap()
            busy = false
        }
    }

    val current = pending
    if (current != null && index < conflicts.size) {
        val conflict = conflicts[index]
        AlertDialog(
            onDismissRequest = { pending = null; conflicts = emptyList() },
            title = { Text(stringResource(R.string.backup_conflict_progress, index + 1, conflicts.size)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(conflict.incoming.name, style = MaterialTheme.typography.titleMedium)
                    Text(conflictDescription(context, conflict), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.backup_conflict_question),
                        style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    conflictOptions(context, conflict).forEach { (label, resolution) ->
                        OutlinedButton(
                            onClick = {
                                resolutions = resolutions + (conflict.incoming.id to resolution)
                                index++
                            },
                            modifier = Modifier.fillMaxWidth(), shape = FieldShape,
                        ) { Text(label) }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pending = null; conflicts = emptyList() }) {
                    Text(stringResource(R.string.backup_cancel_import))
                }
            },
        )
    }
}

private fun conflictOptions(context: Context, conflict: ProductConflict): List<Pair<String, ConflictResolution>> =
    when (conflict.kind) {
        ConflictKind.SAME_ID -> listOf(
            context.getString(R.string.backup_keep_local) to ConflictResolution.LOCAL,
            context.getString(R.string.backup_take_file) to ConflictResolution.JSON,
            context.getString(R.string.backup_merge_batches) to ConflictResolution.MERGE,
        )
        ConflictKind.BARCODE -> listOf(
            context.getString(R.string.backup_barcode_keep_local) to ConflictResolution.LOCAL,
            context.getString(R.string.backup_barcode_take_file) to ConflictResolution.JSON,
            context.getString(R.string.backup_barcode_merge) to ConflictResolution.MERGE,
        )
    }

private fun conflictDescription(context: Context, conflict: ProductConflict): String = when (conflict.kind) {
    ConflictKind.SAME_ID -> buildString {
        if (conflict.metadataDiffers) {
            append(context.getString(R.string.backup_local_metadata, conflict.local.name,
                conflict.local.description.ifBlank { context.getString(R.string.backup_no_description) },
                context.productTypeLabel(conflict.local.type), conflict.local.barcode ?: context.getString(R.string.backup_no_code)))
            append(' ')
            append(context.getString(R.string.backup_file_metadata, conflict.incoming.name,
                conflict.incoming.description.ifBlank { context.getString(R.string.backup_no_description) },
                context.productTypeLabel(conflict.incoming.type), conflict.incoming.barcode ?: context.getString(R.string.backup_no_code)))
        }
        if (conflict.stockDiffers) {
            if (conflict.metadataDiffers) append(' ')
            append(context.getString(R.string.backup_stock_difference, conflict.localQuantity, conflict.incomingQuantity))
        }
    }
    ConflictKind.BARCODE -> context.getString(R.string.backup_barcode_conflict,
        conflict.incoming.barcode, conflict.local.name, conflict.incoming.name)
}

private fun summaryText(context: Context, summary: ImportSummary, role: String): String = buildString {
    append(context.getString(R.string.backup_summary_movements, summary.eventsImported, summary.eventsOnlyLocal).trim())
    append(' ')
    append(context.getString(R.string.backup_summary_products, summary.productsImported, summary.productsUpdated,
        summary.productsMerged, summary.productsKeptLocal).trim())
    if (summary.clearedBarcodes > 0) {
        append(' ')
        append(context.getString(R.string.backup_summary_codes, summary.clearedBarcodes).trim())
    }
    append(' ')
    append(context.getString(R.string.backup_summary_batches, summary.batchesImported))
    if (summary.batchesSkipped > 0) {
        append(context.getString(R.string.backup_summary_skipped_batches, summary.batchesSkipped))
    }
    append(". ")
    append(context.getString(R.string.backup_summary_members, summary.membersImported).trim().removePrefix(".").trimStart())
    if (summary.membersSkipped > 0) {
        append(context.getString(R.string.backup_summary_skipped_members, summary.membersSkipped))
    }
    append(". ")
    if (summary.logImported > 0 || summary.logSkipped > 0) {
        append(' ')
        append(context.getString(R.string.backup_summary_log, summary.logImported))
    }
    if (role == "client") {
        append(' ')
        append(context.getString(R.string.backup_summary_client_warning))
    }
}
