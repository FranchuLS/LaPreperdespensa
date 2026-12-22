package es.lapreperdespensa.ui.screens

import androidx.compose.ui.res.stringResource
import es.lapreperdespensa.R
import es.lapreperdespensa.i18n.userError
import es.lapreperdespensa.i18n.userReason
import es.lapreperdespensa.i18n.localDateTime
import es.lapreperdespensa.i18n.ResourceText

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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf("") }
    Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.sync_setup_title))
        Text(stringResource(R.string.sync_setup_text))
        Button(onClick = {
            scope.launch { runCatching { app.syncSettings.configureCentral() }
                .onFailure { error = context.userError(it, R.string.sync_setup_failed) } }
        }) { Text(stringResource(R.string.sync_become_central)) }
        OutlinedButton(onClick = {
            scope.launch { runCatching {
                require(members.isEmpty() && !app.repository.hasExistingInventory() &&
                    app.repository.pendingSyncOperations().isEmpty()
                ) { context.getString(R.string.sync_client_must_start_empty) }
                app.syncSettings.beginClient()
            }
                .onFailure { error = context.userError(it, R.string.sync_setup_failed) } }
        }) { Text(stringResource(R.string.sync_become_client)) }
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
    val centralRunning by app.centralRuntime.isRunning.collectAsStateWithLifecycle()
    val discoveryStatus by app.centralRuntime.discoveryStatus.collectAsStateWithLifecycle()
    val server by app.centralRuntime.serverState.collectAsStateWithLifecycle()
    val candidate by remember(server) {
        server?.pairingCandidate ?: kotlinx.coroutines.flow.MutableStateFlow(null)
    }.collectAsStateWithLifecycle()
    val lastPeer by remember(server) {
        server?.lastPeer ?: kotlinx.coroutines.flow.MutableStateFlow(null)
    }.collectAsStateWithLifecycle()
    val connectionState by remember(server) {
        server?.connectionState ?: kotlinx.coroutines.flow.MutableStateFlow(ResourceText(R.string.sync_no_connection_attempt))
    }.collectAsStateWithLifecycle()
    val connectedDevices by remember(server) {
        server?.connectedDevices ?: kotlinx.coroutines.flow.MutableStateFlow(0)
    }.collectAsStateWithLifecycle()
    var chosenPort by remember(configuration.centralPort) { mutableStateOf(configuration.centralPort.toString()) }
    var confirm by remember { mutableStateOf<Member?>(null) }
    var message by remember { mutableStateOf("") }
    PantryPage(stringResource(R.string.sync_title), stringResource(R.string.sync_central_breadcrumb), onHome) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.sync_central_power))
            Text(stringResource(R.string.sync_central_recovery))
            Text(stringResource(R.string.sync_port_configured, configuration.centralPort))
            Text(stringResource(R.string.sync_central_status, stringResource(centralStatus.id, *centralStatus.args.toTypedArray())))
            Text(stringResource(R.string.sync_discovery_status, stringResource(discoveryStatus.id, *discoveryStatus.args.toTypedArray())))
            Text(stringResource(R.string.sync_network, stringResource(connectionState.id, *connectionState.args.toTypedArray())))
            Text(stringResource(R.string.sync_connected_devices, connectedDevices))
            Text(stringResource(R.string.sync_central_ip_changed))
            if (ticket == null) {
                OutlinedTextField(
                    chosenPort, { chosenPort = it.filter(Char::isDigit).take(5) },
                    label = { Text(stringResource(R.string.sync_port_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    enabled = !centralRunning,
                )
                OutlinedButton(enabled = !centralRunning, onClick = {
                    scope.launch {
                        runCatching { app.syncSettings.setCentralPort(chosenPort.toInt()) }
                            .onSuccess { message = context.getString(R.string.sync_port_saved, chosenPort) }
                            .onFailure { message = context.userError(it, R.string.sync_invalid_port) }
                    }
                }) { Text(stringResource(R.string.sync_save_port)) }
                Button(enabled = chosenPort == configuration.centralPort.toString() &&
                    !centralRunning, onClick = {
                    app.centralRuntime.error.value = null
                    ContextCompat.startForegroundService(context, Intent(context, LanCentralService::class.java))
                }) { Text(stringResource(R.string.sync_start_central)) }
                if (centralStatus.id == R.string.central_open_error || !failure.isNullOrBlank()) {
                    OutlinedButton(onClick = {
                        context.startService(Intent(context, LanCentralService::class.java))
                    }) { Text(stringResource(R.string.sync_retry_port)) }
                }
            } else {
                Text(stringResource(R.string.sync_available_at, ticket!!.host, ticket!!.port))
                Text(stringResource(R.string.sync_change_port))
                TicketImage(ticket!!.asQrText())
                Text(stringResource(R.string.sync_qr_expires))
                Button(enabled = candidate == null, onClick = {
                    runCatching { app.centralRuntime.ticket.value = server?.newTicket() }
                        .onFailure { message = context.userError(it, R.string.sync_qr_refresh_failed) }
                }) { Text(stringResource(R.string.sync_new_qr)) }
            }
            if (centralRunning) {
                OutlinedButton(onClick = {
                    context.startService(Intent(context, LanCentralService::class.java)
                        .setAction(LanCentralService.ACTION_STOP))
                }) { Text(stringResource(R.string.sync_stop_central)) }
            }
            if (lastPeer != null) {
                Text(stringResource(R.string.sync_last_client, lastPeer!!.memberName, context.localDateTime(lastPeer!!.at),
                    stringResource(lastPeer!!.detail.id, *lastPeer!!.detail.args.toTypedArray())))
            } else {
                Text(stringResource(R.string.sync_no_client))
            }
            if (candidate != null) {
                Text(stringResource(R.string.sync_access_request, candidate!!.keyId.take(12)))
                Text(stringResource(R.string.sync_check_qr_identity))
                members.forEach { member ->
                    Button(onClick = { confirm = member }) { Text(stringResource(R.string.sync_authorize_for, member.name)) }
                }
                OutlinedButton(onClick = { server?.denyOnCentral(candidate!!.requestId) }) {
                    Text(stringResource(R.string.sync_reject_device))
                }
            }
            val devices = remember { mutableStateOf(emptyList<es.lapreperdespensa.data.AuthorizedDevice>()) }
            LaunchedEffect(server, ticket, candidate, lastPeer) {
                devices.value = es.lapreperdespensa.data.DeviceRegistry(
                    app.database, DeviceCredentials(),
                ).listedDevices()
            }
            Text(stringResource(R.string.sync_authorized_devices, devices.value.count { it.revokedAt == null }))
            devices.value.forEach {
                Text(stringResource(R.string.sync_device_row, it.keyId.take(12),
                    members.firstOrNull { m -> m.id == it.memberId }?.name ?: stringResource(R.string.sync_historical),
                    it.lastSeenAt?.let { time -> context.localDateTime(time) } ?: stringResource(R.string.sync_never),
                    if (it.revokedAt != null) stringResource(R.string.sync_revoked) else ""))
            }
            Text(stringResource(R.string.sync_recovery_heading), style = MaterialTheme.typography.labelSmall, color = Muted)
            Text(stringResource(R.string.sync_recovery_text))
            JsonExportButton(app) { message = it }
            JsonImportButton(app, actor, configuration.role) { message = it }
            if (!failure.isNullOrBlank()) Text(failure!!)
            if (message.isNotBlank()) Text(message)
        }
    }
    val chosen = confirm
    if (chosen != null) AlertDialog(
        onDismissRequest = { confirm = null },
        title = { Text(stringResource(R.string.sync_authorize_title)) },
        text = { Text(stringResource(R.string.sync_authorize_text, chosen.name)) },
        confirmButton = {
            TextButton(onClick = {
                val requestId = candidate?.requestId
                confirm = null
                if (requestId != null) scope.launch {
                    message = if (server?.approveOnCentral(requestId, chosen.id) == true) {
                        context.getString(R.string.sync_device_authorized)
                    } else context.getString(R.string.sync_authorize_failed)
                }
            }) { Text(stringResource(R.string.sync_authorize)) }
        },
        dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.list_cancel)) } },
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
    Image(bitmap, contentDescription = stringResource(R.string.sync_qr_description), modifier = Modifier.fillMaxWidth())
}

