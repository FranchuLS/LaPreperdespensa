package es.lapreperdespensa.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.PrivateKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.time.Instant
import java.util.Base64
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManager
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager
import javax.security.auth.x500.X500Principal
import java.net.Socket

/**
 * Permanent keys live in AndroidKeyStore; neither the private device key nor
 * the central's TLS private key is exported to a QR or copied to another phone.
 * Reinstalling the app destroys these identities and requires new approval.
 */
class DeviceCredentials {
    private val store: KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun devicePublicKey(): PublicKey = keyPair(DEVICE_ALIAS).public

    fun signChallenge(challenge: ByteArray): ByteArray {
        require(challenge.size == CHALLENGE_BYTES)
        return Signature.getInstance("SHA256withECDSA").run {
            initSign(keyPair(DEVICE_ALIAS).private)
            update(PROOF_CONTEXT)
            update(challenge)
            sign()
        }
    }

    /** Verify only with the public key previously approved on the central. */
    fun verifyChallenge(publicKey: PublicKey, challenge: ByteArray, signature: ByteArray): Boolean {
        if (challenge.size != CHALLENGE_BYTES || signature.size !in 64..128) return false
        return runCatching {
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(publicKey)
                update(PROOF_CONTEXT)
                update(challenge)
                verify(signature)
            }
        }.getOrDefault(false)
    }

    fun newChallenge(): ByteArray = ByteArray(CHALLENGE_BYTES).also(SecureRandom()::nextBytes)

    fun publicKeyId(key: PublicKey): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(key.encoded))

    fun centralCertificate(): X509Certificate =
        keyPair(CENTRAL_ALIAS).let { store.getCertificate(CENTRAL_ALIAS) as X509Certificate }

    fun centralFingerprint(): String = sha256Hex(centralCertificate().encoded)

    /** Server certificate stays fixed across app restarts, unless the app is reinstalled. */
    fun serverTlsContext(): SSLContext {
        keyPair(CENTRAL_ALIAS)
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(store, null)
        }
        val manager = keys.keyManagers.filterIsInstance<X509ExtendedKeyManager>().single()
        val centralOnly = object : X509ExtendedKeyManager() {
            override fun getClientAliases(keyType: String?, issuers: Array<java.security.Principal>?) = null
            override fun chooseClientAlias(
                keyType: Array<String>?, issuers: Array<java.security.Principal>?, socket: Socket?,
            ) = null
            override fun getServerAliases(keyType: String?, issuers: Array<java.security.Principal>?) =
                arrayOf(CENTRAL_ALIAS)
            override fun chooseServerAlias(
                keyType: String?, issuers: Array<java.security.Principal>?, socket: Socket?,
            ) = CENTRAL_ALIAS
            override fun chooseEngineServerAlias(
                keyType: String?, issuers: Array<java.security.Principal>?, engine: SSLEngine?,
            ) = CENTRAL_ALIAS
            override fun getCertificateChain(alias: String?) =
                if (alias == CENTRAL_ALIAS) arrayOf(centralCertificate()) else null
            override fun getPrivateKey(alias: String?): PrivateKey? =
                if (alias == CENTRAL_ALIAS) keyPair(CENTRAL_ALIAS).private else null
        }
        return SSLContext.getInstance("TLS").apply { init(arrayOf(centralOnly), null, SecureRandom()) }
    }

    /**
     * The client trusts exactly the DER certificate received in the QR, never
     * the Android system trust store. Also use the persisted fingerprint on
     * subsequent connections; a different central must be approved manually.
     */
    fun pinnedClientTlsContext(fingerprint: String): SSLContext {
        require(fingerprint.matches(Regex("[0-9a-f]{64}")))
        val manager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
                throw CertificateException("Client certificates are not used")
            }

            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                if (chain.size != 1 || sha256Hex(chain[0].encoded) != fingerprint) {
                    throw CertificateException("El certificado del central no coincide")
                }
                chain[0].checkValidity()
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        return SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(manager), SecureRandom())
        }
    }

    private fun keyPair(alias: String): KeyPair {
        val existing = store.getEntry(alias, null) as? KeyStore.PrivateKeyEntry
        if (existing != null) return KeyPair(existing.certificate.publicKey, existing.privateKey)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
        ).setAlgorithmParameterSpec(java.security.spec.ECGenParameterSpec("secp256r1"))
            // Conscrypt signs a pre-hashed TLS transcript using NONEwithECDSA.
            // The device proof still explicitly uses SHA256withECDSA.
            .setDigests(
                *if (alias == CENTRAL_ALIAS) {
                    arrayOf(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256)
                } else {
                    arrayOf(KeyProperties.DIGEST_SHA256)
                },
            )
            .setUserAuthenticationRequired(false)
            .apply {
                if (alias == CENTRAL_ALIAS) {
                    val now = Instant.now()
                    setCertificateSubject(X500Principal("CN=La preperdespensa central"))
                    setCertificateNotBefore(Date.from(now.minusSeconds(86_400)))
                    setCertificateNotAfter(Date.from(now.plusSeconds(10L * 365 * 86_400)))
                }
            }
            .build()
        return KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").run {
            initialize(spec)
            generateKeyPair()
        }
    }

    companion object {
        private const val DEVICE_ALIAS = "preper-device-v1"
        private const val CENTRAL_ALIAS = "preper-central-tls-v2"
        private const val CHALLENGE_BYTES = 32
        private val PROOF_CONTEXT = "preper-device-proof-v1\u0000".toByteArray(Charsets.UTF_8)

        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
