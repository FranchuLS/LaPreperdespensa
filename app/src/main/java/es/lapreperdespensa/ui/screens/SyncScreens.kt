package es.lapreperdespensa.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import es.lapreperdespensa.PreperApp
import es.lapreperdespensa.data.DeviceCredentials
import es.lapreperdespensa.data.LanCentralService
import es.lapreperdespensa.data.LanClient
import es.lapreperdespensa.data.LanWifi
import es.lapreperdespensa.data.Member
import es.lapreperdespensa.data.PairingResult
import es.lapreperdespensa.data.PairingTicket
import es.lapreperdespensa.data.SyncConfiguration
import es.lapreperdespensa.ui.components.BarcodeScanner
import es.lapreperdespensa.ui.components.PantryPage
import es.lapreperdespensa.ui.theme.Muted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun ChooseSyncRole(app: PreperApp, members: List<Member>) {
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf("") }
    Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Configurar hogar")
        Text("Elige en qué móvil estará el central. Esta elección no cambia automáticamente.")
        Button(onClick = {
            scope.launch { runCatching { app.syncSettings.configureCentral() }
                .onFailure { error = it.message ?: "No se pudo configurar" } }
        }) { Text("Este móvil será el Central") }
        OutlinedButton(onClick = {
            scope.launch { runCatching {
                require(members.isEmpty() && !app.repository.hasExistingInventory() &&
                    app.repository.pendingSyncOperations().isEmpty()
                ) { "Este cliente debe empezar sin datos locales. No se borrará el historial existente." }
                app.syncSettings.beginClient()
            }
                .onFailure { error = it.message ?: "No se pudo configurar" } }
        }) { Text("Este móvil será un Cliente") }
        if (error.isNotBlank()) Text(error)
    }
}