@Composable
fun ClientPairingScreen(app: PreperApp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var qrText by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.pair_title))
        Text(stringResource(R.string.pair_text))
        if (scanning) BarcodeScanner(onResult = { qrText = it; scanning = false }, onCancel = { scanning = false })
        else Button(onClick = { scanning = true }) { Text(stringResource(R.string.pair_scan_qr)) }
        OutlinedTextField(qrText, { qrText = it.take(256) }, label = { Text(stringResource(R.string.pair_paste_qr)) })
        Button(enabled = !busy && qrText.isNotBlank(), onClick = {
            busy = true
            scope.launch {
                try {
                    val ticket = PairingTicket.parse(qrText)
                    ticket.requireNotExpired()
                    val network = LanWifi.network(app)
                        ?: error(context.getString(R.string.sync_no_private_wifi))
                    val result = LanClient(DeviceCredentials(), network).pair(ticket)
                    // Adopt the central's identity before saving the pairing: the
                    // sequence baseline must be reset and local members aligned.
                    app.repository.adoptPairedIdentity(
                        result.memberId, result.memberName, app.session.activeName.first(),
                    )
                    app.syncSettings.configureClient(ticket, result)
                } catch (e: Exception) {
                    error = context.userError(e, R.string.pair_failed)
                } finally { busy = false }
            }
        }) { Text(if (busy) stringResource(R.string.pair_waiting) else stringResource(R.string.pair_request)) }
        if (error.isNotBlank()) Text(error)
    }
}

