package es.lapreperdespensa.data

import android.content.Context
import java.net.ConnectException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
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
    val lastVerifiedAt = MutableStateFlow<Long?>(null)
    private val mutex = Mutex()

    suspend fun checkConnection(): Boolean = mutex.withLock {
        val central = settings.configuration.first().central ?: run {
            status.value = "Cliente todavía no emparejado"
            return@withLock false
        }
        val wifi = LanWifi.network(context) ?: run {
            status.value = "Sin Wi-Fi local con dirección IPv4 privada"
            return@withLock false
        }
        status.value = "Comprobando ${central.host}:${central.port}…"
        try {
            LanClient(DeviceCredentials(), wifi).probe(
                central.host, central.port, central.fingerprint, central.memberId,
            )
            lastVerifiedAt.value = System.currentTimeMillis()
            status.value = "Conexión TLS y usuario verificados en ${central.host}:${central.port}; no se enviaron datos"
            true
        } catch (e: Exception) {
            status.value = failure(central, e)
            false
        }
    }

    suspend fun synchronize(): Boolean = mutex.withLock {
        val config = settings.configuration.first()
        val central = config.central ?: run {
            status.value = "Este móvil todavía no está emparejado"
            return@withLock false
        }
        val wifi = LanWifi.network(context)
        if (wifi == null) {
            status.value = "Sin Wi-Fi local: cambios pendientes en este móvil"
            return@withLock false
        }
        status.value = "Sincronizando…"
        try {
            val response = LanClient(DeviceCredentials(), wifi).sync(
                central.host, central.port, central.fingerprint, central.memberId,
                repository.pendingSyncOperations(), config.cursor,
            )
            repository.applySyncResponse(response)
            settings.recordCursor(response.cursor)
            lastVerifiedAt.value = System.currentTimeMillis()
            status.value = if (response.receipts.any { it.conflict != null }) {
                "Conectado a ${central.host}:${central.port}: ${response.receipts.size} enviados, " +
                    "${response.entries.size} recibidos; revisa los conflictos"
            } else "Conectado a ${central.host}:${central.port}: " +
                "${response.receipts.size} enviados, ${response.entries.size} recibidos"
            true
        } catch (e: Exception) {
            status.value = failure(central, e)
            false
        }
    }

    private fun failure(central: PairedCentral, error: Exception): String =
        when (error) {
            is ConnectException -> "Sin conexión con ${central.host}:${central.port}. Comprueba IP, puerto y que el central esté iniciado."
            is SocketTimeoutException -> "Tiempo agotado al conectar con ${central.host}:${central.port}. Comprueba la Wi-Fi."
            is SSLHandshakeException -> "El certificado TLS del central no coincide o falló la conexión cifrada. No se envió inventario."
            else -> "No se pudo sincronizar con ${central.host}:${central.port}: ${error.message ?: error.javaClass.simpleName}"
        }
}
