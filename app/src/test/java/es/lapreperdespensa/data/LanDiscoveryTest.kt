package es.lapreperdespensa.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanDiscoveryTest {
    private val pinned = "a".repeat(64)

    @Test fun onlyAcceptsPrivateIpv4WithMatchingPinnedFingerprintAndValidPort() {
        assertEquals(PairedEndpoint("192.168.1.25", 46124),
            LanDiscovery.endpoint("192.168.1.25", 46124, pinned, pinned))
        assertNull(LanDiscovery.endpoint("192.168.1.25", 46124, "b".repeat(64), pinned))
        assertNull(LanDiscovery.endpoint("8.8.8.8", 46124, pinned, pinned))
        assertNull(LanDiscovery.endpoint("127.0.0.1", 46124, pinned, pinned))
        assertNull(LanDiscovery.endpoint("192.168.1.25", 0, pinned, pinned))
        assertNull(LanDiscovery.endpoint("192.168.1.25", 65536, pinned, pinned))
    }

    @Test fun serviceNameIsDeterministicAndScopedToTheCertificate() {
        assertEquals("Preper-" + pinned.take(20), LanDiscovery.serviceName(pinned))
    }
}
