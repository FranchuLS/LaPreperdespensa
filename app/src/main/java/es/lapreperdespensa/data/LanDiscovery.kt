package es.lapreperdespensa.data

import android.content.Context
import android.net.Network
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import java.net.Inet4Address
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

/** DNS-SD only suggests an address. The pinned TLS handshake and device proof authorize it. */
internal object LanDiscovery {
    const val SERVICE_TYPE = "_preperdespensa._tcp."
    private const val PREFIX = "Preper-"

    fun serviceName(fingerprint: String): String = PREFIX + fingerprint.take(20)

    fun endpoint(host: String, port: Int, advertisedFingerprint: String?, pinnedFingerprint: String): PairedEndpoint? {
        if (advertisedFingerprint != pinnedFingerprint || port !in 1024..65535) return null
        return runCatching {
            PairingTicket(host, port, pinnedFingerprint, "a".repeat(43), 1)
            PairedEndpoint(host, port)
        }.getOrNull()
    }

    suspend fun find(context: Context, wifi: Network, fingerprint: String): List<PairedEndpoint> {
        val nsd = context.getSystemService(NsdManager::class.java)
        val multicast = context.getSystemService(WifiManager::class.java)
            .createMulticastLock("preper-nsd").apply { setReferenceCounted(false); acquire() }
        val found = Channel<PairedEndpoint>(Channel.UNLIMITED)
        val resolves = AtomicInteger()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStopDiscoveryFailed(type: String, errorCode: Int) = Unit
            override fun onServiceLost(info: NsdServiceInfo) = Unit
            override fun onStartDiscoveryFailed(type: String, errorCode: Int) { found.close() }

            override fun onServiceFound(info: NsdServiceInfo) {
                if (!info.serviceName.startsWith(serviceName(fingerprint)) ||
                    resolves.incrementAndGet() > 8) return
                @Suppress("DEPRECATION")
                val resolver = object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        if (Build.VERSION.SDK_INT >= 33 && serviceInfo.network != null &&
                            serviceInfo.network != wifi) return
                        val advertised = serviceInfo.attributes["fp"]?.toString(Charsets.UTF_8)
                        val addresses = if (Build.VERSION.SDK_INT >= 34) serviceInfo.hostAddresses
                        else listOfNotNull(serviceInfo.host)
                        addresses.filterIsInstance<Inet4Address>().forEach { ip ->
                            endpoint(ip.hostAddress ?: return@forEach, serviceInfo.port,
                                advertised, fingerprint)?.let { found.trySend(it) }
                        }
                    }
                }
                runCatching { nsd.resolveService(info, resolver) }
            }
        }
        return try {
            if (Build.VERSION.SDK_INT >= 33) {
                nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, wifi,
                    context.mainExecutor, listener)
            } else {
                @Suppress("DEPRECATION")
                nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
            }
            val candidates = mutableListOf<PairedEndpoint>()
            withTimeoutOrNull(4_000) {
                while (candidates.size < 8) {
                    val next = found.receiveCatching().getOrNull() ?: break
                    if (next !in candidates) candidates += next
                }
            }
            candidates
        } finally {
            runCatching { nsd.stopServiceDiscovery(listener) }
            found.close()
            multicast.release()
        }
    }
}

internal data class PairedEndpoint(val host: String, val port: Int)

/** Scoped to one listening socket and its Wi-Fi interface; never advertises a stopped server. */
internal class LanAdvertiser(private val context: Context, private val onStatus: (es.lapreperdespensa.i18n.ResourceText) -> Unit) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private var listener: NsdManager.RegistrationListener? = null

    @Synchronized
    fun start(network: Network, ticket: PairingTicket) {
        stop()
        val info = NsdServiceInfo().apply {
            serviceName = LanDiscovery.serviceName(ticket.certificateSha256)
            serviceType = LanDiscovery.SERVICE_TYPE
            port = ticket.port
            setAttribute("fp", ticket.certificateSha256)
            if (Build.VERSION.SDK_INT >= 33) this.network = network
        }
        val callback = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                synchronized(this@LanAdvertiser) {
                    if (listener === this) onStatus(es.lapreperdespensa.i18n.ResourceText(es.lapreperdespensa.R.string.central_discoverable))
                }
            }
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) {
                synchronized(this@LanAdvertiser) {
                    if (listener === this) {
                        listener = null
                        onStatus(es.lapreperdespensa.i18n.ResourceText(es.lapreperdespensa.R.string.central_announce_failed_code, listOf(code)))
                    }
                }
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) = Unit
        }
        listener = callback
        try {
            onStatus(es.lapreperdespensa.i18n.ResourceText(es.lapreperdespensa.R.string.central_announcing))
            nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, callback)
        } catch (e: Exception) {
            listener = null
            onStatus(es.lapreperdespensa.i18n.ResourceText(es.lapreperdespensa.R.string.central_announce_failed))
        }
    }

    @Synchronized
    fun stop() {
        listener?.let { runCatching { nsd.unregisterService(it) } }
        listener = null
        onStatus(es.lapreperdespensa.i18n.ResourceText(es.lapreperdespensa.R.string.central_discovery_stopped))
    }
}
