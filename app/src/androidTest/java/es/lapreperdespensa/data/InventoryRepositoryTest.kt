package es.lapreperdespensa.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InventoryRepositoryTest {
    private lateinit var db: InventoryDatabase
    private lateinit var repository: InventoryRepository
    private val actor = Member("m1", "Ana", "salt", "hash")

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), InventoryDatabase::class.java).build()
        repository = InventoryRepository(db)
    }

    @After fun tearDown() = db.close()

    @Test fun subtractionAndDeleteAreAuditedAndCannotGoBelowZero() = runBlocking {
        repository.add("Agua", "Botellas", "Alimentación", true, "123", 1, "2030-01-01", actor)
        val product = repository.products("", "", null, 0).first().single()
        assertTrue(repository.subtract(product.id, actor))
        assertFalse(repository.subtract(product.id, actor))
        assertEquals(0, repository.products("", "", null, 0).first().single().quantity)
        assertTrue(repository.delete(product.id, actor))
        assertTrue(repository.products("", "", null, 0).first().isEmpty())
        assertEquals(1, repository.deletedCount().first())
        assertEquals("Ana", repository.deletedProducts(0).first().single().deletedBy)
        assertEquals(setOf("DELETE", "SUBTRACT", "ADD"), repository.events(0).first().map { it.action }.toSet())
        assertEquals(1, db.inventoryDao().batches(product.id).first().size)
    }

    @Test fun searchFindsNameDescriptionAndBarcode() = runBlocking {
        repository.add("Pilas", "Recargables", "Baterías", false, "9988", 2, null, actor)
        assertEquals(1, repository.products("pil", "", null, 0).first().size)
        assertEquals(1, repository.products("Recarg", "", null, 0).first().size)
        assertEquals(1, repository.products("9988", "", null, 0).first().size)
        assertEquals(0, repository.products("", "", true, 0).first().size)
    }

    @Test fun replenishmentPreservesProductAndSubtractsEarliestExpiryFirst() = runBlocking {
        repository.add("Arroz", "Bolsa", "Alimentación", true, "EAN123", 2, "2031-12-01", actor)
        val original = repository.activeByBarcode("EAN123")!!
        assertTrue(repository.addBatch(original.id, 3, "2030-01-01", actor))
        assertEquals(5, repository.products("EAN123", "", null, 0).first().single().quantity)
        assertTrue(repository.subtract(original.id, actor))
        val batches = repository.batches(original.id).first()
        assertEquals(2, batches.first { it.expiresOn == "2030-01-01" }.quantity)
        assertEquals(2, batches.first { it.expiresOn == "2031-12-01" }.quantity)
        assertEquals(3, repository.events(0).first().size)
    }

    @Test fun quickReplenishmentUpdatesOnlyChosenBatchAndAuditsIt() = runBlocking {
        repository.add("Arroz", "Bolsa", "Alimentación", false, "EAN123", 2, "2031-12-01", actor)
        val product = repository.activeByBarcode("EAN123")!!
        assertTrue(repository.addBatch(product.id, 4, "2030-01-01", actor))
        val batches = repository.batches(product.id).first()
        val chosen = batches.first { it.expiresOn == "2031-12-01" }
        val other = batches.first { it.expiresOn == "2030-01-01" }

        assertTrue(repository.addOneToBatch(product.id, chosen.id, actor))
        val updated = repository.batches(product.id).first()
        assertEquals(3, updated.first { it.id == chosen.id }.quantity)
        assertEquals("2031-12-01", updated.first { it.id == chosen.id }.expiresOn)
        assertEquals(4, updated.first { it.id == other.id }.quantity)
        assertEquals(7, repository.products("EAN123", "", null, 0).first().single().quantity)
        val event = repository.events(0).first().first()
        assertEquals("ADD_BATCH", event.action)
        assertEquals(chosen.id, event.batchId)
        assertEquals(1, event.delta)
        assertEquals(actor.id, event.actorId)
        assertFalse(repository.addOneToBatch(product.id, "unknown", actor))
        assertEquals(3, repository.events(0).first().size)
    }

    @Test fun quickReplenishmentRejectsBatchFromAnotherProductAndDeletedProduct() = runBlocking {
        repository.add("Arroz", "", "Alimentación", false, "EAN123", 1, null, actor)
        repository.add("Agua", "", "Alimentación", false, "EAN456", 1, null, actor)
        val rice = repository.activeByBarcode("EAN123")!!
        val water = repository.activeByBarcode("EAN456")!!
        val otherBatch = repository.batches(water.id).first().single()

        assertFalse(repository.addOneToBatch(rice.id, otherBatch.id, actor))
        assertTrue(repository.delete(rice.id, actor))
        assertFalse(repository.addOneToBatch(rice.id, repository.batches(rice.id).first().single().id, actor))
        assertEquals(1, repository.batches(rice.id).first().single().quantity)
    }

    @Test fun expiryRemovesOnlyOverdueBatchAndWritesSingleSystemEvent() = runBlocking {
        val today = LocalDate.now()
        repository.add("Arroz", "Bolsa", "Alimentación", false, "R1", 3, today.minusDays(1).toString(), actor)
        val product = repository.activeByBarcode("R1")!!
        assertTrue(repository.addBatch(product.id, 4, today.toString(), actor))
        assertTrue(repository.addBatch(product.id, 5, today.plusDays(15).toString(), actor))
        val before = repository.batches(product.id).first()
        assertEquals(9, repository.products("R1", "", null, 0).first().single().quantity)
        assertEquals(2, repository.alerts(today).first().size)
        assertFalse(repository.addOneToBatch(product.id, before.first { it.expiresOn == today.minusDays(1).toString() }.id, actor))

        assertEquals(1, repository.expireOverdue(today))
        assertEquals(0, repository.expireOverdue(today))
        assertEquals(9, repository.products("R1", "", null, 0).first().single().quantity)
        val after = repository.batches(product.id).first()
        assertEquals(0, after.first { it.expiresOn == today.minusDays(1).toString() }.quantity)
        assertEquals(4, after.first { it.expiresOn == today.toString() }.quantity)
        assertEquals(5, after.first { it.expiresOn == today.plusDays(15).toString() }.quantity)
        val expired = repository.events(0).first().filter { it.action == "EXPIRE" }.single()
        assertEquals(-3, expired.delta)
        assertEquals("system:expiry", expired.actorId)
        assertEquals("Sistema", expired.actorName)
        assertTrue(expired.snapshot.contains(today.minusDays(1).toString()))
        assertEquals(1, repository.count("R1", "", null).first())
    }

    @Test fun productWithOnlyExpiredStockRemainsVisibleAtZero() = runBlocking {
        val today = LocalDate.now()
        repository.add("Leche", "", "Alimentación", false, "L1", 2, today.minusDays(1).toString(), actor)
        val product = repository.activeByBarcode("L1")!!

        assertEquals(0, repository.products("L1", "", null, 0).first().single().quantity)
        assertEquals(1, repository.expireOverdue(today))
        assertEquals(0, repository.products("L1", "", null, 0).first().single().quantity)
        assertFalse(repository.subtract(product.id, actor))
        assertTrue(repository.alerts(today).first().isEmpty())
        assertEquals(1, repository.count("L1", "", null).first())
    }

    @Test fun oldHistoryIsHiddenWithoutDeletingEventsOrDeletedProducts() = runBlocking {
        val today = LocalDate.now()
        repository.add("Conserva", "", "Otros", false, "OLD", 1, null, actor)
        val product = repository.activeByBarcode("OLD")!!
        repository.delete(product.id, actor)
        val oldTimestamp = today.minusMonths(2).minusDays(1)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        db.inventoryDao().insertEvent(
            InventoryEvent("old-event", product.id, null, actor.id, actor.name,
                "SUBTRACT", -1, oldTimestamp, "Conserva · evento antiguo"),
        )
        assertFalse(repository.events(0, today).first().any { it.id == "old-event" })
        assertTrue(db.inventoryDao().events(0L, 20, 0).first().any { it.id == "old-event" })
        assertEquals("Ana", repository.deletedProducts(0).first().single().deletedBy)
    }

    @Test fun localEditsQueueStructuredOperationsAtomicallyWithEvents() = runBlocking {
        repository.add("Agua", "Botellas", "Alimentación", true, "SYNC", 2, "2030-01-01", actor)
        val product = repository.activeByBarcode("SYNC")!!
        assertTrue(repository.addBatch(product.id, 3, null, actor))
        assertTrue(repository.addOneToBatch(product.id, repository.batches(product.id).first().first { it.expiresOn == null }.id, actor))
        assertTrue(repository.subtract(product.id, actor))
        assertTrue(repository.delete(product.id, actor))
        assertFalse(repository.subtract(product.id, actor))

        val pending = repository.pendingSyncOperations()
        val events = repository.events(0).first()
        assertEquals(5, pending.size)
        assertEquals(events.map { it.id }.toSet(), pending.map { it.id }.toSet())
        assertTrue(pending.all { it.protocolVersion == 1 && it.actorId == actor.id && it.actorName == actor.name })
        assertTrue(pending.all { it.productId == product.id && it.barcode == "SYNC" && it.productName == "Agua" })
        assertEquals(2, pending.count { it.action == "ADD_BATCH" })
        assertEquals("2030-01-01", pending.single { it.action == "ADD" }.expiresOn)
        assertEquals(-1, pending.single { it.action == "SUBTRACT" }.delta)
        assertTrue(pending.single { it.action == "DELETE" }.deletedAt != null)
        assertEquals(0, repository.products("", "", null, 0).first().size)
    }

    @Test fun invalidChangesNeverCreateOutboxEntries() = runBlocking {
        repository.add("Leche", "", "Otros", false, "EMPTY", 1, null, actor)
        val product = repository.activeByBarcode("EMPTY")!!
        assertTrue(repository.subtract(product.id, actor))
        val before = repository.pendingSyncOperations().size
        assertFalse(repository.subtract(product.id, actor))
        assertFalse(repository.addOneToBatch(product.id, "missing", actor))
        assertEquals(before, repository.pendingSyncOperations().size)
    }

    @Test fun editUpdatesMetadataQueuesDeltaZeroAndNeverTouchesStock() = runBlocking {
        repository.add("Agua", "Botellas", "Alimentación", true, "E1", 2, "2030-01-01", actor)
        val product = repository.activeByBarcode("E1")!!

        assertTrue(repository.update(product.id, "  Agua mineral ", "Garrafa", "Otros", false, "E2", actor))
        val edited = repository.products("", "", null, 0).first().single()
        assertEquals("Agua mineral", edited.name)
        assertEquals("Garrafa", edited.description)
        assertEquals("Otros", edited.type)
        assertFalse(edited.reserve)
        assertEquals("E2", edited.barcode)
        assertEquals(2, edited.quantity)
        assertEquals(1, repository.batches(product.id).first().size)

        val pending = repository.pendingSyncOperations()
        val edit = pending.single { it.action == "EDIT" }
        assertEquals(0, edit.delta)
        assertEquals(null, edit.batchId)
        assertEquals(null, edit.deletedAt)
        assertEquals("Agua mineral", edit.productName)
        assertEquals("E2", edit.barcode)
        assertEquals(2, pending.size)
        assertTrue(repository.events(0).first().any { it.action == "EDIT" })

        // A no-op edit records nothing.
        assertTrue(repository.update(product.id, "Agua mineral", "Garrafa", "Otros", false, "E2", actor))
        assertEquals(2, repository.pendingSyncOperations().size)

        // Barcode owned by another product is rejected inside the transaction.
        repository.add("Otra", "", "Otros", false, "E3", 1, null, actor)
        val before = repository.pendingSyncOperations().size
        runCatching { repository.update(product.id, "Agua mineral", "Garrafa", "Otros", false, "E3", actor) }
        assertEquals(before, repository.pendingSyncOperations().size)
        assertEquals("E2", repository.activeByBarcode("E2")!!.barcode)
        assertEquals(1, repository.products("E3", "", null, 0).first().size)

        assertFalse(repository.update("missing", "X", "", "Otros", false, null, actor))
        assertTrue(repository.delete(product.id, actor))
        assertFalse(repository.update(product.id, "Z", "", "Otros", false, null, actor))
    }
}
