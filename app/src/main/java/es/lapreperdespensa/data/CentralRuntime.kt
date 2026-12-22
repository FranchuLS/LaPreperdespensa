package es.lapreperdespensa.data

import es.lapreperdespensa.R
import es.lapreperdespensa.i18n.ResourceText
import kotlinx.coroutines.flow.MutableStateFlow

/** Process-local server handle. Android may kill it; the UI must show stopped. */
class CentralRuntime {
    val ticket = MutableStateFlow<PairingTicket?>(null)
    val isRunning = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val status = MutableStateFlow(ResourceText(R.string.central_stopped))
    val discoveryStatus = MutableStateFlow(ResourceText(R.string.central_discovery_stopped))
    /** Observable so the sync screen re-keys its flows when the server starts or is replaced. */
    val serverState = MutableStateFlow<LanCentralServer?>(null)
    var server: LanCentralServer? = null
        private set

    @Synchronized
    fun setActive(value: LanCentralServer?, currentTicket: PairingTicket?) {
        server = value
        serverState.value = value
        ticket.value = currentTicket
        status.value = if (currentTicket == null) ResourceText(R.string.central_stopped)
            else ResourceText(R.string.central_listening, listOf(currentTicket.host, currentTicket.port))
    }
}
