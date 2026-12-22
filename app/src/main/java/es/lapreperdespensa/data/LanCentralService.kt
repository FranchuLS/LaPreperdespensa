package es.lapreperdespensa.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import es.lapreperdespensa.PreperApp
import es.lapreperdespensa.R
import es.lapreperdespensa.i18n.ResourceText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class LanCentralService : Service() {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val binding = Mutex()
    @Volatile private var running = false
    @Volatile private var starting: LanCentralServer? = null
    private var observingWifi = false
    private var boundHost: String? = null
    private var boundPort: Int? = null
    private val app get() = application as PreperApp
    private val connectivity get() = getSystemService(ConnectivityManager::class.java)
    private val notifications get() = getSystemService(NotificationManager::class.java)
    private val advertiser by lazy {
        LanAdvertiser(this) { app.centralRuntime.discoveryStatus.value = it }
    }

    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()
        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = refresh()
        override fun onLost(network: Network) = refresh(network)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.central_channel), NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val wasRunning = running
        running = true
        app.centralRuntime.isRunning.value = true
        if (!wasRunning) {
            try {
                val initial = notification(getString(R.string.central_checking_wifi))
                if (Build.VERSION.SDK_INT >= 29) {
                    startForeground(23, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
                } else {
                    startForeground(23, initial)
                }
            } catch (e: Exception) {
                app.centralRuntime.error.value = getString(R.string.central_start_failed)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        if (!observingWifi) {
            observingWifi = true
            try {
                connectivity.registerNetworkCallback(
                    NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
                    wifiCallback,
                )
            } catch (e: Exception) {
                app.centralRuntime.error.value = getString(R.string.central_observe_failed)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        refresh()
        // A system-reclaimed process can restart the foreground central. Explicit stop uses stopSelf().
        return START_STICKY
    }

    private fun refresh(lost: Network? = null) {
        scope.launch {
            binding.withLock {
                if (!running) return@withLock
                val network = LanWifi.network(this@LanCentralService, lost)
                val host = network?.let { LanWifi.host(this@LanCentralService, it) }
                val port = app.syncSettings.configuration.first().centralPort
                if (host == boundHost && port == boundPort && app.centralRuntime.server != null) {
                    return@withLock
                }
                closeListener()
                if (host == null) {
                    app.centralRuntime.status.value = ResourceText(R.string.central_waiting_wifi)
                    notifications.notify(23, notification(getString(R.string.central_offline_notification)))
                    return@withLock
                }
                app.centralRuntime.status.value = ResourceText(R.string.central_opening, listOf(host, port))
                val central = LanCentralServer(
                    DeviceCredentials(),
                    DeviceRegistry(app.database, DeviceCredentials()),
                    CentralInventoryProcessor(app.database),
                )
                starting = central
                try {
                    app.repository.bootstrapCentralOutbox()
                    val ticket = central.start(host, port)
                    if (!running) {
                        central.stop()
                        return@withLock
                    }
                    boundHost = host
                    boundPort = port
                    app.centralRuntime.error.value = null
                    app.centralRuntime.setActive(central, ticket)
                    notifications.notify(23, notification(getString(R.string.central_listening, host, port)))
                    advertiser.start(network, ticket)
                } catch (e: Exception) {
                    central.stop()
                    app.centralRuntime.error.value = getString(R.string.central_listen_failed, host, port)
                    app.centralRuntime.status.value = ResourceText(R.string.central_open_error, listOf(host, port))
                    notifications.notify(23, notification(getString(R.string.central_error_notification, host, port)))
                } finally {
                    starting = null
                }
            }
        }
    }

    private fun closeListener() {
        advertiser.stop()
        starting?.stop()
        app.centralRuntime.server?.stop()
        app.centralRuntime.setActive(null, null)
        boundHost = null
        boundPort = null
    }

    private fun notification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.central_notification_title))
            .setContentText(text)
            .setOngoing(true)
            .build()

    override fun onDestroy() {
        running = false
        app.centralRuntime.isRunning.value = false
        if (observingWifi) connectivity.unregisterNetworkCallback(wifiCallback)
        scope.cancel()
        runBlocking { binding.withLock { closeListener() } }
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "es.lapreperdespensa.STOP_CENTRAL"
        private const val CHANNEL = "central_lan"
    }
}
