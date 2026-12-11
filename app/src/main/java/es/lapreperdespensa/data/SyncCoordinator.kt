package es.lapreperdespensa.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SyncCoordinator(
    private val context: Context,
    private val settings: SyncSettings,
    private val repository: InventoryRepository,
) {
    val status = MutableStateFlow("Sin sincronizar")
    private val mutex = Mutex()

    suspend fun synchronize(): Boolean = mutex.withLock {
        val config = settings.configuration.first()
        val central = config.central ?: run {
            status.value = "Este móvil todavía no está emparejado"
            return@withLock false
        }
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager.activeNetwork
        if (manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) {
            status.value = "Sin Wi-Fi: cambios pendientes en este móvil"
            return@withLock false
        }
        status.value = "Sincronizando…"
        try {
            val response = LanClient(DeviceCredentials()).sync(
                central.host, central.port, central.fingerprint, central.memberId,
                repository.pendingSyncOperations(), config.cursor,
            )
            repository.applySyncResponse(response)
            settings.recordCursor(response.cursor)
            status.value = if (response.receipts.any { it.conflict != null }) {
                "Sincronizado; revisa las operaciones en conflicto"
            } else "Sincronizado con el central"
            true
        } catch (e: Exception) {
            status.value = "No se pudo sincronizar: ${e.message ?: "central no disponible"}"
            false
        }
    }
}
