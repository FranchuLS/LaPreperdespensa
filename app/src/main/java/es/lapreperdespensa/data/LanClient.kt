package es.lapreperdespensa.data

import android.net.Network
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.util.Base64
import javax.net.ssl.SSLSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class PairingResult(val memberId: String, val memberName: String)

/** Every connection pins the central certificate; there is no HTTP fallback. */
class LanClient(private val credentials: DeviceCredentials, private val network: Network) {
    suspend fun pair(ticket: PairingTicket): PairingResult = withContext(Dispatchers.IO) {
        ticket.requireNotExpired()
        connect(ticket.host, ticket.port, ticket.certificateSha256) { input, output ->
            LanFrames.write(output, JSONObject().put("type", "pair")
                .put("token", ticket.token)
                .put("publicKey", Base64.getEncoder().encodeToString(credentials.devicePublicKey().encoded)))
            val reply = LanFrames.read(input)
            require(reply.optString("type") == "pairResult" && !reply.isNull("memberId")) {
                "El central no ha aprobado este móvil"
            }
            PairingResult(reply.getString("memberId"), reply.getString("memberName"))
        }
    }

    suspend fun sync(
        host: String, port: Int, fingerprint: String, memberId: String,
        pending: List<SyncOperation>, cursor: Long,
    ): SyncResponse = withContext(Dispatchers.IO) {
        connect(host, port, fingerprint) { input, output ->
            authenticate(input, output, memberId)
            val receipts = mutableListOf<OperationReceipt>()
            for (operation in pending) {
                LanFrames.write(output, JSONObject().put("type", "submit")
                    .put("payload", SyncOperationCodec.encode(operation)))
                val receipt = LanFrames.read(input)
                receipts += when (receipt.optString("type")) {
                    "accepted" -> OperationReceipt(operation.id, receipt.getLong("sequence"), null)
                    "conflict" -> OperationReceipt(operation.id, null, receipt.getString("reason"))
                    else -> error("Respuesta inesperada del central")
                }
            }
            val entries = mutableListOf<SyncLogEntry>()
            var nextCursor = cursor
            do {
                LanFrames.write(output, JSONObject().put("type", "since").put("cursor", nextCursor))
                val reply = LanFrames.read(input)
                require(reply.optString("type") == "entries")
                val items = reply.getJSONArray("items")
                for (i in 0 until items.length()) {
                    val item = items.getJSONObject(i)
                    val entry = SyncLogEntry(item.getLong("sequence"),
                        SyncOperationCodec.decode(item.getString("payload")).id, item.getString("payload"))
                    require(entry.sequence > nextCursor) { "Secuencia no creciente" }
                    nextCursor = entry.sequence
                    entries += entry
                }
            } while (items.length() == 20)
            LanFrames.write(output, JSONObject().put("type", "snapshot"))
            val snapshot = LanFrames.read(input)
            require(snapshot.optString("type") == "snapshot")
            val products = snapshot.getJSONArray("products").let { array ->
                (0 until array.length()).map { i ->
                    val item = array.getJSONObject(i)
                    Product(item.getString("id"), item.getString("name"),
                        item.getString("description"), item.getString("kind"),
                        item.getBoolean("reserve"), item.optStringOrNull("barcode"),
                        item.optLongOrNull("deletedAt"))
                }
            }
            val batches = snapshot.getJSONArray("batches").let { array ->
                (0 until array.length()).map { i ->
                    val item = array.getJSONObject(i)
                    Batch(item.getString("id"), item.getString("productId"),
                        item.getInt("quantity"), item.optStringOrNull("expiresOn"))
                }
            }
            SyncResponse(receipts, entries, nextCursor, InventorySnapshot(products, batches))
        }
    }

    suspend fun probe(host: String, port: Int, fingerprint: String, memberId: String): Unit =
        withContext(Dispatchers.IO) {
            connect(host, port, fingerprint, connectTimeoutMs = 2_500, readTimeoutMs = 4_000) {
                input, output -> authenticate(input, output, memberId)
            }
        }

    private fun authenticate(input: DataInputStream, output: DataOutputStream, memberId: String) {
        val keyId = credentials.publicKeyId(credentials.devicePublicKey())
        LanFrames.write(output, JSONObject().put("type", "auth").put("keyId", keyId))
        val request = LanFrames.read(input)
        require(request.optString("type") == "challenge") { "El central rechazó la conexión" }
        val challenge = Base64.getDecoder().decode(request.getString("value"))
        LanFrames.write(output, JSONObject().put("type", "proof")
            .put("signature", Base64.getEncoder().encodeToString(credentials.signChallenge(challenge))))
        val authorized = LanFrames.read(input)
        require(authorized.optString("type") == "authenticated" &&
            authorized.optString("memberId") == memberId
        ) { "Este móvil no está autorizado para este usuario" }
    }

    private fun <T> connect(
        host: String, port: Int, fingerprint: String,
        connectTimeoutMs: Int = 5_000,
        readTimeoutMs: Int = 135_000,
        action: (DataInputStream, DataOutputStream) -> T,
    ): T = network.socketFactory.createSocket().use { raw ->
        raw.connect(InetSocketAddress(host, port), connectTimeoutMs)
        (credentials.pinnedClientTlsContext(fingerprint).socketFactory
            .createSocket(raw, host, port, true) as SSLSocket).use { socket ->
            socket.soTimeout = 10_000
            socket.startHandshake()
            socket.soTimeout = readTimeoutMs // Pairing waits for explicit approval on the central.
            action(DataInputStream(socket.inputStream), DataOutputStream(socket.outputStream))
        }
    }

    private fun JSONObject.optStringOrNull(key: String) =
        if (isNull(key)) null else getString(key)

    private fun JSONObject.optLongOrNull(key: String) =
        if (isNull(key)) null else getLong(key)
}

data class OperationReceipt(val operationId: String, val sequence: Long?, val conflict: String?)
data class SyncResponse(
    val receipts: List<OperationReceipt>,
    val entries: List<SyncLogEntry>,
    val cursor: Long,
    val snapshot: InventorySnapshot,
)
