package es.lapreperdespensa.data

import kotlinx.coroutines.flow.MutableStateFlow

/** Process-local server handle. Android may kill it; the UI must show stopped. */
class CentralRuntime {
    val ticket = MutableStateFlow<PairingTicket?>(null)
    val error = MutableStateFlow<String?>(null)
    val status = MutableStateFlow("Detenido")
    val discoveryStatus = MutableStateFlow("Descubrimiento detenido")
    /** Observable so the sync screen re-keys its flows when the server starts or is replaced. */
    val serverState = MutableStateFlow<LanCentralServer?>(null)
    var server: LanCentralServer? = null
        private set

    @Synchronized
    fun setActive(value: LanCentralServer?, currentTicket: PairingTicket?) {
        server = value
        serverState.value = value
        ticket.value = currentTicket
        status.value = if (currentTicket == null) "Detenido" else "Escuchando en ${currentTicket.host}:${currentTicket.port}"
    }
}
