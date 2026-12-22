package es.lapreperdespensa.data

import es.lapreperdespensa.R
import es.lapreperdespensa.i18n.ResourceText
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.SocketException
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/** Transport frames are length-prefixed UTF-8 JSON, never Java serialization. */
internal object LanFrames {
    private const val MAX_FRAME = 512 * 1024

    fun read(input: DataInputStream): JSONObject {
        val length = input.readInt()
        require(length in 2..MAX_FRAME) { "Trama demasiado grande" }
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return JSONObject(String(bytes, Charsets.UTF_8))
    }

    fun write(output: DataOutputStream, body: JSONObject) {
        val bytes = body.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size in 2..MAX_FRAME) { "Respuesta demasiado grande" }
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }
}

data class PairingCandidate(val requestId: String, val keyId: String)
data class CentralPeerActivity(val memberName: String, val at: Long, val detail: ResourceText)

/**
 * Listens on an explicitly selected private Wi-Fi address, not on all network
 * interfaces. Ownership and lifecycle belong to the Central foreground service.
 * No inventory command is available until the TLS peer proves an approved key.
 */
class LanCentralServer(
    private val credentials: DeviceCredentials,
    private val registry: DeviceRegistry,
    private val inventory: CentralInventoryProcessor,
    private val ticketIssuer: PairingTicketIssuer = PairingTicketIssuer(),
) {
    private val executor = Executors.newFixedThreadPool(5)
    private val peers = ConcurrentHashMap.newKeySet<SSLSocket>()
    /** Sockets with a member already authenticated; drives the connected-devices count. */
    private val sessions = ConcurrentHashMap<SSLSocket, String>()
    private var socket: SSLServerSocket? = null
    private var candidate: PendingPair? = null
    private val _pairingCandidate = MutableStateFlow<PairingCandidate?>(null)
    val pairingCandidate: StateFlow<PairingCandidate?> = _pairingCandidate
    private val _lastPeer = MutableStateFlow<CentralPeerActivity?>(null)
    val lastPeer: StateFlow<CentralPeerActivity?> = _lastPeer
    private val _connectionState = MutableStateFlow(ResourceText(R.string.sync_no_connection_attempt))
    val connectionState: StateFlow<ResourceText> = _connectionState
    private val _connectedDevices = MutableStateFlow(0)
    val connectedDevices: StateFlow<Int> = _connectedDevices

    private class PendingPair(
        val request: PairingCandidate,
        val publicKey: ByteArray,
        val presentedToken: String,
        val result: CompletableDeferred<String?> = CompletableDeferred(),
    )

    @Synchronized
    fun start(host: String, port: Int): PairingTicket {
        check(socket == null) { "El central ya está activo" }
        require(port in 1024..65535) { "Puerto fuera de rango (1024–65535)" }
        // PairingTicket validates RFC1918 IPv4, so neither public IPs nor
        // localhost can accidentally become an advertised endpoint.
        val server = credentials.serverTlsContext().serverSocketFactory
            .createServerSocket(port, 4, InetAddress.getByName(host)) as SSLServerSocket
        server.enabledProtocols = server.supportedProtocols.filter {
            it == "TLSv1.3" || it == "TLSv1.2"
        }.toTypedArray()
        val ticket = try {
            ticketIssuer.issue(host, server.localPort, credentials.centralFingerprint())
        } catch (e: Exception) {
            server.close()
            throw e
        }
        socket = server
        executor.execute {
            while (!server.isClosed) {
                try {
                    val peer = server.accept() as SSLSocket
                    peers.add(peer)
                    try {
                        executor.execute {
                            try {
                                peer.use {
                                    it.soTimeout = 30_000
                                    _connectionState.value = ResourceText(R.string.central_peer_checking, listOf(it.inetAddress.hostAddress))
                                    try {
                                        handle(it)
                                    } catch (_: Exception) {
                                        _connectionState.value = ResourceText(R.string.central_peer_rejected, listOf(it.inetAddress.hostAddress))
                                    }
                                }
                            } finally {
                                peers.remove(peer)
                                if (sessions.remove(peer) != null) _connectedDevices.value = sessions.size
                            }
                        }
                    } catch (e: java.util.concurrent.RejectedExecutionException) {
                        peers.remove(peer)
                        peer.close()
                        break
                    }
                } catch (_: SocketException) {
                    break
                } catch (_: Exception) {
                    if (server.isClosed) break
                }
            }
        }
        return ticket
    }

    @Synchronized
    fun newTicket(): PairingTicket {
        val server = checkNotNull(socket) { "Central detenido" }
        return ticketIssuer.issue(server.inetAddress.hostAddress!!, server.localPort, credentials.centralFingerprint())
    }

    /** Called only by the UI running on the central, after choosing a member. */
    suspend fun approveOnCentral(requestId: String, memberId: String): Boolean {
        val pending = synchronized(this) {
            candidate?.takeIf { it.request.requestId == requestId }?.also {
                if (!ticketIssuer.consumePresentedToken(it.presentedToken, true)) return false
                candidate = null
                _pairingCandidate.value = null
            }
        }
            ?: return false
        return try {
            val approved = registry.approveOnCentral(pending.publicKey, memberId)
            pending.result.complete(approved.memberId)
            true
        } catch (_: Exception) {
            pending.result.complete(null)
            false
        }
    }

    @Synchronized
    fun denyOnCentral(requestId: String) {
        if (candidate?.request?.requestId == requestId) {
            candidate?.result?.complete(null)
            candidate = null
            _pairingCandidate.value = null
        }
    }

    @Synchronized
    fun stop() {
        ticketIssuer.cancel()
        candidate?.result?.complete(null)
        candidate = null
        _pairingCandidate.value = null
        socket?.close()
        socket = null
        peers.forEach { runCatching { it.close() } }
        peers.clear()
        sessions.clear()
        _connectedDevices.value = 0
        executor.shutdownNow()
    }

    private fun handle(peer: SSLSocket) {
        peer.startHandshake()
        _connectionState.value = ResourceText(R.string.central_peer_tls, listOf(peer.inetAddress.hostAddress))
        val input = DataInputStream(peer.inputStream)
        val output = DataOutputStream(peer.outputStream)
        val hello = LanFrames.read(input)
        when (hello.optString("type")) {
            "pair" -> handlePair(hello, peer, output)
            "auth" -> handleAuthenticated(hello, peer, input, output)
        }
    }

    private fun handlePair(hello: JSONObject, peer: SSLSocket, output: DataOutputStream) {
        val token = hello.getString("token")
        if (!ticketIssuer.matchesPresentedToken(token)) {
            _connectionState.value = ResourceText(R.string.central_peer_invalid_qr)
            return
        }
        val key = Base64.getDecoder().decode(hello.getString("publicKey"))
        require(key.size in 80..512)
        val keyId = credentials.publicKeyId(java.security.KeyFactory.getInstance("EC")
            .generatePublic(java.security.spec.X509EncodedKeySpec(key)))
        val pending = synchronized(this) {
            if (candidate != null || socket == null) return
            val current = PendingPair(PairingCandidate(UUID.randomUUID().toString(), keyId), key, token)
            candidate = current
            _pairingCandidate.value = current.request
            current
        }
        try {
            peer.soTimeout = 120_000
            val memberId = runBlocking {
                kotlinx.coroutines.withTimeoutOrNull(120_000) { pending.result.await() }
            }
            _connectionState.value = if (memberId == null) {
                ResourceText(R.string.central_pair_rejected)
            } else {
                ResourceText(R.string.central_pair_authorized)
            }
            val name = memberId?.let { runBlocking { registry.memberName(it) } }
            LanFrames.write(output, JSONObject().put("type", "pairResult")
                .put("memberId", memberId ?: JSONObject.NULL)
                .put("memberName", name ?: JSONObject.NULL))
        } finally {
            synchronized(this) {
                if (candidate === pending) {
                    candidate = null
                    _pairingCandidate.value = null
                }
            }
        }
    }

    private fun handleAuthenticated(hello: JSONObject, peer: SSLSocket, input: DataInputStream, output: DataOutputStream) {
        val keyId = hello.getString("keyId")
        require(keyId.length in 40..50)
        val challenge = registry.newChallenge(keyId)
        LanFrames.write(output, JSONObject().put("type", "challenge")
            .put("value", Base64.getEncoder().encodeToString(challenge.bytes)))
        val proof = LanFrames.read(input)
        if (proof.optString("type") != "proof") return
        val signature = Base64.getDecoder().decode(proof.getString("signature"))
        val memberId = runBlocking { registry.authenticate(challenge, signature) } ?: run {
            _connectionState.value = ResourceText(R.string.central_peer_unauthorized)
            return
        }
        LanFrames.write(output, JSONObject().put("type", "authenticated").put("memberId", memberId))
        val name = runBlocking { registry.memberName(memberId) } ?: memberId
        _connectionState.value = ResourceText(R.string.central_peer_authenticated, listOf(name))
        _lastPeer.value = CentralPeerActivity(name, System.currentTimeMillis(), ResourceText(R.string.central_activity_authenticated))
        sessions[peer] = name
        _connectedDevices.value = sessions.size
        while (true) {
            val request = runCatching { LanFrames.read(input) }.getOrNull() ?: return
            val response = when (request.optString("type")) {
                "submit" -> {
                    val operation = SyncOperationCodec.decode(request.getString("payload"))
                    when (val decision = runBlocking { inventory.submit(operation, memberId) }) {
                        is CentralDecision.Accepted -> {
                            _lastPeer.value = CentralPeerActivity(name, System.currentTimeMillis(),
                                ResourceText(R.string.central_activity_accepted, listOf(decision.sequence)))
                            JSONObject().put("type", "accepted").put("sequence", decision.sequence)
                        }
                        is CentralDecision.Conflict -> {
                            _lastPeer.value = CentralPeerActivity(name, System.currentTimeMillis(),
                                ResourceText(R.string.central_activity_conflict))
                            JSONObject().put("type", "conflict").put("reason", decision.reason)
                        }
                        is CentralDecision.Unauthorized -> return
                    }
                }
                "since" -> {
                    val entries = runBlocking { inventory.acceptedSince(request.getLong("cursor"), 20) }
                    _lastPeer.value = CentralPeerActivity(name, System.currentTimeMillis(),
                        ResourceText(R.string.central_activity_changes, listOf(entries.size)))
                    JSONObject().put("type", "entries").put("items", JSONArray().apply {
                        entries.forEach { entry ->
                            put(JSONObject().put("sequence", entry.sequence).put("payload", entry.payload))
                        }
                    })
                }
                "snapshot" -> {
                    val snapshot = runBlocking { inventory.snapshot() }
                    _lastPeer.value = CentralPeerActivity(name, System.currentTimeMillis(),
                        ResourceText(R.string.central_activity_inventory, listOf(snapshot.products.size)))
                    JSONObject().put("type", "snapshot")
                        .put("products", JSONArray().apply {
                            snapshot.products.forEach {
                                put(JSONObject().put("id", it.id).put("name", it.name)
                                    .put("description", it.description).put("kind", it.type)
                                    .put("reserve", it.reserve).put("barcode", it.barcode)
                                    .put("deletedAt", it.deletedAt))
                            }
                        })
                        .put("batches", JSONArray().apply {
                            snapshot.batches.forEach {
                                put(JSONObject().put("id", it.id).put("productId", it.productId)
                                    .put("quantity", it.quantity).put("expiresOn", it.expiresOn))
                            }
                        })
                }
                else -> return
            }
            LanFrames.write(output, response)
        }
    }
}
