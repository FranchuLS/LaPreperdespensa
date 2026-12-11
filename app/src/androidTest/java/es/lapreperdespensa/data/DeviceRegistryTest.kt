package es.lapreperdespensa.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DeviceRegistryTest {
    private lateinit var db: InventoryDatabase
    private val credentials = DeviceCredentials()
    private lateinit var registry: DeviceRegistry
    private val member = Member("m1", "Ana", "local-salt", "local-pin-hash")

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(), InventoryDatabase::class.java,
        ).build()
        db.inventoryDao().insertMember(member)
        registry = DeviceRegistry(db, credentials)
    }

    @After fun tearDown() = db.close()

    @Test fun onlyAnApprovedKeyCanAuthenticateAndRevocationIsPermanent() = runBlocking {
        val public = credentials.devicePublicKey().encoded
        val keyId = credentials.publicKeyId(credentials.devicePublicKey())
        val challenge = registry.newChallenge(keyId)
        val proof = credentials.signChallenge(challenge.bytes)
        assertNull(registry.authenticate(challenge, proof))
        val approved = registry.approveOnCentral(public, member.id)
        assertEquals(keyId, approved.keyId)
        assertEquals(approved, registry.approveOnCentral(public, member.id))
        val next = registry.newChallenge(keyId)
        assertEquals(member.id, registry.authenticate(next, credentials.signChallenge(next.bytes)))
        assertNull(registry.authenticate(next, credentials.signChallenge(next.bytes)))
        assertTrue(registry.listedDevices().single().lastSeenAt != null)
        val tampered = registry.newChallenge(keyId)
        val wrongNonce = tampered.bytes.apply { this[0] = (this[0].toInt() xor 1).toByte() }
        assertNull(registry.authenticate(tampered, credentials.signChallenge(wrongNonce)))
        assertTrue(registry.revokeOnCentral(keyId))
        assertFalse(registry.revokeOnCentral(keyId))
        val afterRevocation = registry.newChallenge(keyId)
        assertNull(registry.authenticate(afterRevocation, credentials.signChallenge(afterRevocation.bytes)))
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { registry.approveOnCentral(public, member.id) }
        }
        Unit
    }

    @Test fun publicKeyCannotBeAssignedToAnUnknownMember() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { registry.approveOnCentral(credentials.devicePublicKey().encoded, "unknown") }
        }
    }

    @Test fun wrongKeyOrMalformedKeyIsRejectedWithoutLeakingPin() = runBlocking {
        val keyId = registry.approveOnCentral(credentials.devicePublicKey().encoded, member.id).keyId
        val challenge = registry.newChallenge(credentials.publicKeyId(credentials.devicePublicKey()))
        val differentKey = KeyPairGenerator.getInstance("EC").run {
            initialize(ECGenParameterSpec("secp256r1"))
            generateKeyPair()
        }
        val other = registry.newChallenge(credentials.publicKeyId(differentKey.public))
        assertNull(registry.authenticate(other, credentials.signChallenge(other.bytes)))
        assertNull(registry.authenticate(challenge, byteArrayOf(1, 2, 3)))
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { registry.approveOnCentral(byteArrayOf(1, 2, 3), member.id) }
        }
        assertTrue(registry.listedDevices().none { it.publicKey.contains(member.pinHash) })
    }
}
