package es.lapreperdespensa.data

import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.util.Base64
import java.util.Locale

/**
 * Short-lived LAN-only introduction. The certificate fingerprint is pinned by
 * the client before it sends the token. This is not a permanent device credential.
 */
data class PairingTicket(
    val host: String,
    val port: Int,
    val certificateSha256: String,
    val token: String,
    val expiresAt: Long,
) {
    init {
        require(isPrivateIpv4(host)) { "La dirección debe ser de la red doméstica" }
        require(port in 1..65535)
        require(certificateSha256.matches(Regex("[0-9a-f]{64}")))
        require(token.matches(Regex("[A-Za-z0-9_-]{43}")))
        require(expiresAt > 0)
    }

    fun asQrText(): String = "preper://pair/1/$host/$port/$certificateSha256/$token/$expiresAt"

    fun requireNotExpired(clock: Clock = Clock.systemUTC()) {
        require(clock.millis() < expiresAt) { "El QR de emparejamiento ha caducado" }
    }

    companion object {
        fun parse(qr: String): PairingTicket {
            require(qr.length <= 256) { "QR demasiado largo" }
            val uri = URI(qr)
            require(uri.scheme == "preper" && uri.host == "pair" &&
                uri.rawQuery == null && uri.rawFragment == null && uri.port == -1
            ) { "QR no reconocido" }
            val parts = uri.rawPath.split("/")
            require(parts.size == 7 && parts[0].isEmpty() && parts[1] == "1") {
                "Versión de emparejamiento no admitida"
            }
            return PairingTicket(
                host = parts[2], port = parts[3].toInt(),
                certificateSha256 = parts[4], token = parts[5],
                expiresAt = parts[6].toLong(),
            )
        }

        private fun isPrivateIpv4(host: String): Boolean {
            val octets = host.split(".")
            if (octets.size != 4 || octets.any { it.isEmpty() || it.length > 3 ||
                    !it.all(Char::isDigit) || it.length > 1 && it[0] == '0' }) return false
            val numbers = octets.map { it.toIntOrNull() ?: return false }
            if (numbers.any { it !in 0..255 }) return false
            return numbers[0] == 10 ||
                numbers[0] == 172 && numbers[1] in 16..31 ||
                numbers[0] == 192 && numbers[1] == 168
        }
    }
}

/**
 * A single outstanding ticket in memory: a stopped/restarted central invalidates
 * the QR. User approval is a separate, mandatory step before consuming it.
 */
class PairingTicketIssuer(
    private val clock: Clock = Clock.systemUTC(),
    private val random: SecureRandom = SecureRandom(),
) {
    private var active: PairingTicket? = null

    @Synchronized
    fun issue(host: String, port: Int, certificateSha256: String): PairingTicket {
        val secret = ByteArray(32).also(random::nextBytes)
        return PairingTicket(
            host, port, certificateSha256.lowercase(Locale.ROOT),
            Base64.getUrlEncoder().withoutPadding().encodeToString(secret),
            clock.millis() + 5 * 60_000L,
        ).also { active = it }
    }

    @Synchronized
    fun matchesPresentedToken(token: String): Boolean {
        val ticket = active ?: return false
        if (clock.millis() >= ticket.expiresAt) return false
        return MessageDigest.isEqual(
            token.toByteArray(Charsets.US_ASCII),
            ticket.token.toByteArray(Charsets.US_ASCII),
        )
    }

    @Synchronized
    fun consumePresentedToken(token: String, approvedOnCentral: Boolean): Boolean {
        if (!approvedOnCentral) return false
        val matches = matchesPresentedToken(token)
        if (matches) active = null
        return matches
    }

    @Synchronized
    fun cancel() { active = null }
}
