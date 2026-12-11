package es.lapreperdespensa.data

import androidx.room.withTransaction
import es.lapreperdespensa.util.ExpiryWindow
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class InventoryRepository(private val db: InventoryDatabase) {
    private val dao = db.inventoryDao()
    fun products(query: String, type: String, reserve: Boolean?, page: Int): Flow<List<ProductWithQuantity>> =
        dao.products(query.trim(), type, reserve, LocalDate.now().toString(), 20, page * 20)
    fun count(query: String, type: String, reserve: Boolean?): Flow<Int> =
        dao.productCount(query.trim(), type, reserve)
    fun batches(id: String) = dao.batches(id)
    fun events(page: Int, today: LocalDate = LocalDate.now()) =
        dao.events(today.minusMonths(2).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), 20, page * 20)
    fun alerts(today: LocalDate = LocalDate.now()) = dao.alerts(today.toString(), ExpiryWindow.cutoff(today).toString())
    fun deletedProducts(page: Int) = dao.deletedProducts(20, page * 20)
    fun deletedCount() = dao.deletedCount()
    fun members() = dao.members()
    suspend fun pendingSyncOperations() = dao.pendingSyncOperations()
    suspend fun memberByName(name: String) = dao.memberByName(name.trim())
    suspend fun register(member: Member) = dao.insertMember(member)
    suspend fun expiring(today: LocalDate) = alerts(today).first()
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
            recordLocalChange(product, batch, event(product, batch.id, actor, "ADD", quantity))
        }
    }

    suspend fun addBatch(productId: String, quantity: Int, expiresOn: String?, actor: Member): Boolean = db.withTransaction {
        require(quantity > 0)
        val product = dao.product(productId) ?: return@withTransaction false
        if (product.deletedAt != null) return@withTransaction false
        val batch = Batch(UUID.randomUUID().toString(), product.id, quantity, expiresOn)
        dao.insertBatch(batch)
        recordLocalChange(product, batch, event(product, batch.id, actor, "ADD_BATCH", quantity))
        true
    }

    suspend fun addOneToBatch(productId: String, batchId: String, actor: Member): Boolean = db.withTransaction {
        val product = dao.product(productId) ?: return@withTransaction false
        if (product.deletedAt != null) return@withTransaction false
        val batch = dao.batch(batchId) ?: return@withTransaction false
        if (batch.productId != productId || (batch.expiresOn != null && batch.expiresOn < LocalDate.now().toString())) return@withTransaction false
        require(batch.quantity < Int.MAX_VALUE) { "El lote ha alcanzado la cantidad máxima" }
        dao.setQuantity(batch.id, batch.quantity + 1)
        recordLocalChange(product, batch, event(product, batch.id, actor, "ADD_BATCH", 1))
        true
    }

    suspend fun subtract(productId: String, actor: Member): Boolean = db.withTransaction {
        val product = dao.product(productId) ?: return@withTransaction false
        if (product.deletedAt != null) return@withTransaction false
        val batch = dao.availableBatches(productId, LocalDate.now().toString()).firstOrNull() ?: return@withTransaction false
        dao.setQuantity(batch.id, batch.quantity - 1)
        recordLocalChange(product, batch, event(product, batch.id, actor, "SUBTRACT", -1))
        true
    }

    suspend fun delete(productId: String, actor: Member): Boolean = db.withTransaction {
        val product = dao.product(productId) ?: return@withTransaction false
        if (product.deletedAt != null) return@withTransaction false
        val remaining = dao.availableBatches(productId, LocalDate.now().toString()).sumOf { it.quantity }
        val deletedAt = System.currentTimeMillis()
        if (dao.softDelete(productId, deletedAt) != 1) return@withTransaction false
        recordLocalChange(product.copy(deletedAt = deletedAt), null, event(product, null, actor, "DELETE", -remaining))
        true
    }

    suspend fun expireOverdue(today: LocalDate = LocalDate.now()): Int = db.withTransaction {
        val expired = dao.overdueBatches(today.toString())
        expired.forEach { batch ->
            val product = dao.product(batch.productId) ?: return@forEach
            dao.setQuantity(batch.batchId, 0)
            dao.insertEvent(
                event(product, batch.batchId, SYSTEM_ACTOR, "EXPIRE", -batch.quantity)
                    .copy(snapshot = "${product.name} · Caducidad: ${batch.expiresOn} · ${batch.quantity} uds. retiradas"),
            )
        }
        expired.size
    }

    private companion object {
        val SYSTEM_ACTOR = Member("system:expiry", "Sistema", "", "")
    }

    // Called only inside the same Room transaction as the inventory change.
    // Automatic expiry is intentionally not queued on every client: only a future
    // central may originate the authoritative EXPIRE operation.
    private suspend fun recordLocalChange(product: Product, batch: Batch?, event: InventoryEvent) {
        dao.insertEvent(event)
        dao.insertSyncOperation(
            SyncOperation(
                id = event.id, protocolVersion = 1, productId = product.id, batchId = batch?.id,
                actorId = event.actorId, actorName = event.actorName, action = event.action,
                delta = event.delta, occurredAt = event.occurredAt,
                productName = product.name, description = product.description,
                type = product.type, reserve = product.reserve, barcode = product.barcode,
                expiresOn = batch?.expiresOn, deletedAt = product.deletedAt,
            ),
        )
    }

    private fun event(product: Product, batchId: String?, actor: Member, action: String, delta: Int) =
        InventoryEvent(
            id = UUID.randomUUID().toString(), productId = product.id, batchId = batchId,
            actorId = actor.id, actorName = actor.name, action = action, delta = delta,
            occurredAt = System.currentTimeMillis(),
            snapshot = "${product.name} · ${product.description} · ${product.type} · ${if (product.reserve) "Reserva" else "Diario"}",
        )
}
