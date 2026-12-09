package es.lapreperdespensa.data

import androidx.room.withTransaction
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow

class InventoryRepository(private val db: InventoryDatabase) {
    private val dao = db.inventoryDao()
    fun products(query: String, type: String, reserve: Boolean?, page: Int): Flow<List<ProductWithQuantity>> =
        dao.products(query.trim(), type, reserve, 20, page * 20)
    fun count(query: String, type: String, reserve: Boolean?): Flow<Int> =
        dao.productCount(query.trim(), type, reserve)
    fun batches(id: String) = dao.batches(id)
    fun events(page: Int) = dao.events(20, page * 20)
    fun deletedProducts(page: Int) = dao.deletedProducts(20, page * 20)
    fun deletedCount() = dao.deletedCount()
    fun members() = dao.members()
    suspend fun memberByName(name: String) = dao.memberByName(name.trim())
    suspend fun register(member: Member) = dao.insertMember(member)
    suspend fun expiring(cutoff: LocalDate) = dao.expiring(cutoff.toString())
    suspend fun activeByBarcode(barcode: String): Product? =
        barcode.trim().takeIf { it.isNotBlank() }?.let { dao.activeByBarcode(it) }

    suspend fun add(
        name: String, description: String, type: String, reserve: Boolean,
        barcode: String?, quantity: Int, expiresOn: String?, actor: Member,
    ) {
        require(name.isNotBlank() && quantity > 0)
        val product = Product(UUID.randomUUID().toString(), name.trim(), description.trim(), type, reserve, barcode?.trim()?.ifBlank { null })
        val batch = Batch(UUID.randomUUID().toString(), product.id, quantity, expiresOn)
        db.withTransaction {
            require(product.barcode == null || dao.activeByBarcode(product.barcode) == null) {
                "Este código ya pertenece a un producto; añádelo como lote."
            }
            dao.insertProduct(product)
            dao.insertBatch(batch)
            dao.insertEvent(event(product, batch.id, actor, "ADD", quantity))
        }
    }

    suspend fun addBatch(productId: String, quantity: Int, expiresOn: String?, actor: Member): Boolean = db.withTransaction {
        require(quantity > 0)
        val product = dao.product(productId) ?: return@withTransaction false
        if (product.deletedAt != null) return@withTransaction false
        val batch = Batch(UUID.randomUUID().toString(), product.id, quantity, expiresOn)
        dao.insertBatch(batch)
        dao.insertEvent(event(product, batch.id, actor, "ADD_BATCH", quantity))
        true
    }

    suspend fun addOneToBatch(productId: String, batchId: String, actor: Member): Boolean = db.withTransaction {
        val product = dao.product(productId) ?: return@withTransaction false
        if (product.deletedAt != null) return@withTransaction false
        val batch = dao.batch(batchId) ?: return@withTransaction false
        if (batch.productId != productId) return@withTransaction false
        require(batch.quantity < Int.MAX_VALUE) { "El lote ha alcanzado la cantidad máxima" }
        dao.setQuantity(batch.id, batch.quantity + 1)
        dao.insertEvent(event(product, batch.id, actor, "ADD_BATCH", 1))
        true
    }

    suspend fun subtract(productId: String, actor: Member): Boolean = db.withTransaction {
        val product = dao.product(productId) ?: return@withTransaction false
        if (product.deletedAt != null) return@withTransaction false
        val batch = dao.availableBatches(productId).firstOrNull() ?: return@withTransaction false
        dao.setQuantity(batch.id, batch.quantity - 1)
        dao.insertEvent(event(product, batch.id, actor, "SUBTRACT", -1))
        true
    }

    suspend fun delete(productId: String, actor: Member): Boolean = db.withTransaction {
        val product = dao.product(productId) ?: return@withTransaction false
        if (product.deletedAt != null) return@withTransaction false
        val remaining = dao.availableBatches(productId).sumOf { it.quantity }
        if (dao.softDelete(productId, System.currentTimeMillis()) != 1) return@withTransaction false
        dao.insertEvent(event(product, null, actor, "DELETE", -remaining))
        true
    }

    private fun event(product: Product, batchId: String?, actor: Member, action: String, delta: Int) =
        InventoryEvent(
            id = UUID.randomUUID().toString(), productId = product.id, batchId = batchId,
            actorId = actor.id, actorName = actor.name, action = action, delta = delta,
            occurredAt = System.currentTimeMillis(),
            snapshot = "${product.name} · ${product.description} · ${product.type} · ${if (product.reserve) "Reserva" else "Diario"}",
        )
}
