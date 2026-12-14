package es.lapreperdespensa.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.net.Inet4Address

/** A Wi-Fi may not have Internet and therefore may not be Android's default network. */
object LanWifi {
    fun network(context: Context, exclude: Network? = null): Network? {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        return manager.allNetworks.firstOrNull { network ->
            network != exclude &&
            manager.getNetworkCapabilities(network)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                manager.getLinkProperties(network)?.linkAddresses?.any { address ->
                    address.address is Inet4Address &&
                        runCatching {
                            PairingTicket(address.address.hostAddress!!, 1, "00".repeat(32),
                                "a".repeat(43), 1)
                        }.isSuccess
                } == true
        }
    }

    fun host(context: Context, network: Network): String {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        return manager.getLinkProperties(network)?.linkAddresses.orEmpty()
            .mapNotNull { (it.address as? Inet4Address)?.hostAddress }
            .firstOrNull {
                runCatching { PairingTicket(it, 1, "00".repeat(32), "a".repeat(43), 1) }.isSuccess
            } ?: error("La Wi-Fi no tiene dirección IPv4 privada")
    }
}
