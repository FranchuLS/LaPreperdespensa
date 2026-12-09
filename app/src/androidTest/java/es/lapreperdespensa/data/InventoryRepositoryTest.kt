package es.lapreperdespensa.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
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
}
