package es.lapreperdespensa.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ClientSyncReconciliationTest {
    private lateinit var client: InventoryDatabase
    private lateinit var central: InventoryDatabase
    private val member = Member("m1", "Ana", "local", "hash")

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        client = Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java).build()
        central = Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java).build()
        client.inventoryDao().insertMember(member)
        central.inventoryDao().insertMember(member)
    }

    @After fun tearDown() {
        client.close()
        central.close()
    }

    @Test fun centralAcceptsFirstOfflineSubtractAndCorrectsSecondClient() = runBlocking {
        val source = InventoryRepository(central) { true }
        source.add("Agua", "", "Otros", false, "001", 1, null, member)
        val add = central.inventoryDao().acceptedSince(0, 100).single()
        val firstClient = InventoryRepository(client)
        firstClient.applySyncResponse(SyncResponse(emptyList(), listOf(add), 1,
            CentralInventoryProcessor(central).snapshot()))
        assertEquals(1, client.inventoryDao().allBatches().single().quantity)
        val productId = client.inventoryDao().allProducts().single().id
        assertTrue(firstClient.subtract(productId, member))
        val pending = firstClient.pendingSyncOperations().single()
        val accepted = CentralInventoryProcessor(central).submit(pending, member.id)
        assertTrue(accepted is CentralDecision.Accepted)
        val rejected = pending.copy(id = UUID.randomUUID().toString())
        val conflict = CentralInventoryProcessor(central).submit(rejected, member.id)
        assertTrue(conflict is CentralDecision.Conflict)
        // The client's own successful optimistic operation is deduplicated.
        firstClient.applySyncResponse(SyncResponse(
            listOf(OperationReceipt(pending.id, (accepted as CentralDecision.Accepted).sequence, null)),
            CentralInventoryProcessor(central).acceptedSince(1),
            2, CentralInventoryProcessor(central).snapshot(),
        ))
        assertTrue(firstClient.pendingSyncOperations().isEmpty())
        assertEquals(0, client.inventoryDao().allBatches().single().quantity)
        assertEquals(2, client.inventoryDao().acceptedSince(0, 100).size)
    }

    @Test fun rejectedOfflineProductRemainsAsConflictButNotAsStock() = runBlocking {
        val repo = InventoryRepository(client)
        repo.add("Agua", "", "Otros", false, "same", 1, null, member)
        val op = repo.pendingSyncOperations().single()
        val server = InventoryRepository(central) { true }
        server.add("Otro", "", "Otros", false, "same", 2, null, member)
        val log = central.inventoryDao().acceptedSince(0, 100)
        repo.applySyncResponse(SyncResponse(
            listOf(OperationReceipt(op.id, null, "Producto o código duplicado")),
            log, log.last().sequence, CentralInventoryProcessor(central).snapshot(),
        ))
        assertTrue(repo.pendingSyncOperations().isEmpty())
        assertTrue(repo.conflicts().first().any { it.operationId == op.id })
        assertEquals(2, repo.products("", "", null, 0).first().single().quantity)
        assertTrue(client.inventoryDao().product(op.productId)!!.deletedAt != null)
        assertTrue(client.inventoryDao().eventById(op.id) != null)
    }

    @Test fun newLocalEditCannotBeOverwrittenByStaleNetworkResponse() = runBlocking {
        val repo = InventoryRepository(client)
        repo.add("Agua", "", "Otros", false, null, 1, null, member)
        val old = repo.pendingSyncOperations().single()
        repo.add("Arroz", "", "Otros", false, null, 1, null, member)
        val result = runCatching {
            repo.applySyncResponse(SyncResponse(
                listOf(OperationReceipt(old.id, 1, null)), emptyList(), 1,
                InventorySnapshot(emptyList(), emptyList()),
            ))
        }
        assertTrue(result.isFailure)
        assertEquals(2, repo.pendingSyncOperations().size)
        assertFalse(repo.conflicts().first().isNotEmpty())
    }
}
