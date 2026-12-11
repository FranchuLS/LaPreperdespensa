package es.lapreperdespensa.data

import kotlinx.coroutines.flow.MutableStateFlow

/** Process-local server handle. Android may kill it; the UI must show stopped. */
class CentralRuntime {
    val ticket = MutableStateFlow<PairingTicket?>(null)
    val error = MutableStateFlow<String?>(null)
    var server: LanCentralServer? = null
        private set

    @Synchronized
    fun setActive(value: LanCentralServer?, currentTicket: PairingTicket?) {
        server = value
        ticket.value = currentTicket
    }
}
