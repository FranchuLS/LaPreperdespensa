package es.lapreperdespensa.data

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingTicketTest {
    private val fingerprint = "ab".repeat(32)
    private val fixedClock = Clock.fixed(Instant.ofEpochMilli(1_000_000), ZoneOffset.UTC)

    @Test fun ticketCanBeScannedOnlyOnceAfterApproval() {
        val issuer = PairingTicketIssuer(fixedClock)
        val ticket = issuer.issue("192.168.1.12", 8443, fingerprint)
        assertEquals(ticket, PairingTicket.parse(ticket.asQrText()))
        assertFalse(issuer.consumePresentedToken(ticket.token, approvedOnCentral = false))
        assertFalse(issuer.consumePresentedToken("wrong", approvedOnCentral = true))
        assertTrue(issuer.consumePresentedToken(ticket.token, approvedOnCentral = true))
        assertFalse(issuer.consumePresentedToken(ticket.token, approvedOnCentral = true))
    }

    @Test fun qrCannotPointToInternetOrReuseOldTicket() {
        val issuer = PairingTicketIssuer(fixedClock)
        val old = issuer.issue("10.0.0.4", 3456, fingerprint)
        issuer.issue("172.16.0.5", 3456, fingerprint)
        assertFalse(issuer.consumePresentedToken(old.token, approvedOnCentral = true))
        assertThrows(IllegalArgumentException::class.java) {
            PairingTicket.parse(old.asQrText().replace("10.0.0.4", "8.8.8.8"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PairingTicket.parse(old.asQrText().replace("10.0.0.4", "localhost"))
        }
    }

    @Test fun expiredQrCannotBeUsed() {
        var now = 1_000_000L
        val clock = object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId): Clock = this
            override fun instant() = Instant.ofEpochMilli(now)
        }
        val issuer = PairingTicketIssuer(clock)
        val ticket = issuer.issue("192.168.0.2", 9000, fingerprint)
        now = ticket.expiresAt
        assertThrows(IllegalArgumentException::class.java) { ticket.requireNotExpired(clock) }
        assertFalse(issuer.consumePresentedToken(ticket.token, approvedOnCentral = true))
    }
}
