package es.lapreperdespensa.data

import androidx.room.withTransaction
import java.time.LocalDate

sealed interface CentralDecision {
    data class Accepted(val sequence: Long, val duplicate: Boolean = false) : CentralDecision
    data class Conflict(val reason: String, val duplicate: Boolean = false) : CentralDecision
    data class Unauthorized(val reason: String) : CentralDecision
}

/**
 * Serializes authoritative inventory edits in Room. The caller must first
 * authenticate the device and pass the member ID assigned by the central;
 * a PIN or an unverified actor ID is never an authentication credential.
 */
class CentralInventoryProcessor(private val db: InventoryDatabase) {
    private val dao = db.inventoryDao()

    suspend fun snapshot(): InventorySnapshot = db.withTransaction {
        InventorySnapshot(dao.allProducts(), dao.allBatches())
    }

    suspend fun acceptedSince(cursor: Long, limit: Int = 100): List<SyncLogEntry> =
        dao.acceptedSince(cursor.coerceAtLeast(0), limit.coerceIn(1, 100))

    suspend fun submit(op: SyncOperation, authenticatedMemberId: String): CentralDecision = db.withTransaction {
        val member = dao.memberById(authenticatedMemberId)
            ?: return@withTransaction CentralDecision.Unauthorized("Usuario no autorizado")
        if (op.actorId != member.id || op.actorName != member.name) {
            return@withTransaction CentralDecision.Unauthorized("Autor no autorizado")
        }
        val payload = SyncOperationCodec.encode(op)
        if (payload.toByteArray(Charsets.UTF_8).size > SyncOperationCodec.MAX_BYTES) {
            return@withTransaction CentralDecision.Unauthorized("Operación demasiado grande")
        }
        dao.acceptedOperation(op.id)?.let {
            return@withTransaction if (it.payload == payload) CentralDecision.Accepted(it.sequence, duplicate = true)
            else CentralDecision.Conflict("ID reutilizado con otro contenido")
        }
        dao.rejectedOperation(op.id)?.let {
            return@withTransaction if (it.payload == payload) CentralDecision.Conflict(it.reason, duplicate = true)
            else CentralDecision.Conflict("ID reutilizado con otro contenido")
        }

        val reason = if (dao.eventById(op.id) != null) "ID ya existe en historial local"
        else validateAndApply(op)
        if (reason != null) {
            dao.insertRejected(SyncRejection(op.id, payload, reason))
            CentralDecision.Conflict(reason)
        } else {
            val sequence = dao.insertAccepted(SyncLogEntry(operationId = op.id, payload = payload))
            CentralDecision.Accepted(sequence)
        }
    }

    // The returned reason must be stable: it becomes a durable rejection receipt.
    private suspend fun validateAndApply(op: SyncOperation): String? {
        if (op.protocolVersion != SyncOperationCodec.VERSION || op.id.isBlank() ||
            op.productId.isBlank() || op.productName.isBlank() || op.delta == Int.MIN_VALUE ||
            op.occurredAt <= 0 || op.deletedAt != null && op.action != "DELETE"
        ) return "Campos o versión no admitidos"
        if (op.expiresOn != null && runCatching { LocalDate.parse(op.expiresOn) }.isFailure) {
            return "Fecha no válida"
        }
        val product = dao.product(op.productId)
        val batch = op.batchId?.let { dao.batch(it) }
        // Quantity operations only require the product to exist: metadata may have
        // been edited (EDIT) after this operation was created offline.
        val matchingProduct = product != null && product.deletedAt == null
        val event = InventoryEvent(
            id = op.id, productId = op.productId, batchId = op.batchId,
            actorId = op.actorId, actorName = op.actorName, action = op.action,
            delta = op.delta, occurredAt = op.occurredAt,
            snapshot = "${op.productName} · ${op.description} · ${op.type} · ${if (op.reserve) "Reserva" else "Diario"}",
        )
        when (op.action) {
            "ADD" -> {
                if (op.delta <= 0 || op.batchId == null || product != null || batch != null ||
                    op.barcode != null && dao.activeByBarcode(op.barcode) != null ||
                    op.deletedAt != null
                ) return "Producto o código duplicado"
                dao.insertProduct(Product(op.productId, op.productName, op.description, op.type, op.reserve, op.barcode))
                dao.insertBatch(Batch(op.batchId, op.productId, op.delta, op.expiresOn))
            }
            "ADD_BATCH" -> {
                if (!matchingProduct || op.delta <= 0 || op.batchId == null || op.deletedAt != null) {
                    return "Producto o lote no disponible"
                }
                if (batch == null) {
                    dao.insertBatch(Batch(op.batchId, op.productId, op.delta, op.expiresOn))
                } else {
                    if (batch.productId != op.productId || batch.expiresOn != op.expiresOn ||
                        batch.quantity > Int.MAX_VALUE - op.delta
                    ) return "Lote incompatible o cantidad excesiva"
                    dao.setQuantity(batch.id, batch.quantity + op.delta)
                }
            }
            "SUBTRACT" -> {
                if (!matchingProduct || op.delta != -1 || op.batchId == null || batch == null ||
                    batch.productId != op.productId || batch.expiresOn != op.expiresOn ||
                    batch.quantity <= 0 ||
                    batch.expiresOn != null && batch.expiresOn < LocalDate.now().toString() ||
                    dao.availableBatches(op.productId, LocalDate.now().toString()).firstOrNull()?.id != batch.id
                ) return "Stock insuficiente o lote no prioritario"
                dao.setQuantity(batch.id, batch.quantity - 1)
            }
            "DELETE" -> {
                if (!matchingProduct || op.batchId != null || op.deletedAt == null ||
                    op.delta != -dao.availableBatches(op.productId, LocalDate.now().toString()).sumOf { it.quantity }
                ) return "Producto modificado o eliminado"
                if (dao.softDelete(op.productId, op.deletedAt) != 1) return "Producto ya eliminado"
            }
            "EDIT" -> {
                if (!matchingProduct || op.delta != 0 || op.batchId != null || op.deletedAt != null) {
                    return "Producto no disponible para edición"
                }
                val holder = op.barcode?.let { dao.activeByBarcode(it) }
                if (holder != null && holder.id != op.productId) return "Producto o código duplicado"
                dao.updateProduct(op.productId, op.productName, op.description, op.type,
                    op.reserve, op.barcode, null)
            }
            else -> return "Acción no admitida"
        }
        dao.insertEvent(event)
        return null
    }
}

data class InventorySnapshot(val products: List<Product>, val batches: List<Batch>)
