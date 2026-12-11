package es.lapreperdespensa.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InventoryMigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val name = "inventory-migration-test"

    @get:Rule val helper = MigrationTestHelper(instrumentation, InventoryDatabase::class.java)

    @Test fun migrationPreservesInventoryAndHistoryWithoutInventingPendingOperations() = runBlocking {
        helper.createDatabase(name, 1).apply {
            execSQL("INSERT INTO members (id, name, salt, pinHash) VALUES ('m1', 'Ana', 'local-salt', 'local-hash')")
            execSQL("INSERT INTO products (id, name, description, type, reserve, barcode, deletedAt) VALUES ('p1', 'Agua', 'Botellas', 'Otros', 0, '123', NULL)")
            execSQL("INSERT INTO batches (id, productId, quantity, expiresOn) VALUES ('b1', 'p1', 4, '2030-01-01')")
            execSQL("INSERT INTO events (id, productId, batchId, actorId, actorName, action, delta, occurredAt, snapshot) VALUES ('e1', 'p1', 'b1', 'm1', 'Ana', 'ADD', 4, 1000, 'Agua antigua')")
            close()
        }

        helper.runMigrationsAndValidate(name, 5, true, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).close()
        val db = Room.databaseBuilder(instrumentation.targetContext, InventoryDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            val dao = db.inventoryDao()
            assertEquals(4, dao.products("", "", null, "2026-12-11", 20, 0).first().single().quantity)
            assertEquals("local-hash", dao.memberByName("Ana")!!.pinHash)
            assertEquals("Agua antigua", dao.events(0, 20, 0).first().single().snapshot)
            assertTrue(dao.pendingSyncOperations().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test fun migrationFromSecondVersionRetainsPendingOperations() = runBlocking {
        helper.createDatabase(name, 2).apply {
            execSQL("INSERT INTO sync_outbox (id, protocolVersion, productId, batchId, actorId, actorName, action, delta, occurredAt, productName, description, type, reserve, barcode, expiresOn, deletedAt) VALUES ('op1', 1, 'p1', 'b1', 'm1', 'Ana', 'ADD', 1, 1000, 'Agua', '', 'Otros', 0, NULL, NULL, NULL)")
            close()
        }
        helper.runMigrationsAndValidate(name, 5, true, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).close()
        val db = Room.databaseBuilder(instrumentation.targetContext, InventoryDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            assertEquals("op1", db.inventoryDao().pendingSyncOperations().single().id)
            assertTrue(db.inventoryDao().acceptedSince(0, 100).isEmpty())
        } finally {
            db.close()
        }
    }

    @Test fun migrationFromThirdVersionPreservesReceiptsAndStartsWithNoTrustedDevices() = runBlocking {
        helper.createDatabase(name, 3).apply {
            execSQL("INSERT INTO sync_log (sequence, operationId, payload) VALUES (9, 'op9', 'payload')")
            close()
        }
        helper.runMigrationsAndValidate(name, 5, true, MIGRATION_3_4, MIGRATION_4_5).close()
        val db = Room.databaseBuilder(instrumentation.targetContext, InventoryDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            assertEquals(9L, db.inventoryDao().acceptedSince(0, 100).single().sequence)
            assertTrue(db.inventoryDao().authorizedDevices().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test fun migrationFromFourthVersionKeepsTrustedDevicesAndAddsEmptyConflicts() = runBlocking {
        helper.createDatabase(name, 4).apply {
            execSQL("INSERT INTO authorized_devices (keyId, publicKey, memberId, lastSeenAt, revokedAt) VALUES ('key', 'public', 'member', 1000, NULL)")
            close()
        }
        helper.runMigrationsAndValidate(name, 5, true, MIGRATION_4_5).close()
        val db = Room.databaseBuilder(instrumentation.targetContext, InventoryDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            assertEquals("key", db.inventoryDao().authorizedDevices().single().keyId)
            assertTrue(db.inventoryDao().conflicts().first().isEmpty())
        } finally {
            db.close()
        }
    }
}
