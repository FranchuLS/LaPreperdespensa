package es.lapreperdespensa.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.syncDataStore by preferencesDataStore("lan_sync")

data class PairedCentral(
    val host: String,
    val port: Int,
    val fingerprint: String,
    val memberId: String,
    val memberName: String,
)

data class SyncConfiguration(
    val role: String = "unconfigured",
    val centralPort: Int = DEFAULT_CENTRAL_PORT,
    val central: PairedCentral? = null,
    val cursor: Long = 0,
    val lastSuccessAt: Long? = null,
)

const val DEFAULT_CENTRAL_PORT = 46124

class SyncSettings(private val context: Context) {
    private val role = stringPreferencesKey("role")
    private val selectedCentralPort = intPreferencesKey("listening_port")
    private val host = stringPreferencesKey("central_host")
    private val port = intPreferencesKey("central_port")
    private val fingerprint = stringPreferencesKey("central_fingerprint")
    private val memberId = stringPreferencesKey("member_id")
    private val memberName = stringPreferencesKey("member_name")
    private val cursor = longPreferencesKey("cursor")
    private val lastSuccess = longPreferencesKey("last_success")

    val configuration: Flow<SyncConfiguration> = context.syncDataStore.data.map { prefs ->
        val central = if (prefs[host] != null && prefs[port] != null &&
            prefs[fingerprint] != null && prefs[memberId] != null && prefs[memberName] != null
        ) PairedCentral(prefs[host]!!, prefs[port]!!, prefs[fingerprint]!!, prefs[memberId]!!, prefs[memberName]!!)
        else null
        SyncConfiguration(prefs[role] ?: "unconfigured",
            prefs[selectedCentralPort] ?: DEFAULT_CENTRAL_PORT,
            central, prefs[cursor] ?: 0, prefs[lastSuccess])
    }

    suspend fun configureCentral() {
        require(configuration.first().role == "unconfigured")
        context.syncDataStore.edit { it[role] = "central" }
    }

    /**
     * A client becomes the new central after losing the previous one. Local
     * inventory, movements and PIN are kept; only the pairing with the old
     * central is forgotten. The JSON of the old central is imported afterwards.
     */
    suspend fun becomeCentral() {
        val current = configuration.first().role
        require(current == "client" || current == "unconfigured") {
            "Solo un cliente puede pasar a ser central"
        }
        context.syncDataStore.edit {
            it[role] = "central"
            it.remove(host)
            it.remove(port)
            it.remove(fingerprint)
            it.remove(memberId)
            it.remove(memberName)
            it[cursor] = 0L
            it.remove(lastSuccess)
        }
    }

    /** Send this phone back to the pairing flow keeping all its local data. */
    suspend fun relinkClient() {
        require(configuration.first().role == "client") { "Este móvil no está vinculado como cliente" }
        context.syncDataStore.edit { it[role] = "client_pending" }
    }

    suspend fun setCentralPort(value: Int) {
        require(value in 1024..65535) { "Puerto fuera de rango (1024–65535)" }
        require(configuration.first().role == "central")
        context.syncDataStore.edit { it[selectedCentralPort] = value }
    }

    suspend fun beginClient() {
        require(configuration.first().role == "unconfigured")
        context.syncDataStore.edit { it[role] = "client_pending" }
    }

    suspend fun configureClient(ticket: PairingTicket, member: PairingResult) {
        require(configuration.first().role == "client_pending")
        context.syncDataStore.edit {
            it[role] = "client"
            it[host] = ticket.host
            it[port] = ticket.port
            it[fingerprint] = ticket.certificateSha256
            it[memberId] = member.memberId
            it[memberName] = member.memberName
            it[cursor] = 0
        }
    }

    suspend fun updateEndpoint(newHost: String, newPort: Int) {
        val config = configuration.first()
        val central = requireNotNull(config.central)
        require(newPort in 1024..65535) { "Puerto fuera de rango (1024–65535)" }
        PairingTicket(newHost, newPort, central.fingerprint, "a".repeat(43), 1)
        context.syncDataStore.edit {
            it[host] = newHost
            it[port] = newPort
        }
    }

    suspend fun recordCursor(value: Long) {
        context.syncDataStore.edit {
            require(value >= (it[cursor] ?: 0)) { "El cursor no puede retroceder" }
            it[cursor] = value
            it[lastSuccess] = System.currentTimeMillis()
        }
    }
}
