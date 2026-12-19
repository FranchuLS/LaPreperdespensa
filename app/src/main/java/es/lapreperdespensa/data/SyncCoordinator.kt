package es.lapreperdespensa.data

import android.content.Context
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.CancellationException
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
            if (e is CancellationException) throw e
            val relocated = if (e is IOException) findAuthenticated(wifi, central) else null
            if (relocated != null) {
                lastVerifiedAt.value = System.currentTimeMillis()
                status.value = "Central encontrado y autenticado en ${relocated.host}:${relocated.port}; no se enviaron datos"
                true
            } else {
                status.value = failure(central, e) +
                    if (e is IOException) "; búsqueda Wi-Fi sin central autorizado. Puedes introducir la IP manualmente."
                    else ""
                false
            }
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
        var discoveryFailed = false
        try {
            val client = LanClient(DeviceCredentials(), wifi)
            val pending = repository.pendingSyncOperations()
            var destination = central
            val response = try {
                client.sync(central.host, central.port, central.fingerprint, central.memberId,
                    pending, config.cursor)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val relocated = if (e is IOException) findAuthenticated(wifi, central) else null
                if (e is IOException && relocated == null) discoveryFailed = true
                if (relocated == null) throw e
                destination = relocated
                client.sync(relocated.host, relocated.port, relocated.fingerprint, relocated.memberId,
                    pending, config.cursor)
            }
            repository.applySyncResponse(response)
            settings.recordCursor(response.cursor)
            lastVerifiedAt.value = System.currentTimeMillis()
            status.value = if (response.receipts.any { it.conflict != null }) {
                "Conectado a ${destination.host}:${destination.port}: ${response.receipts.size} enviados, " +
                    "${response.entries.size} recibidos; revisa los conflictos"
            } else "Conectado a ${destination.host}:${destination.port}: " +
                "${response.receipts.size} enviados, ${response.entries.size} recibidos"
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            status.value = failure(central, e) +
                if (discoveryFailed) "; búsqueda Wi-Fi sin central autorizado. Revisa la IP manualmente." else ""
            false
        }
    }

    private suspend fun findAuthenticated(wifi: android.net.Network, central: PairedCentral): PairedCentral? {
        status.value = "Buscando el central autorizado en esta Wi-Fi…"
        val candidates = try {
            LanDiscovery.find(context, wifi, central.fingerprint)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        val client = LanClient(DeviceCredentials(), wifi)
        for (endpoint in candidates.take(4)) {
            val authenticated = try {
                client.probe(endpoint.host, endpoint.port, central.fingerprint, central.memberId)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // An mDNS announcement is untrusted. Never save an unauthenticated address.
                false
            }
            if (!authenticated) continue
            // Preserve TLS identity, member, cursor, local inventory and PIN.
            settings.updateEndpoint(endpoint.host, endpoint.port)
            return central.copy(host = endpoint.host, port = endpoint.port)
        }
        return null
    }

    private fun failure(central: PairedCentral, error: Exception): String =
        when (error) {
            is ConnectException -> "Sin conexión con ${central.host}:${central.port}. Comprueba IP, puerto y que el central esté iniciado."
            is SocketTimeoutException -> "Tiempo agotado al conectar con ${central.host}:${central.port}. Comprueba la Wi-Fi."
            is SSLHandshakeException -> "El certificado TLS del central no coincide o falló la conexión cifrada. No se envió inventario."
            else -> "No se pudo sincronizar con ${central.host}:${central.port}: ${error.message ?: error.javaClass.simpleName}"
        }
}