@Composable
fun CentralSyncScreen(app: PreperApp, configuration: SyncConfiguration, members: List<Member>, actor: Member, onHome: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ticket by app.centralRuntime.ticket.collectAsStateWithLifecycle()
    val failure by app.centralRuntime.error.collectAsStateWithLifecycle()
    val centralStatus by app.centralRuntime.status.collectAsStateWithLifecycle()
    val discoveryStatus by app.centralRuntime.discoveryStatus.collectAsStateWithLifecycle()
    val server by app.centralRuntime.serverState.collectAsStateWithLifecycle()
    val candidate by remember(server) {
        server?.pairingCandidate ?: kotlinx.coroutines.flow.MutableStateFlow(null)
    }.collectAsStateWithLifecycle()
    val lastPeer by remember(server) {
        server?.lastPeer ?: kotlinx.coroutines.flow.MutableStateFlow(null)
    }.collectAsStateWithLifecycle()
    val connectionState by remember(server) {
        server?.connectionState ?: kotlinx.coroutines.flow.MutableStateFlow("Ningún móvil ha intentado conectar")
    }.collectAsStateWithLifecycle()
    val connectedDevices by remember(server) {
        server?.connectedDevices ?: kotlinx.coroutines.flow.MutableStateFlow(0)
    }.collectAsStateWithLifecycle()
    var chosenPort by remember(configuration.centralPort) { mutableStateOf(configuration.centralPort.toString()) }
    var confirm by remember { mutableStateOf<Member?>(null) }
    var message by remember { mutableStateOf("") }
    PantryPage("Sincronización", "HOGAR / CENTRAL", onHome) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("El central debe seguir encendido, cargando y conectado a la Wi-Fi.")
            Text("Si este central se pierde, otro móvil puede pasar a ser central e importar el JSON que exportas aquí. Exporta la despensa periódicamente y guarda el archivo fuera del móvil.")
            Text("Puerto configurado: ${configuration.centralPort}. Solo está abierto cuando el estado indica «Escuchando».")
            Text("Estado del central: $centralStatus")
            Text("Búsqueda automática: $discoveryStatus")
            Text("Red: $connectionState")
            Text("Dispositivos conectados ahora: $connectedDevices")
            Text("Si cambia la IP del central, reabre el mismo puerto y se anuncia de nuevo. Si la red bloquea el descubrimiento, actualiza la IP en los clientes.")
            if (ticket == null) {
                OutlinedTextField(
                    chosenPort, { chosenPort = it.filter(Char::isDigit).take(5) },
                    label = { Text("Puerto del central (1024–65535)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    enabled = centralStatus == "Detenido",
                )
                OutlinedButton(enabled = centralStatus == "Detenido", onClick = {
                    scope.launch {
                        runCatching { app.syncSettings.setCentralPort(chosenPort.toInt()) }
                            .onSuccess { message = "Puerto guardado: $chosenPort" }
                            .onFailure { message = it.message ?: "Puerto inválido" }
                    }
                }) { Text("Guardar puerto") }
                Button(enabled = chosenPort == configuration.centralPort.toString() &&
                    centralStatus == "Detenido", onClick = {
                    app.centralRuntime.error.value = null
                    ContextCompat.startForegroundService(context, Intent(context, LanCentralService::class.java))
                }) { Text("Iniciar central") }
                if (centralStatus.startsWith("Error")) {
                    OutlinedButton(onClick = {
                        context.startService(Intent(context, LanCentralService::class.java))
                    }) { Text("Reintentar abrir el puerto") }
                }
            } else {
                Text("Disponible en IP ${ticket!!.host} · PUERTO ${ticket!!.port}")
                Text("Para cambiar el puerto: detén el central, guarda el nuevo y vuelve a iniciarlo. En clientes ya vinculados actualiza IP/puerto manualmente.")
                TicketImage(ticket!!.asQrText())
                Text("QR temporal: caduca en 5 minutos. Muéstralo a un cliente cada vez.")
                Button(enabled = candidate == null, onClick = {
                    runCatching { app.centralRuntime.ticket.value = server?.newTicket() }
                        .onFailure { message = it.message ?: "No se pudo renovar" }
                }) { Text("Crear nuevo QR") }
            }
            if (centralStatus != "Detenido") {
                OutlinedButton(onClick = {
                    context.startService(Intent(context, LanCentralService::class.java)
                        .setAction(LanCentralService.ACTION_STOP))
                }) { Text("Detener central") }
            }
            if (lastPeer != null) {
                Text("Último cliente visto: ${lastPeer!!.memberName} · ${java.util.Date(lastPeer!!.at)} · ${lastPeer!!.detail}")
            } else {
                Text("Ningún cliente autenticado desde que se inició este central.")
            }
            if (candidate != null) {
                Text("Un móvil solicita acceso · clave ${candidate!!.keyId.take(12)}…")
                Text("Comprueba que acabas de escanear el QR en ese móvil y elige su identidad.")
                members.forEach { member ->
                    Button(onClick = { confirm = member }) { Text("Autorizar para ${member.name}") }
                }
                OutlinedButton(onClick = { server?.denyOnCentral(candidate!!.requestId) }) {
                    Text("Rechazar móvil")
                }
            }
            val devices = remember { mutableStateOf(emptyList<es.lapreperdespensa.data.AuthorizedDevice>()) }
            LaunchedEffect(server, ticket, candidate, lastPeer) {
                devices.value = es.lapreperdespensa.data.DeviceRegistry(
                    app.database, DeviceCredentials(),
                ).listedDevices()
            }
            Text("Dispositivos autorizados: ${devices.value.count { it.revokedAt == null }}")
            devices.value.forEach {
                Text("Dispositivo ${it.keyId.take(12)}… · ${members.firstOrNull { m -> m.id == it.memberId }?.name ?: "Histórico"}" +
                    " · última conexión: ${it.lastSeenAt?.let { time -> java.util.Date(time) } ?: "nunca"}" +
                    if (it.revokedAt != null) " · REVOCADO" else "")
            }
            Text("RECUPERACIÓN Y MIGRACIÓN", style = MaterialTheme.typography.labelSmall, color = Muted)
            Text("Exporta la despensa a un JSON para llevársela a otro móvil, o importa aquí el JSON del central anterior. " +
                "Al importar se contrastan movimientos de entrada y salida; si un producto difiere, te preguntamos qué hacer.")
            JsonExportButton(app) { message = it }
            JsonImportButton(app, actor, configuration.role) { message = it }
            if (!failure.isNullOrBlank()) Text(failure!!)
            if (message.isNotBlank()) Text(message)
        }
    }
    val chosen = confirm
    if (chosen != null) AlertDialog(
        onDismissRequest = { confirm = null },
        title = { Text("¿Autorizar este móvil?") },
        text = { Text("Se vinculará permanentemente a ${chosen.name}. Confirma solo si acabas de escanear el QR en el cliente.") },
        confirmButton = {
            TextButton(onClick = {
                val requestId = candidate?.requestId
                confirm = null
                if (requestId != null) scope.launch {
                    message = if (server?.approveOnCentral(requestId, chosen.id) == true) {
                        "Móvil autorizado"
                    } else "No se pudo autorizar. Genera otro QR."
                }
            }) { Text("Autorizar") }
        },
        dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancelar") } },
    )
}

