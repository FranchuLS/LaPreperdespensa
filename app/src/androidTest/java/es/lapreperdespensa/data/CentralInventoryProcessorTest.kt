package es.lapreperdespensa.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CentralInventoryProcessorTest {
    private lateinit var db: InventoryDatabase
    private lateinit var processor: CentralInventoryProcessor
    private val ana = Member("ana", "Ana", "local", "local")
    private val bob = Member("bob", "Bob", "local", "local")

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(), InventoryDatabase::class.java,
        ).build()
        db.inventoryDao().insertMember(ana)
        db.inventoryDao().insertMember(bob)
        processor = CentralInventoryProcessor(db)
    }

    @After fun tearDown() = db.close()

    private fun add(
        actor: Member = ana,
        id: String = UUID.randomUUID().toString(),
        productId: String = UUID.randomUUID().toString(),
        barcode: String? = "123",
    ) = SyncOperation(
        id = id, protocolVersion = 1, productId = productId,
        batchId = UUID.randomUUID().toString(), actorId = actor.id,
        actorName = actor.name, action = "ADD", delta = 1,
        occurredAt = System.currentTimeMillis(), productName = "Agua",
        description = "Botellas", type = "Otros", reserve = false,
        barcode = barcode, expiresOn = null, deletedAt = null,
    )

    @Test fun lastUnitIsAcceptedOnceAndRetryKeepsOriginalConflict() = runBlocking {
        val original = add()
        assertEquals(CentralDecision.Accepted(1), processor.submit(original, ana.id))
        val first = original.copy(id = "subtract-a", action = "SUBTRACT", delta = -1)
        val second = first.copy(id = "subtract-b", actorId = bob.id, actorName = bob.name)

        assertEquals(CentralDecision.Accepted(2), processor.submit(first, ana.id))
        val rejected = processor.submit(second, bob.id) as CentralDecision.Conflict
        assertEquals(rejected.reason, (processor.submit(second, bob.id) as CentralDecision.Conflict).reason)
        assertTrue((processor.submit(second, bob.id) as CentralDecision.Conflict).duplicate)
        assertEquals(CentralDecision.Accepted(2, duplicate = true), processor.submit(first, ana.id))
        assertEquals(0, db.inventoryDao().batch(original.batchId!!)!!.quantity)
        assertEquals(2, processor.acceptedSince(0).size)
        assertTrue(processor.acceptedSince(2).isEmpty())
    }

    @Test fun duplicateBarcodeAndActorSpoofingNeverChangeStock() = runBlocking {
        val original = add()
        processor.submit(original, ana.id)
        val conflict = add(actor = bob)
        assertTrue(processor.submit(conflict, bob.id) is CentralDecision.Conflict)
        assertTrue((processor.submit(conflict, bob.id) as CentralDecision.Conflict).duplicate)
        assertTrue(processor.submit(original.copy(id = "spoof"), bob.id) is CentralDecision.Unauthorized)
        assertEquals(1, db.inventoryDao().batch(original.batchId!!)!!.quantity)
        assertEquals(1, processor.acceptedSince(0).size)
    }

    @Test fun sameIdWithDifferentPayloadIsNotAValidRetry() = runBlocking {
        val original = add()
        processor.submit(original, ana.id)
        assertTrue(processor.submit(original.copy(delta = 5), ana.id) is CentralDecision.Conflict)
        assertEquals(1, db.inventoryDao().batch(original.batchId!!)!!.quantity)
    }

    @Test fun simultaneousOfflineSubtractionsCannotBothWin() = runBlocking {
        val original = add()
        processor.submit(original, ana.id)
        val fromAna = original.copy(id = "parallel-a", action = "SUBTRACT", delta = -1)
        val fromBob = fromAna.copy(id = "parallel-b", actorId = bob.id, actorName = bob.name)
        val a = async(Dispatchers.Default) { processor.submit(fromAna, ana.id) }
        val b = async(Dispatchers.Default) { processor.submit(fromBob, bob.id) }
        val results = listOf(a.await(), b.await())
        assertEquals(1, results.count { it is CentralDecision.Accepted })
        assertEquals(1, results.count { it is CentralDecision.Conflict })
        assertEquals(0, db.inventoryDao().batch(original.batchId!!)!!.quantity)
    }

    @Test fun legacyEventIdCannotBeReused() = runBlocking {
        val op = add(id = "old-event")
        db.inventoryDao().insertEvent(
            InventoryEvent(op.id, op.productId, op.batchId, ana.id, ana.name,
                "ADD", 1, op.occurredAt, "Evento previo"),
        )
        assertTrue(processor.submit(op, ana.id) is CentralDecision.Conflict)
        assertTrue(db.inventoryDao().product(op.productId) == null)
    }

    @Test fun malformedOrUnknownVersionIsNeverAccepted() = runBlocking {
        val op = add().copy(protocolVersion = 2)
        assertTrue(processor.submit(op, ana.id) is CentralDecision.Conflict)
        assertTrue(processor.acceptedSince(0).isEmpty())
        assertEquals(op.copy(protocolVersion = 1), SyncOperationCodec.decode(SyncOperationCodec.encode(op.copy(protocolVersion = 1))))
        assertFalse(SyncOperationCodec.encode(op).contains("local-hash"))
    }
}
