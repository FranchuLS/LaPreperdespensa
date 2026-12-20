package es.lapreperdespensa.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Recovery by file: export the pantry as JSON, hand it to another phone and
 * merge it there, contrasting movements and asking about conflicting products.
 */
@RunWith(AndroidJUnit4::class)
class JsonBackupTest {
    private lateinit var db: InventoryDatabase
    private lateinit var repository: InventoryRepository
    private val actor = Member("m1", "Ana", "salt", "hash")

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), InventoryDatabase::class.java).build()
        repository = InventoryRepository(db)
    }

    @After fun tearDown() = db.close()

    private fun fileBundle(
        members: List<Member> = emptyList(),
        products: List<Product> = emptyList(),
        batches: List<Batch> = emptyList(),
        events: List<InventoryEvent> = emptyList(),
        log: List<SyncLogEntry> = emptyList(),
    ) = ExportBundle(System.currentTimeMillis(), members, products, batches, events, log)

    private fun localProduct(id: String, name: String, barcode: String? = null, quantity: Int = 1) = runBlocking {
        db.inventoryDao().insertProduct(Product(id, name, "", "Alimentación", false, barcode))
        db.inventoryDao().insertBatch(Batch("b-$id", id, quantity, null))
    }

    @Test fun exportToJsonAndBackNeverCarriesPins() = runBlocking {
        repository.register(Member("m1", "Ana", "s3cr3t", "h4sh"))
        repository.add("Agua", "Botellas", "Alimentación", true, "123", 2, "2030-01-01", actor)

        val bundle = repository.exportBundle()
        assertEquals("", bundle.members.single().salt)
        assertEquals("", bundle.members.single().pinHash)
        val text = JsonBackup.toJson(bundle)
        assertFalse(text.contains("s3cr3t"))
        assertFalse(text.contains("h4sh"))
        assertFalse(text.contains("pinHash"))

        val parsed = JsonBackup.parse(text)
        assertEquals(bundle.members.map { it.name }, parsed.members.map { it.name })
        assertTrue(parsed.members.all { it.salt.isEmpty() && it.pinHash.isEmpty() })
        assertEquals(bundle.products, parsed.products)
        assertEquals(bundle.batches, parsed.batches)
        assertEquals(bundle.events, parsed.events)
        assertEquals(bundle.log, parsed.log)
    }

    @Test fun parseRejectsUnknownOrBrokenFiles() {
        listOf(
            "no es json",
            """{"format":"otro","version":1}""",
            """{"format":"preper-export","version":99}""",
        ).forEach { text ->
            val result = runCatching { JsonBackup.parse(text) }
            assertTrue("Debería rechazar: $text", result.isFailure)
        }
    }

    @Test fun importIntoEmptyCentralRebuildsPantryFromAnotherPhone() = runBlocking {
        val source = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(), InventoryDatabase::class.java,
        ).build()
        try {
            val sourceRepo = InventoryRepository(source, isCentral = { true })
            sourceRepo.register(Member("m1", "Ana", "s", "h"))
            sourceRepo.add("Arroz", "Bolsa", "Alimentación", true, "EAN1", 3, "2030-01-01", actor)

            val summary = repository.importBundle(sourceRepo.exportBundle(), emptyMap(), actor)

            assertEquals(1, summary.productsImported)
            assertEquals(1, summary.batchesImported)
            assertEquals(1, summary.eventsImported)
            assertEquals(1, summary.membersImported)
            assertEquals("Arroz", repository.products("", "", null, 0).first().single().name)
            assertEquals(3, repository.products("", "", null, 0).first().single().quantity)
            assertEquals(1, repository.events(0).first().size)
            assertEquals(listOf("Ana"), repository.members().first().map { it.name })
        } finally { source.close() }
    }

    @Test fun conflictAsksTheUserAndLocalChoiceKeepsThisPhone() = runBlocking {
        localProduct("p1", "Arroz viejo", quantity = 2)
        db.inventoryDao().insertEvent(
            InventoryEvent("ev-local", "p1", null, actor.id, actor.name, "ADD", 2, Instant.now().toEpochMilli(), "local"),
        )
        val file = fileBundle(
            products = listOf(Product("p1", "Arroz", "Bolsa", "Alimentación", false, null)),
            batches = listOf(Batch("b-file", "p1", 5, "2030-01-01")),
            events = listOf(
                InventoryEvent("ev-file", "p1", "b-file", actor.id, actor.name, "ADD", 5, Instant.now().toEpochMilli(), "file"),
            ),
        )

        val conflict = repository.detectImportConflicts(file).single()
        assertEquals(ConflictKind.SAME_ID, conflict.kind)
        assertTrue(conflict.metadataDiffers)
        assertTrue(conflict.stockDiffers)
        assertEquals(2, conflict.localQuantity)
        assertEquals(5, conflict.incomingQuantity)

        val summary = repository.importBundle(file, mapOf("p1" to ConflictResolution.LOCAL), actor)
        assertEquals(1, summary.productsKeptLocal)
        assertEquals("Arroz viejo", repository.products("", "", null, 0).first().single().name)
        assertEquals(2, repository.products("", "", null, 0).first().single().quantity)

        // Movements of both sides survive; nothing local is deleted.
        val events = db.inventoryDao().events(0L, 20, 0).first()
        assertEquals(setOf("ev-local", "ev-file"), events.map { it.id }.toSet())
        assertEquals(1, summary.eventsOnlyLocal)
    }

    @Test fun fileChoiceTakesMetadataAndStockFromFile() = runBlocking {
        localProduct("p1", "Arroz viejo", quantity = 2)
        val file = fileBundle(
            products = listOf(Product("p1", "Arroz", "Bolsa", "Alimentación", false, null)),
            batches = listOf(Batch("b-file", "p1", 5, "2030-01-01")),
        )

        val summary = repository.importBundle(file, mapOf("p1" to ConflictResolution.JSON), actor)
        assertEquals(1, summary.productsUpdated)
        val product = repository.products("", "", null, 0).first().single()
        assertEquals("Arroz", product.name)
        assertEquals("Bolsa", product.description)
        assertEquals(5, product.quantity)
        assertEquals(0, summary.productsKeptLocal)
    }

    @Test fun mergeChoiceUnitesBatchesWithoutLosingEither() = runBlocking {
        localProduct("p1", "Arroz", quantity = 2)
        val file = fileBundle(
            products = listOf(Product("p1", "Arroz", "", "Alimentación", false, null)),
            batches = listOf(Batch("b-file", "p1", 5, "2030-01-01")),
        )

        val conflict = repository.detectImportConflicts(file).single()
        assertFalse(conflict.metadataDiffers)
        assertTrue(conflict.stockDiffers)

        val summary = repository.importBundle(file, mapOf("p1" to ConflictResolution.MERGE), actor)
        assertEquals(1, summary.productsMerged)
        assertEquals(7, repository.products("", "", null, 0).first().single().quantity)
        val batches = db.inventoryDao().batches("p1").first()
        assertEquals(2, batches.first { it.id == "b-p1" }.quantity)
        assertEquals(5, batches.first { it.id == "b-file" }.quantity)
    }

    @Test fun barcodeConflictCanKeepTheLocalProduct() = runBlocking {
        localProduct("p-local", "Leche", barcode = "EAN9", quantity = 2)
        val file = fileBundle(
            products = listOf(Product("p-file", "Agua", "Botellas", "Alimentación", true, "EAN9")),
            batches = listOf(Batch("b-file", "p-file", 4, null)),
        )

        val conflict = repository.detectImportConflicts(file).single()
        assertEquals(ConflictKind.BARCODE, conflict.kind)
        assertEquals("p-local", conflict.local.id)

        val summary = repository.importBundle(file, mapOf("p-file" to ConflictResolution.LOCAL), actor)
        assertEquals(1, summary.productsKeptLocal)
        assertEquals(0, summary.productsImported)
        assertNull(db.inventoryDao().product("p-file"))
        assertEquals("EAN9", db.inventoryDao().product("p-local")!!.barcode)
        assertEquals(2, repository.products("", "", null, 0).first().single().quantity)
    }

    @Test fun barcodeConflictTakingFileFreesLocalCodeAndAuditsIt() = runBlocking {
        localProduct("p-local", "Leche", barcode = "EAN9", quantity = 2)
        val file = fileBundle(
            products = listOf(Product("p-file", "Agua", "Botellas", "Alimentación", true, "EAN9")),
            batches = listOf(Batch("b-file", "p-file", 4, null)),
        )

        val summary = repository.importBundle(file, mapOf("p-file" to ConflictResolution.JSON), actor)
        assertEquals(1, summary.productsImported)
        assertEquals(1, summary.clearedBarcodes)
        assertEquals("EAN9", db.inventoryDao().product("p-file")!!.barcode)
        assertNull(db.inventoryDao().product("p-local")!!.barcode)
        assertEquals(4, repository.products("Agua", "", null, 0).first().single().quantity)
        assertTrue(repository.events(0).first().any { it.action == "EDIT" })
    }

    @Test fun memberWithSameNameIsSkippedInsteadOfRenamed() = runBlocking {
        db.inventoryDao().insertMember(Member("m-local", "Ana", "s", "h"))
        val file = fileBundle(members = listOf(Member("m-file", "Ana", "", "")))

        val summary = repository.importBundle(file, emptyMap(), actor)
        assertEquals(1, summary.membersSkipped)
        assertEquals(0, summary.membersImported)
        assertEquals("m-local", db.inventoryDao().memberByName("Ana")!!.id)
    }

    @Test fun sharedSequenceIsOnlyImportedByACentral() = runBlocking {
        val file = fileBundle(
            log = listOf(
                SyncLogEntry(operationId = "op1", payload = "{}"),
                SyncLogEntry(operationId = "op2", payload = "{}"),
            ),
        )

        val clientSummary = repository.importBundle(file, emptyMap(), actor)
        assertEquals(0, clientSummary.logImported)
        assertNull(db.inventoryDao().acceptedOperation("op1"))

        val centralDb = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(), InventoryDatabase::class.java,
        ).build()
        try {
            val central = InventoryRepository(centralDb, isCentral = { true })
            val summary = central.importBundle(file, emptyMap(), actor)
            assertEquals(2, summary.logImported)
            assertNotNull(centralDb.inventoryDao().acceptedOperation("op1"))
            assertNotNull(centralDb.inventoryDao().acceptedOperation("op2"))
        } finally { centralDb.close() }
    }
}
