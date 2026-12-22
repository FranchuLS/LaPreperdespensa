package es.lapreperdespensa.data

import android.content.Context
import es.lapreperdespensa.R
import es.lapreperdespensa.i18n.userError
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
    val status = MutableStateFlow(context.getString(R.string.sync_status_idle))
    val lastVerifiedAt = MutableStateFlow<Long?>(null)
    private val mutex = Mutex()

    fun resetLocalizedStatus() {
        status.value = context.getString(R.string.sync_status_idle)
    }

    suspend fun checkConnection(): Boolean = mutex.withLock {
        val central = settings.configuration.first().central ?: run {
            status.value = context.getString(R.string.sync_status_unpaired)
            return@withLock false
        }
        val wifi = LanWifi.network(context) ?: run {
            status.value = context.getString(R.string.sync_status_no_private_wifi)
            return@withLock false
        }
        status.value = context.getString(R.string.sync_status_checking, central.host, central.port)
        try {
            LanClient(DeviceCredentials(), wifi).probe(
                central.host, central.port, central.fingerprint, central.memberId,
            )
            lastVerifiedAt.value = System.currentTimeMillis()
            status.value = context.getString(R.string.sync_status_verified, central.host, central.port)
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val relocated = if (e is IOException) findAuthenticated(wifi, central) else null
            if (relocated != null) {
                lastVerifiedAt.value = System.currentTimeMillis()
                status.value = context.getString(R.string.sync_status_found, relocated.host, relocated.port)
                true
            } else {
                status.value = failure(central, e) +
                    if (e is IOException) context.getString(R.string.sync_status_discovery_failed_manual)
                    else ""
                false
            }
        }
    }

    suspend fun synchronize(): Boolean = mutex.withLock {
        val config = settings.configuration.first()
        val central = config.central ?: run {
            status.value = context.getString(R.string.sync_status_unpaired)
            return@withLock false
        }
        val wifi = LanWifi.network(context)
        if (wifi == null) {
            status.value = context.getString(R.string.sync_status_offline_pending)
            return@withLock false
        }
        status.value = context.getString(R.string.sync_status_syncing)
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
                context.getString(R.string.sync_status_conflicts, destination.host, destination.port,
                    response.receipts.size, response.entries.size)
            } else context.getString(R.string.sync_status_complete, destination.host, destination.port,
                response.receipts.size, response.entries.size)
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            status.value = failure(central, e) +
                if (discoveryFailed) context.getString(R.string.sync_status_discovery_failed) else ""
            false
        }
    }

    private suspend fun findAuthenticated(wifi: android.net.Network, central: PairedCentral): PairedCentral? {
        status.value = context.getString(R.string.sync_status_searching)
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
            is ConnectException -> context.getString(R.string.sync_status_connect_failed, central.host, central.port)
            is SocketTimeoutException -> context.getString(R.string.sync_status_timeout, central.host, central.port)
            is SSLHandshakeException -> context.getString(R.string.sync_status_tls_failed)
            else -> context.getString(R.string.sync_status_failed, central.host, central.port,
                context.userError(error, R.string.error_unknown))
        }
}