@Composable
private fun TicketImage(text: String) {
    val bitmap = remember(text) {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 600, 600)
        Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
                setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            }
        }.asImageBitmap()
    }
    Image(bitmap, contentDescription = "QR para emparejar un móvil", modifier = Modifier.fillMaxWidth())
}

@Composable
fun ClientPairingScreen(app: PreperApp) {
    val scope = rememberCoroutineScope()
    var qrText by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Emparejar cliente")
        Text("En el móvil central, crea tu usuario en Miembros, inicia el central y muestra su QR. El PIN se elegirá aquí.")
        if (scanning) BarcodeScanner(onResult = { qrText = it; scanning = false }, onCancel = { scanning = false })
        else Button(onClick = { scanning = true }) { Text("Escanear QR del central") }
        OutlinedTextField(qrText, { qrText = it.take(256) }, label = { Text("O pega el texto del QR") })
        Button(enabled = !busy && qrText.isNotBlank(), onClick = {
            busy = true
            scope.launch {
                try {
                    val ticket = PairingTicket.parse(qrText)
                    ticket.requireNotExpired()
                    val network = LanWifi.network(app)
                        ?: error("No hay Wi-Fi con dirección IPv4 privada")
                    val result = LanClient(DeviceCredentials(), network).pair(ticket)
                    // Adopt the central's identity before saving the pairing: the
                    // sequence baseline must be reset and local members aligned.
                    app.repository.adoptPairedIdentity(
                        result.memberId, result.memberName, app.session.activeName.first(),
                    )
                    app.syncSettings.configureClient(ticket, result)
                } catch (e: Exception) {
                    error = e.message ?: "No se pudo emparejar"
                } finally { busy = false }
            }
        }) { Text(if (busy) "Esperando autorización en el central…" else "Solicitar emparejamiento") }
        if (error.isNotBlank()) Text(error)
    }
}

@Composable
fun ClientPinScreen(app: PreperApp, configuration: SyncConfiguration) {
    val identity = configuration.central ?: return
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Hola, ${identity.memberName}. Crea tu PIN en este móvil.")
        OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text("PIN · 4 a 8 cifras") })
        Button(enabled = pin.length in 4..8, onClick = {
            scope.launch {
                try {
                    app.session.registerPaired(PairingResult(identity.memberId, identity.memberName), pin)
                } catch (e: Exception) { message = e.message ?: "No se pudo crear el PIN" }
            }
        }) { Text("Guardar PIN local") }
        if (message.isNotBlank()) Text(message)
    }
}

