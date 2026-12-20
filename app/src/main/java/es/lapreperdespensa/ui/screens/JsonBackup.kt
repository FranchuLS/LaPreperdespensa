package es.lapreperdespensa.ui.screens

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
import androidx.compose.ui.unit.dp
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
            onStatus("Exportando la despensa…")
            try {
                val json = withContext(Dispatchers.IO) { JsonBackup.toJson(app.repository.exportBundle()) }
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri)
                        ?: error("No se pudo abrir el archivo elegido")
                    output.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
                onStatus("Despensa exportada sin PIN ni claves. Lleva ese archivo al otro móvil e impórtalo desde Sincronización.")
            } catch (e: Exception) {
                onStatus("No se pudo exportar: ${e.message ?: e.javaClass.simpleName}")
            } finally { busy = false }
        }
    }
    OutlinedButton(
        onClick = { launcher.launch("preper-despensa-${LocalDate.now()}.json") },
        enabled = !busy, shape = FieldShape,
    ) { Text("Exportar despensa a JSON") }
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
            onStatus("Leyendo el archivo…")
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: error("No se pudo abrir el archivo")
                }
                val bundle = JsonBackup.parse(text)
                val found = app.repository.detectImportConflicts(bundle)
                if (found.isEmpty()) {
                    val summary = app.repository.importBundle(bundle, emptyMap(), actor)
                    onStatus(summaryText(summary, role))
                } else {
                    pending = bundle
                    conflicts = found
                    index = 0
                    resolutions = emptyMap()
                    onStatus("${found.size} productos en conflicto; resuélvelos para continuar.")
                }
            } catch (e: Exception) {
                onStatus("No se pudo importar: ${e.message ?: e.javaClass.simpleName}")
            } finally { busy = false }
        }
    }
    OutlinedButton(
        onClick = { launcher.launch(arrayOf("*/*")) },
        enabled = !busy, shape = FieldShape,
    ) { Text("Importar JSON…") }

    LaunchedEffect(pending, index) {
        val bundle = pending ?: return@LaunchedEffect
        if (index < conflicts.size) return@LaunchedEffect
        busy = true
        onStatus("Contrastando y aplicando los cambios…")
        try {
            val summary = app.repository.importBundle(bundle, resolutions, actor)
            onStatus(summaryText(summary, role))
        } catch (e: Exception) {
            onStatus("No se pudo importar: ${e.message ?: e.javaClass.simpleName}")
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
            title = { Text("Conflicto ${index + 1} de ${conflicts.size}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(conflict.incoming.name, style = MaterialTheme.typography.titleMedium)
                    Text(conflictDescription(conflict), style = MaterialTheme.typography.bodyMedium)
                    Text("¿Qué hacemos con este producto?",
                        style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    conflictOptions(conflict).forEach { (label, resolution) ->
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
                    Text("Cancelar importación")
                }
            },
        )
    }
}

private fun conflictOptions(conflict: ProductConflict): List<Pair<String, ConflictResolution>> =
    when (conflict.kind) {
        ConflictKind.SAME_ID -> listOf(
            "Conservar el de este móvil" to ConflictResolution.LOCAL,
            "Tomar el del archivo" to ConflictResolution.JSON,
            "Unir: sumar los lotes" to ConflictResolution.MERGE,
        )
        ConflictKind.BARCODE -> listOf(
            "Conservar el de este móvil (no traer el otro)" to ConflictResolution.LOCAL,
            "Traer el del archivo (libera el código aquí)" to ConflictResolution.JSON,
            "Unir: añadir sus lotes a este producto" to ConflictResolution.MERGE,
        )
    }

private fun conflictDescription(conflict: ProductConflict): String = when (conflict.kind) {
    ConflictKind.SAME_ID -> buildString {
        if (conflict.metadataDiffers) {
            append("Datos distintos. Este móvil: «${conflict.local.name}» · ")
            append("${conflict.local.description.ifBlank { "sin descripción" }} · ${conflict.local.type} · ")
            append("código ${conflict.local.barcode ?: "sin código"}. ")
            append("Archivo: «${conflict.incoming.name}» · ")
            append("${conflict.incoming.description.ifBlank { "sin descripción" }} · ${conflict.incoming.type} · ")
            append("código ${conflict.incoming.barcode ?: "sin código"}. ")
        }
        if (conflict.stockDiffers) {
            append("Existencias distintas: aquí ${conflict.localQuantity} uds., " +
                "en el archivo ${conflict.incomingQuantity} uds.")
        }
    }
    ConflictKind.BARCODE -> "El código ${conflict.incoming.barcode} ya pertenece a " +
        "«${conflict.local.name}» en este móvil, y el archivo trae «${conflict.incoming.name}» " +
        "con ese mismo código."
}

private fun summaryText(summary: ImportSummary, role: String): String = buildString {
    append("Importación completada. Movimientos: ${summary.eventsImported} traídos del archivo y ")
    append("${summary.eventsOnlyLocal} solo en este móvil (se conservan). ")
    append("Productos: ${summary.productsImported} nuevos, ${summary.productsUpdated} tomados del archivo, ")
    append("${summary.productsMerged} unidos y ${summary.productsKeptLocal} conservados locales. ")
    if (summary.clearedBarcodes > 0) append("Códigos liberados: ${summary.clearedBarcodes}. ")
    append("Lotes: ${summary.batchesImported} importados")
    if (summary.batchesSkipped > 0) {
        append(", ${summary.batchesSkipped} omitidos por pertenecer a otro producto")
    }
    append(". Miembros: ${summary.membersImported} importados")
    if (summary.membersSkipped > 0) {
        append(", ${summary.membersSkipped} omitidos por nombre ya usado")
    }
    append(". ")
    if (summary.logImported > 0 || summary.logSkipped > 0) {
        append("Secuencia del central: ${summary.logImported} movimientos replicables importados. ")
    }
    if (role == "client") {
        append("Atención: este móvil sigue siendo cliente; si el central no conoce estos datos, " +
            "la sincronización pedirá revisión antes de sobrescribir nada.")
    }
}
