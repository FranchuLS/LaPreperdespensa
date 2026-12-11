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
    val central: PairedCentral? = null,
    val cursor: Long = 0,
    val lastSuccessAt: Long? = null,
)

class SyncSettings(private val context: Context) {
    private val role = stringPreferencesKey("role")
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
        SyncConfiguration(prefs[role] ?: "unconfigured", central, prefs[cursor] ?: 0, prefs[lastSuccess])
    }

    suspend fun configureCentral() {
        require(configuration.first().role == "unconfigured")
        context.syncDataStore.edit { it[role] = "central" }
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

    suspend fun updateHost(newHost: String) {
        val config = configuration.first()
        val central = requireNotNull(config.central)
        PairingTicket(newHost, central.port, central.fingerprint, "a".repeat(43), 1)
        context.syncDataStore.edit { it[host] = newHost }
    }

    suspend fun recordCursor(value: Long) {
        context.syncDataStore.edit {
            require(value >= (it[cursor] ?: 0)) { "El cursor no puede retroceder" }
            it[cursor] = value
            it[lastSuccess] = System.currentTimeMillis()
        }
    }
}