@Composable
fun ClientSyncScreen(app: PreperApp, configuration: SyncConfiguration, actor: Member, onHome: () -> Unit) {
    val scope = rememberCoroutineScope()
    val status by app.syncCoordinator.status.collectAsStateWithLifecycle()
    val lastVerifiedAt by app.syncCoordinator.lastVerifiedAt.collectAsStateWithLifecycle()
    val conflicts by app.repository.conflicts().collectAsStateWithLifecycle(initialValue = emptyList())
    var address by remember(configuration.central?.host) { mutableStateOf(configuration.central?.host.orEmpty()) }
    var portInput by remember(configuration.central?.port) { mutableStateOf(configuration.central?.port?.toString().orEmpty()) }
    var message by remember { mutableStateOf("") }
    var confirmCentral by remember { mutableStateOf(false) }
    var confirmRelink by remember { mutableStateOf(false) }
    PantryPage("Sincronización", "HOGAR / CLIENTE", onHome) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(status)
            Text("Central configurado: ${configuration.central?.host}:${configuration.central?.port}")
            Text("Si esa IP deja de responder, se buscará el central en la Wi-Fi y se guardará su nueva IP solo tras verificar el certificado y la autorización.")
            Text("Última conexión TLS autenticada: ${lastVerifiedAt?.let { java.util.Date(it) } ?: "ninguna en esta sesión"}")
            Text("Último éxito: ${configuration.lastSuccessAt?.let { java.util.Date(it) } ?: "nunca"}")
            Text("Si el router bloquea la búsqueda automática, copia la IP y el puerto que aparecen en el central.")
            OutlinedButton(onClick = { scope.launch { app.syncCoordinator.checkConnection() } }) {
                Text("Comprobar conexión sin enviar datos")
            }
            Button(onClick = { scope.launch { app.syncCoordinator.synchronize() } }) {
                Text("Sincronizar ahora")
            }
            Text("Fuera de casa puedes editar sin conexión; los cambios se enviarán al regresar a la Wi-Fi.")
            Text("RECUPERACIÓN", style = MaterialTheme.typography.labelSmall, color = Muted)
            Text("Si se pierde el central, este móvil puede pasar a ser el nuevo central conservando su inventario, historial y PIN. " +
                "Después importas el JSON exportado por el central anterior y se contrastan los movimientos de entrada y salida; " +
                "si un producto difiere, te preguntamos qué hacer.")
            OutlinedButton(onClick = { confirmCentral = true }) { Text("Pasar a ser central") }
            JsonImportButton(app, actor, configuration.role) { message = it }
            Text("Si este móvil solo cambia de central (por ejemplo, tras recuperar el rol), vuelve a vincularlo con el QR del nuevo central.")
            OutlinedButton(onClick = { confirmRelink = true }) { Text("Re-vincular este móvil") }
            OutlinedTextField(address, { address = it }, label = { Text("IP privada del central") })
            OutlinedTextField(portInput, { portInput = it.filter(Char::isDigit).take(5) },
                label = { Text("Puerto del central") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedButton(onClick = {
                scope.launch {
                    runCatching { app.syncSettings.updateEndpoint(address.trim(), portInput.toInt()) }
                        .onSuccess { message = "IP y puerto guardados; la huella TLS sigue fijada" }
                        .onFailure { message = it.message ?: "IP o puerto inválidos" }
                }
            }) { Text("Guardar IP y puerto") }
            if (message.isNotBlank()) Text(message)
            Text("${conflicts.size} operaciones en conflicto")
            conflicts.forEach {
                val operation = remember(it.payload) { runCatching { es.lapreperdespensa.data.SyncOperationCodec.decode(it.payload) }.getOrNull() }
                Text("${operation?.productName ?: "Operación"} · ${it.reason}. Revisa el inventario antes de corregirlo.")
            }
        }
    }
    if (confirmCentral) AlertDialog(
        onDismissRequest = { confirmCentral = false },
        title = { Text("¿Pasar a ser central?") },
        text = { Text("Este móvil dejará de ser cliente y conservará su inventario, historial y PIN. " +
            "Se olvidará la vinculación con el central actual; después podrás importar el JSON de ese central. " +
            "¿Continuar?") },
        confirmButton = {
            TextButton(onClick = {
                confirmCentral = false
                scope.launch {
                    runCatching { app.syncSettings.becomeCentral() }
                        .onSuccess { message = "Este móvil ya es el central. Importa el JSON del central anterior." }
                        .onFailure { message = it.message ?: "No se pudo cambiar el rol" }
                }
            }) { Text("Pasar a ser central") }
        },
        dismissButton = { TextButton(onClick = { confirmCentral = false }) { Text("Cancelar") } },
    )
    if (confirmRelink) AlertDialog(
        onDismissRequest = { confirmRelink = false },
        title = { Text("¿Re-vincular este móvil?") },
        text = { Text("Volverás al flujo de emparejamiento con el QR del central. No se borrará el inventario ni el historial de este móvil.") },
        confirmButton = {
            TextButton(onClick = {
                confirmRelink = false
                scope.launch {
                    runCatching { app.syncSettings.relinkClient() }
                        .onSuccess { message = "Escanea el QR del nuevo central para re-vincular." }
                        .onFailure { message = it.message ?: "No se pudo re-vincular" }
                }
            }) { Text("Re-vincular") }
        },
        dismissButton = { TextButton(onClick = { confirmRelink = false }) { Text("Cancelar") } },
    )
}
