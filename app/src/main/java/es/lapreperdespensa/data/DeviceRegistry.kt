package es.lapreperdespensa.data

import androidx.room.withTransaction
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.security.interfaces.ECPublicKey
import java.util.Base64

/**
 * Central-only registry. `approveOnCentral` must ONLY be called after a local
 * user action, never on a request carrying a QR token. Devices are bound to an
 * existing member ID; the client PIN is not needed or transmitted.
 */
class DeviceRegistry(
    private val db: InventoryDatabase,
    private val credentials: DeviceCredentials,
) {
    private val dao = db.inventoryDao()

    class Challenge internal constructor(
        val keyId: String,
        private val nonce: ByteArray,
    ) {
        private var used = false
        val bytes: ByteArray get() = nonce.copyOf()

        @Synchronized
        internal fun consume(): ByteArray? {
            if (used) return null
            used = true
            return nonce
        }
    }

    fun newChallenge(keyId: String): Challenge =
        Challenge(keyId, credentials.newChallenge())

    suspend fun approveOnCentral(encodedPublicKey: ByteArray, memberId: String): AuthorizedDevice =
        db.withTransaction {
            val key = decodeKey(encodedPublicKey)
            require(dao.memberById(memberId) != null) { "El usuario debe existir en el central" }
            val keyId = credentials.publicKeyId(key)
            val existing = dao.authorizedDevice(keyId)
            if (existing != null) {
                require(existing.memberId == memberId && existing.revokedAt == null &&
                    existing.publicKey == Base64.getEncoder().encodeToString(encodedPublicKey)
                ) { "Un dispositivo ya vinculado o revocado no se reasigna" }
                return@withTransaction existing
            }
            val approved = AuthorizedDevice(
                keyId, Base64.getEncoder().encodeToString(encodedPublicKey), memberId,
                lastSeenAt = null, revokedAt = null,
            )
            dao.insertAuthorizedDevice(approved)
            approved
        }

    /**
     * The server issues the one-use challenge AFTER establishing TLS and keeps
     * the Challenge instance on that connection. A client cannot supply its
     * own challenge or replay a signature on a second connection.
     */
    suspend fun authenticate(challenge: Challenge, signature: ByteArray): String? {
        val nonce = challenge.consume() ?: return null
        return db.withTransaction {
            val device = dao.authorizedDevice(challenge.keyId) ?: return@withTransaction null
            if (device.revokedAt != null) return@withTransaction null
            val key = decodeKey(Base64.getDecoder().decode(device.publicKey))
            if (!credentials.verifyChallenge(key, nonce, signature)) return@withTransaction null
            if (dao.memberById(device.memberId) == null) return@withTransaction null
            dao.updateLastSeen(challenge.keyId, System.currentTimeMillis())
            device.memberId
        }
    }

    suspend fun revokeOnCentral(keyId: String): Boolean =
        dao.revokeDevice(keyId, System.currentTimeMillis()) == 1

    suspend fun listedDevices(): List<AuthorizedDevice> = dao.authorizedDevices()

    suspend fun memberName(memberId: String): String? = dao.memberById(memberId)?.name

    private fun decodeKey(encoded: ByteArray): PublicKey {
        require(encoded.size in 80..512) { "Clave pública no válida" }
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(encoded)) as ECPublicKey
        val parameters = AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
            .getParameterSpec(java.security.spec.ECParameterSpec::class.java)
        require(key.params.curve == parameters.curve &&
            key.params.generator == parameters.generator &&
            key.params.order == parameters.order
        ) { "Solo se admiten claves P-256" }
        return key
    }
}
