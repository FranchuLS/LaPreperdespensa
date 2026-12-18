package es.lapreperdespensa.data

import java.net.InetAddress
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCredentialsTest {
    @Test fun signingKeySurvivesReopeningAndRejectsTamperedChallenge() {
        val first = DeviceCredentials()
        val challenge = first.newChallenge()
        val key = first.devicePublicKey()
        val signature = first.signChallenge(challenge)
        val reopened = DeviceCredentials()
        assertArrayEquals(key.encoded, reopened.devicePublicKey().encoded)
        assertTrue(reopened.verifyChallenge(key, challenge, signature))
        challenge[0] = (challenge[0].toInt() xor 1).toByte()
        assertFalse(reopened.verifyChallenge(key, challenge, signature))
    }

    @Test fun pinnedTlsHandshakeAcceptsOnlyTheCentralCertificate() {
        val credentials = DeviceCredentials()
        val fingerprint = credentials.centralFingerprint()
        assertEquals(fingerprint, DeviceCredentials().centralFingerprint())
        val server = credentials.serverTlsContext().serverSocketFactory
            .createServerSocket(0, 2, InetAddress.getLoopbackAddress())
        server.soTimeout = 5_000
        val executor = Executors.newSingleThreadExecutor()
        try {
            val result = executor.submit(Callable<Result<Int>> {
                runCatching {
                    server.accept().use { socket ->
                        socket.soTimeout = 5_000
                        (socket as SSLSocket).startHandshake()
                        socket.getInputStream().read()
                    }
                }
            })
            val client = runCatching {
                credentials.pinnedClientTlsContext(fingerprint).socketFactory
                    .createSocket(InetAddress.getLoopbackAddress(), server.localPort).use { socket ->
                        socket.soTimeout = 5_000
                        (socket as SSLSocket).startHandshake()
                        socket.getOutputStream().write(7)
                    }
            }
            val serverResult = result.get(5, TimeUnit.SECONDS)
            client.exceptionOrNull()?.let { throw AssertionError("Client TLS failure; server=$serverResult", it) }
            serverResult.exceptionOrNull()?.let { throw AssertionError("Server TLS failure", it) }
            client.getOrThrow()
            assertEquals(7, serverResult.getOrThrow())
        } finally {
            server.close()
            executor.shutdownNow()
        }
    }

    @Test fun wrongCertificatePinFailsClosed() {
        val credentials = DeviceCredentials()
        val server = credentials.serverTlsContext().serverSocketFactory
            .createServerSocket(0, 2, InetAddress.getLoopbackAddress())
        server.soTimeout = 5_000
        val executor = Executors.newSingleThreadExecutor()
        try {
            val result = executor.submit {
                runCatching {
                    server.accept().use { (it as SSLSocket).startHandshake() }
                }
            }
            assertThrows(SSLHandshakeException::class.java) {
                credentials.pinnedClientTlsContext("00".repeat(32)).socketFactory
                    .createSocket(InetAddress.getLoopbackAddress(), server.localPort).use {
                        it.soTimeout = 5_000
                        (it as SSLSocket).startHandshake()
                    }
            }
            result.get(5, TimeUnit.SECONDS)
        } finally {
            server.close()
            executor.shutdownNow()
        }
    }
}
