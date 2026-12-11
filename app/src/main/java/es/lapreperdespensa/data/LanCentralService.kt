package es.lapreperdespensa.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import es.lapreperdespensa.PreperApp
import es.lapreperdespensa.R
import java.net.Inet4Address
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LanCentralService : Service() {
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    @Volatile private var running = false
    @Volatile private var starting: LanCentralServer? = null
    private var startRequested = false
    private val app get() = application as PreperApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL, "Central de la despensa", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Central de la preperdespensa")
            .setContentText("Disponible solo en esta red Wi-Fi; toca la app para gestionarlo.")
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(23, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(23, notification)
            }
        } catch (e: Exception) {
            app.centralRuntime.error.value = e.message ?: "Android no permitió iniciar el central"
            stopSelf()
            return START_NOT_STICKY
        }
        if (app.centralRuntime.server == null && !startRequested) {
            startRequested = true
            scope.launch {
            val central = LanCentralServer(
                DeviceCredentials(),
                DeviceRegistry(app.database, DeviceCredentials()),
                CentralInventoryProcessor(app.database),
            )
            starting = central
            try {
                app.repository.bootstrapCentralOutbox()
                val host = wifiHost()
                val ticket = central.start(host)
                if (!running) {
                    central.stop()
                    return@launch
                }
                app.centralRuntime.error.value = null
                app.centralRuntime.setActive(central, ticket)
            } catch (e: Exception) {
                central.stop()
                app.centralRuntime.error.value = e.message ?: "El central no pudo abrir el puerto Wi-Fi"
                stopSelf()
            } finally {
                starting = null
            }
            }
        }
        return START_NOT_STICKY
    }

    private fun wifiHost(): String {
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val network = connectivity.activeNetwork ?: error("Conecta el central a la Wi-Fi doméstica")
        val caps = connectivity.getNetworkCapabilities(network)
        check(caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            "La conexión activa no es Wi-Fi"
        }
        val addresses = connectivity.getLinkProperties(network)?.linkAddresses.orEmpty()
        return addresses.asSequence().map { it.address }
            .filterIsInstance<Inet4Address>().map { it.hostAddress ?: "" }
            .firstOrNull {
                runCatching { PairingTicket(it, 1, "00".repeat(32), "a".repeat(43), 1) }.isSuccess
            } ?: error("La Wi-Fi no tiene dirección IPv4 privada")
    }

    override fun onDestroy() {
        running = false
        startRequested = false
        starting?.stop()
        app.centralRuntime.server?.stop()
        app.centralRuntime.setActive(null, null)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "es.lapreperdespensa.STOP_CENTRAL"
        private const val CHANNEL = "central_lan"
    }
}