@Composable
fun ClientPinScreen(app: PreperApp, configuration: SyncConfiguration) {
    val context = LocalContext.current
    val identity = configuration.central ?: return
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.pin_greeting, identity.memberName))
        OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text(stringResource(R.string.pin_label)) })
        Button(enabled = pin.length in 4..8, onClick = {
            scope.launch {
                try {
                    app.session.registerPaired(PairingResult(identity.memberId, identity.memberName), pin)
                } catch (e: Exception) { message = context.userError(e, R.string.pin_create_failed) }
            }
        }) { Text(stringResource(R.string.pin_save_local)) }
        if (message.isNotBlank()) Text(message)
    }
}

@Composable
fun ClientSyncScreen(app: PreperApp, configuration: SyncConfiguration, actor: Member, onHome: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by app.syncCoordinator.status.collectAsStateWithLifecycle()
    val lastVerifiedAt by app.syncCoordinator.lastVerifiedAt.collectAsStateWithLifecycle()
    val conflicts by app.repository.conflicts().collectAsStateWithLifecycle(initialValue = emptyList())
    var address by remember(configuration.central?.host) { mutableStateOf(configuration.central?.host.orEmpty()) }
    var portInput by remember(configuration.central?.port) { mutableStateOf(configuration.central?.port?.toString().orEmpty()) }
    var message by remember { mutableStateOf("") }
    var confirmCentral by remember { mutableStateOf(false) }
    var confirmRelink by remember { mutableStateOf(false) }
    PantryPage(stringResource(R.string.sync_title), stringResource(R.string.sync_client_breadcrumb), onHome) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(status)
            Text(stringResource(R.string.sync_configured_central, configuration.central?.host ?: "", configuration.central?.port ?: 0))
            Text(stringResource(R.string.sync_ip_search_explanation))
            Text(stringResource(R.string.sync_last_verified, lastVerifiedAt?.let { context.localDateTime(it) } ?: stringResource(R.string.sync_none_this_session)))
            Text(stringResource(R.string.sync_last_success, configuration.lastSuccessAt?.let { context.localDateTime(it) } ?: stringResource(R.string.sync_never)))
            Text(stringResource(R.string.sync_manual_ip_hint))
            OutlinedButton(onClick = { scope.launch { app.syncCoordinator.checkConnection() } }) {
                Text(stringResource(R.string.sync_check_connection))
            }
            Button(onClick = { scope.launch { app.syncCoordinator.synchronize() } }) {
                Text(stringResource(R.string.sync_now))
            }
            Text(stringResource(R.string.sync_offline_hint))
            Text(stringResource(R.string.sync_recovery_heading_client), style = MaterialTheme.typography.labelSmall, color = Muted)
            Text(stringResource(R.string.sync_recovery_client_text))
            OutlinedButton(onClick = { confirmCentral = true }) { Text(stringResource(R.string.sync_become_central_button)) }
            JsonImportButton(app, actor, configuration.role) { message = it }
            Text(stringResource(R.string.sync_relink_hint))
            OutlinedButton(onClick = { confirmRelink = true }) { Text(stringResource(R.string.sync_relink_button)) }
            OutlinedTextField(address, { address = it }, label = { Text(stringResource(R.string.sync_ip_label)) })
            OutlinedTextField(portInput, { portInput = it.filter(Char::isDigit).take(5) },
                label = { Text(stringResource(R.string.sync_port_short_label)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedButton(onClick = {
                scope.launch {
                    runCatching { app.syncSettings.updateEndpoint(address.trim(), portInput.toInt()) }
                        .onSuccess { message = context.getString(R.string.sync_endpoint_saved) }
                        .onFailure { message = context.userError(it, R.string.sync_invalid_endpoint) }
                }
            }) { Text(stringResource(R.string.sync_save_endpoint)) }
            if (message.isNotBlank()) Text(message)
            Text(stringResource(R.string.sync_conflicts_count, conflicts.size))
            conflicts.forEach {
                val operation = remember(it.payload) { runCatching { es.lapreperdespensa.data.SyncOperationCodec.decode(it.payload) }.getOrNull() }
                Text(stringResource(R.string.sync_operation_conflict, operation?.productName ?: stringResource(R.string.sync_operation), context.userReason(it.reason)))
            }
        }
    }
    if (confirmCentral) AlertDialog(
        onDismissRequest = { confirmCentral = false },
        title = { Text(stringResource(R.string.sync_become_confirm_title)) },
        text = { Text(stringResource(R.string.sync_become_confirm_text)) },
        confirmButton = {
            TextButton(onClick = {
                confirmCentral = false
                scope.launch {
                    runCatching { app.syncSettings.becomeCentral() }
                        .onSuccess { message = context.getString(R.string.sync_became_central) }
                        .onFailure { message = context.userError(it, R.string.sync_role_failed) }
                }
            }) { Text(stringResource(R.string.sync_become_central_button)) }
        },
        dismissButton = { TextButton(onClick = { confirmCentral = false }) { Text(stringResource(R.string.list_cancel)) } },
    )
    if (confirmRelink) AlertDialog(
        onDismissRequest = { confirmRelink = false },
        title = { Text(stringResource(R.string.sync_relink_confirm_title)) },
        text = { Text(stringResource(R.string.sync_relink_confirm_text)) },
        confirmButton = {
            TextButton(onClick = {
                confirmRelink = false
                scope.launch {
                    runCatching { app.syncSettings.relinkClient() }
                        .onSuccess { message = context.getString(R.string.sync_relink_success) }
                        .onFailure { message = context.userError(it, R.string.sync_relink_failed) }
                }
            }) { Text(stringResource(R.string.sync_relink_action)) }
        },
        dismissButton = { TextButton(onClick = { confirmRelink = false }) { Text(stringResource(R.string.list_cancel)) } },
    )
}
