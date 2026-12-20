package es.lapreperdespensa.data

import androidx.room.withTransaction
import es.lapreperdespensa.util.ExpiryWindow
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class InventoryRepository(
    private val db: InventoryDatabase,
    private val isCentral: suspend () -> Boolean = { false },
) {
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
    fun pendingSyncOperationsFlow() = dao.pendingSyncOperationsFlow()
    suspend fun bootstrapCentralOutbox() = db.withTransaction {
        dao.pendingSyncOperations().forEach { operation ->
            if (dao.acceptedOperation(operation.id) == null) {
                dao.insertAccepted(SyncLogEntry(operationId = operation.id,
                    payload = SyncOperationCodec.encode(operation)))
            }
            dao.removePending(operation.id)
        }
    }
    fun conflicts() = dao.conflicts()
    suspend fun hasExistingInventory() = dao.allProducts().isNotEmpty()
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

    /**
     * Edit a product's metadata (name, description, type, reserve, barcode) without
     * touching stock. Records an EDIT event with delta 0 in the same transaction so
     * quantity operations issued before the edit still validate at the central.
     */
    suspend fun update(
        productId: String, name: String, description: String, type: String,
        reserve: Boolean, barcode: String?, actor: Member,
    ): Boolean = db.withTransaction {
        val product = dao.product(productId) ?: return@withTransaction false
        if (product.deletedAt != null) return@withTransaction false
        require(name.isNotBlank()) { "El nombre no puede estar vacío" }
        val trimmedBarcode = barcode?.trim()?.ifBlank { null }
        if (trimmedBarcode != null) {
            val holder = dao.activeByBarcode(trimmedBarcode)
            require(holder == null || holder.id == productId) {
                "Este código ya pertenece a otro producto"
            }
        }
        val updated = product.copy(
            name = name.trim(), description = description.trim(),
            type = type, reserve = reserve, barcode = trimmedBarcode,
        )
        if (updated == product) return@withTransaction true
        dao.updateProduct(updated.id, updated.name, updated.description, updated.type,
            updated.reserve, updated.barcode, updated.deletedAt)
        recordLocalChange(updated, null, event(updated, null, actor, "EDIT", 0))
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
                    .copy(snapshot = "${product.name} · Caducidad: ${batch.expiresOn} · ${batch.quantity} uds. retiradas")
                    .also { expiredEvent ->
                        if (isCentral()) {
                            dao.insertAccepted(SyncLogEntry(
                                operationId = expiredEvent.id,
                                payload = SyncOperationCodec.encode(SyncOperation(
                                    id = expiredEvent.id, protocolVersion = 1, productId = product.id,
                                    batchId = batch.batchId, actorId = SYSTEM_ACTOR.id,
                                    actorName = SYSTEM_ACTOR.name, action = "EXPIRE",
                                    delta = expiredEvent.delta, occurredAt = expiredEvent.occurredAt,
                                    productName = product.name, description = product.description,
                                    type = product.type, reserve = product.reserve, barcode = product.barcode,
                                    expiresOn = batch.expiresOn, deletedAt = product.deletedAt,
                                )),
                            ))
                        }
                    },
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
        val operation = SyncOperation(
                id = event.id, protocolVersion = 1, productId = product.id, batchId = batch?.id,
                actorId = event.actorId, actorName = event.actorName, action = event.action,
                delta = event.delta, occurredAt = event.occurredAt,
                productName = product.name, description = product.description,
                type = product.type, reserve = product.reserve, barcode = product.barcode,
                expiresOn = batch?.expiresOn, deletedAt = product.deletedAt,
            )
        if (isCentral()) {
            dao.insertAccepted(SyncLogEntry(operationId = operation.id, payload = SyncOperationCodec.encode(operation)))
        } else {
            dao.insertSyncOperation(operation)
        }
    }

    private fun event(product: Product, batchId: String?, actor: Member, action: String, delta: Int) =
        InventoryEvent(
            id = UUID.randomUUID().toString(), productId = product.id, batchId = batchId,
            actorId = actor.id, actorName = actor.name, action = action, delta = delta,
            occurredAt = System.currentTimeMillis(),
            snapshot = "${product.name} · ${product.description} · ${product.type} · ${if (product.reserve) "Reserva" else "Diario"}",
        )

    /**
     * Apply receipts, replicated history and the central's canonical stock
     * atomically. If a new local edit happened during the network round trip,
     * abort rather than overwrite that pending offline edit.
     */
    suspend fun applySyncResponse(response: SyncResponse) = db.withTransaction {
        val pending = dao.pendingSyncOperations()
        require(pending.map { it.id }.toSet() == response.receipts.map { it.operationId }.toSet()) {
            "El inventario cambió durante la sincronización; vuelve a intentarlo"
        }
        val snapshot = response.snapshot
        val productIds = snapshot.products.map { it.id }.toSet()
        require(productIds.size == snapshot.products.size &&
            snapshot.batches.map { it.id }.toSet().size == snapshot.batches.size &&
            snapshot.batches.all { it.quantity >= 0 && it.productId in productIds }
        ) { "Instantánea inválida del central" }
        val pendingById = pending.associateBy { it.id }
        for (receipt in response.receipts) {
            val operation = pendingById.getValue(receipt.operationId)
            if (receipt.conflict != null) {
                dao.insertConflict(SyncConflict(operation.id, SyncOperationCodec.encode(operation), receipt.conflict))
            } else {
                require(receipt.sequence != null && receipt.sequence > 0)
            }
            dao.removePending(operation.id)
        }
        for (entry in response.entries) {
            val prior = dao.acceptedOperation(entry.operationId)
            require(prior == null || prior == entry) { "Historial compartido no coincide" }
            if (prior != null) continue
            val operation = SyncOperationCodec.decode(entry.payload)
            require(operation.id == entry.operationId)
            dao.importAccepted(entry)
            dao.insertEventIfAbsent(
                InventoryEvent(operation.id, operation.productId, operation.batchId,
                    operation.actorId, operation.actorName, operation.action,
                    operation.delta, operation.occurredAt,
                    "${operation.productName} · ${operation.description} · ${operation.type} · ${if (operation.reserve) "Reserva" else "Diario"}"),
            )
        }
        val local = dao.allProducts()
        val rejectedIds = response.receipts.filter { it.conflict != null }
            .mapNotNull { pendingById[it.operationId]?.productId }.toSet()
        require(local.all { it.id in productIds || it.id in rejectedIds || it.deletedAt != null }) {
            "Hay productos locales antiguos que requieren revisión; no se sobrescriben"
        }
        snapshot.products.forEach { product ->
            if (dao.insertProductIfAbsent(product) == -1L) {
                dao.updateProduct(product.id, product.name, product.description, product.type,
                    product.reserve, product.barcode, product.deletedAt)
            }
        }
        local.filter { it.id !in productIds && it.deletedAt == null }.forEach {
            dao.softDelete(it.id, System.currentTimeMillis())
        }
        val batchIds = snapshot.batches.map { it.id }.toSet()
        dao.allBatches().filter { it.id !in batchIds && it.quantity > 0 }.forEach {
            dao.setQuantity(it.id, 0)
        }
        snapshot.batches.forEach { batch ->
            if (dao.insertBatchIfAbsent(batch) == -1L) {
                dao.updateBatch(batch.id, batch.productId, batch.quantity, batch.expiresOn)
            }
        }
    }

    // ---- JSON export/import: handing the pantry to another phone ----

    /** Everything needed to rebuild the pantry elsewhere. Never includes PINs or keys. */
    suspend fun exportBundle(): ExportBundle = db.withTransaction {
        ExportBundle(
            exportedAt = System.currentTimeMillis(),
            members = dao.memberRows().map { it.copy(salt = "", pinHash = "") },
            products = dao.allProducts(),
            batches = dao.allBatches(),
            events = dao.allEvents(),
            log = dao.allAcceptedEntries(),
        )
    }

    suspend fun detectImportConflicts(bundle: ExportBundle): List<ProductConflict> =
        db.withTransaction { detectConflicts(bundle) }

    /** Must run inside the transaction that will apply the import. */
    private suspend fun detectConflicts(bundle: ExportBundle): List<ProductConflict> {
        val incomingTotals = bundle.batches.groupBy { it.productId }
            .mapValues { (_, batches) -> batches.sumOf { it.quantity } }
        val conflicts = mutableListOf<ProductConflict>()
        for (incoming in bundle.products) {
            val local = dao.product(incoming.id)
            if (local != null) {
                val localQuantity = dao.totalQuantity(local.id)
                val incomingQuantity = incomingTotals[incoming.id] ?: 0
                val metadataDiffers = local.name != incoming.name ||
                    local.description != incoming.description || local.type != incoming.type ||
                    local.reserve != incoming.reserve || local.barcode != incoming.barcode ||
                    local.deletedAt != incoming.deletedAt
                val stockDiffers = localQuantity != incomingQuantity
                if (metadataDiffers || stockDiffers) {
                    conflicts += ProductConflict(ConflictKind.SAME_ID, incoming, local,
                        localQuantity, incomingQuantity, metadataDiffers, stockDiffers)
                }
            } else if (incoming.deletedAt == null && incoming.barcode != null) {
                val holder = dao.activeByBarcode(incoming.barcode)
                if (holder != null && holder.id != incoming.id) {
                    val holderQuantity = dao.totalQuantity(holder.id)
                    val incomingQuantity = incomingTotals[incoming.id] ?: 0
                    conflicts += ProductConflict(ConflictKind.BARCODE, incoming, holder,
                        holderQuantity, incomingQuantity,
                        metadataDiffers = true, stockDiffers = holderQuantity != incomingQuantity)
                }
            }
        }
        return conflicts.sortedBy { it.incoming.name.lowercase() }
    }

    /**
     * Merge a file into this phone in one transaction: movements are united
     * (never deleted), members are imported by identity only, and every product
     * listed in [resolutions] is applied as chosen. Missing resolutions default
     * to keeping the local version, so nothing is overwritten by accident.
     */
    suspend fun importBundle(
        bundle: ExportBundle, resolutions: Map<String, ConflictResolution>, actor: Member,
    ): ImportSummary = db.withTransaction {
        require(actor.name.isNotBlank())
        val stripped = bundle.copy(members = bundle.members.map { it.copy(salt = "", pinHash = "") })
        val conflicts = detectConflicts(stripped)
        val conflictsById = conflicts.associateBy { it.incoming.id }

        var membersImported = 0
        var membersSkipped = 0
        for (member in stripped.members) {
            if (member.id.isBlank() || member.name.isBlank()) continue
            if (dao.memberById(member.id) != null) continue
            if (dao.memberByName(member.name) != null) { membersSkipped++; continue }
            if (dao.insertMemberIfAbsent(member) != -1L) membersImported++ else membersSkipped++
        }

        // Movements: union of both histories; nothing local is ever removed.
        val incomingEventIds = stripped.events.map { it.id }.toSet()
        var eventsImported = 0
        for (event in stripped.events) {
            if (dao.insertEventIfAbsent(event) != -1L) eventsImported++
        }
        val eventsOnlyLocal = dao.allEvents().count { it.id !in incomingEventIds }

        var productsImported = 0
        var productsUpdated = 0
        var productsMerged = 0
        var productsKeptLocal = 0
        var batchesImported = 0
        var batchesSkipped = 0
        var clearedBarcodes = 0
        var conflictsResolved = 0

        for (incoming in stripped.products) {
            val local = dao.product(incoming.id)
            val conflict = conflictsById[incoming.id]
            if (local != null) {
                if (conflict == null) continue
                conflictsResolved++
                when (resolutions[incoming.id] ?: ConflictResolution.LOCAL) {
                    ConflictResolution.LOCAL -> productsKeptLocal++
                    ConflictResolution.JSON -> {
                        dao.updateProduct(incoming.id, incoming.name, incoming.description,
                            incoming.type, incoming.reserve, incoming.barcode, incoming.deletedAt)
                        val incomingIds = mutableSetOf<String>()
                        for (batch in stripped.batches.filter { it.productId == incoming.id }) {
                            incomingIds += batch.id
                            val existing = dao.batch(batch.id)
                            when {
                                existing == null ->
                                    if (dao.insertBatchIfAbsent(batch) != -1L) batchesImported++
                                existing.productId == incoming.id -> dao.setQuantity(batch.id, batch.quantity)
                                else -> batchesSkipped++
                            }
                        }
                        for (batch in dao.batchRows(incoming.id)) {
                            if (batch.id !in incomingIds && batch.quantity != 0) dao.setQuantity(batch.id, 0)
                        }
                        productsUpdated++
                    }
                    ConflictResolution.MERGE -> {
                        // Local metadata wins; stock is united batch by batch.
                        for (batch in stripped.batches.filter { it.productId == incoming.id }) {
                            val existing = dao.batch(batch.id)
                            when {
                                existing == null ->
                                    if (dao.insertBatchIfAbsent(batch) != -1L) batchesImported++
                                existing.productId == incoming.id && batch.quantity > existing.quantity ->
                                    dao.setQuantity(batch.id, batch.quantity)
                                existing.productId != incoming.id -> batchesSkipped++
                            }
                        }
                        productsMerged++
                    }
                }
            } else {
                val holder = if (incoming.deletedAt == null && incoming.barcode != null) {
                    dao.activeByBarcode(incoming.barcode)
                } else null
                if (holder != null && holder.id != incoming.id) {
                    conflictsResolved++
                    when (resolutions[incoming.id] ?: ConflictResolution.LOCAL) {
                        ConflictResolution.LOCAL -> productsKeptLocal++
                        ConflictResolution.JSON -> {
                            if (dao.insertProductIfAbsent(incoming) != -1L) productsImported++
                            for (batch in stripped.batches.filter { it.productId == incoming.id }) {
                                if (dao.insertBatchIfAbsent(batch) != -1L) batchesImported++
                            }
                            // The incoming record owns the code; free it locally and audit it.
                            dao.updateProduct(holder.id, holder.name, holder.description,
                                holder.type, holder.reserve, null, holder.deletedAt)
                            val freed = holder.copy(barcode = null)
                            recordLocalChange(freed, null, event(freed, null, actor, "EDIT", 0))
                            clearedBarcodes++
                        }
                        ConflictResolution.MERGE -> {
                            for (batch in stripped.batches.filter { it.productId == incoming.id }) {
                                val existing = dao.batch(batch.id)
                                when {
                                    existing == null ->
                                        if (dao.insertBatchIfAbsent(batch.copy(productId = holder.id)) != -1L) batchesImported++
                                    existing.productId == holder.id && batch.quantity > existing.quantity ->
                                        dao.setQuantity(batch.id, batch.quantity)
                                    else -> batchesSkipped++
                                }
                            }
                            productsMerged++
                        }
                    }
                } else {
                    if (dao.insertProductIfAbsent(incoming) != -1L) productsImported++
                    for (batch in stripped.batches.filter { it.productId == incoming.id }) {
                        if (dao.insertBatchIfAbsent(batch) != -1L) batchesImported++
                    }
                }
            }
        }

        // The shared sequence is central-owned: only a central imports it, so
        // clients keep a clean baseline and re-download it after re-pairing.
        var logImported = 0
        var logSkipped = 0
        if (isCentral()) {
            for (entry in stripped.log) {
                if (entry.operationId.isBlank() || entry.payload.isBlank() ||
                    dao.acceptedOperation(entry.operationId) != null
                ) { logSkipped++; continue }
                if (dao.importAccepted(SyncLogEntry(operationId = entry.operationId, payload = entry.payload)) != -1L) {
                    logImported++
                } else logSkipped++
            }
        }

        ImportSummary(productsImported, productsUpdated, productsMerged, productsKeptLocal,
            batchesImported, batchesSkipped, eventsImported, eventsOnlyLocal,
            membersImported, membersSkipped, logImported, logSkipped,
            clearedBarcodes, conflictsResolved)
    }

    /**
     * Adopt the identity the central assigned during (re-)pairing: reset the
     * sequence baseline, move pending changes to the new identity and make sure
     * a matching local member exists. A fresh client with no members yet is left
     * untouched so the PIN screen can create the member with its own PIN.
     */
    suspend fun adoptPairedIdentity(memberId: String, memberName: String, sessionName: String?) {
        val trimmed = memberName.trim()
        require(memberId.isNotBlank() && trimmed.isNotEmpty()) { "Identidad de usuario no válida" }
        db.withTransaction {
            dao.clearSyncLog()
            dao.clearSyncRejections()
            dao.clearSyncConflicts()
            val byId = dao.memberById(memberId)
            if (byId == null) {
                val byName = dao.memberByName(trimmed)
                when {
                    byName != null -> dao.reassignMemberId(byName.id, memberId)
                    sessionName == null && dao.memberRows().isEmpty() -> Unit
                    sessionName == null ->
                        error("Inicia sesión con tu usuario antes de re-vincular este móvil")
                    trimmed != sessionName ->
                        error("En el central hay que elegir el usuario de este móvil")
                    else -> dao.insertMemberIfAbsent(Member(memberId, trimmed, "", ""))
                }
            } else if (sessionName != null && byId.name != sessionName) {
                error("En el central hay que elegir el usuario de este móvil")
            }
            for (operation in dao.pendingSyncOperations()) {
                if (operation.actorId != memberId || operation.actorName != trimmed) {
                    dao.updatePendingActor(operation.id, memberId, trimmed)
                }
            }
        }
    }
}
