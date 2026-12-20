package es.lapreperdespensa.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "members", indices = [Index(value = ["name"], unique = true)])
data class Member(
    @PrimaryKey val id: String,
    val name: String,
    val salt: String,
    val pinHash: String,
)

@Entity(tableName = "products", indices = [Index("barcode"), Index("name")])
data class Product(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val type: String,
    val reserve: Boolean,
    val barcode: String?,
    val deletedAt: Long? = null,
)

@Entity(tableName = "batches", indices = [Index("productId")])
data class Batch(
    @PrimaryKey val id: String,
    val productId: String,
    val quantity: Int,
    val expiresOn: String?,
)

@Entity(tableName = "events", indices = [Index("productId"), Index("occurredAt")])
data class InventoryEvent(
    @PrimaryKey val id: String,
    val productId: String,
    val batchId: String?,
    val actorId: String,
    val actorName: String,
    val action: String,
    val delta: Int,
    val occurredAt: Long,
    val snapshot: String,
)

// Pending local intent. This is not a network request until a central has been paired.
// In particular, it never contains Member.salt or Member.pinHash.
@Entity(tableName = "sync_outbox", indices = [Index("occurredAt")])
data class SyncOperation(
    @PrimaryKey val id: String,
    val protocolVersion: Int,
    val productId: String,
    val batchId: String?,
    val actorId: String,
    val actorName: String,
    val action: String,
    val delta: Int,
    val occurredAt: Long,
    val productName: String,
    val description: String,
    val type: String,
    val reserve: Boolean,
    val barcode: String?,
    val expiresOn: String?,
    val deletedAt: Long?,
)

// Only accepted operations appear in the shared sequence. Rejected operation IDs
// have a separate, durable receipt, so retries cannot change their outcome.
@Entity(tableName = "sync_log", indices = [Index(value = ["operationId"], unique = true)])
data class SyncLogEntry(
    @PrimaryKey(autoGenerate = true) val sequence: Long = 0,
    val operationId: String,
    val payload: String,
)

@Entity(tableName = "sync_rejections")
data class SyncRejection(
    @PrimaryKey val operationId: String,
    val payload: String,
    val reason: String,
)

/** Public device key is approved at the central; PIN and salt never leave their phone. */
@Entity(tableName = "authorized_devices", indices = [Index("memberId")])
data class AuthorizedDevice(
    @PrimaryKey val keyId: String,
    val publicKey: String,
    val memberId: String,
    val lastSeenAt: Long?,
    val revokedAt: Long?,
)

@Entity(tableName = "sync_conflicts")
data class SyncConflict(
    @PrimaryKey val operationId: String,
    val payload: String,
    val reason: String,
)

data class ProductWithQuantity(
    val id: String,
    val name: String,
    val description: String,
    val type: String,
    val reserve: Boolean,
    val barcode: String?,
    val deletedAt: Long?,
    val quantity: Int,
)

data class ExpiringBatch(
    val productId: String,
    val productName: String,
    val batchId: String,
    val quantity: Int,
    val expiresOn: String,
)

data class DeletedProduct(
    val id: String,
    val name: String,
    val description: String,
    val type: String,
    val barcode: String?,
    val deletedAt: Long,
    val deletedBy: String,
)

@Dao
interface InventoryDao {
    @Query("SELECT * FROM members ORDER BY name")
    fun members(): Flow<List<Member>>

    @Query("SELECT * FROM members ORDER BY name")
    suspend fun memberRows(): List<Member>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMemberIfAbsent(member: Member): Long

    @Query("UPDATE members SET id = :newId WHERE id = :oldId")
    suspend fun reassignMemberId(oldId: String, newId: String)

    @Query("SELECT * FROM members WHERE name = :name LIMIT 1")
    suspend fun memberByName(name: String): Member?

    @Query("SELECT * FROM members WHERE id = :id LIMIT 1")
    suspend fun memberById(id: String): Member?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMember(member: Member)

    @Query("""SELECT p.*, COALESCE((SELECT SUM(b.quantity) FROM batches b
        WHERE b.productId = p.id AND (b.expiresOn IS NULL OR b.expiresOn >= :today)), 0) AS quantity
        FROM products p WHERE p.deletedAt IS NULL AND
        (:query = '' OR p.name LIKE '%' || :query || '%' COLLATE NOCASE OR
         p.description LIKE '%' || :query || '%' COLLATE NOCASE OR p.barcode = :query)
        AND (:type = '' OR p.type = :type) AND (:reserve IS NULL OR p.reserve = :reserve)
        ORDER BY p.name COLLATE NOCASE LIMIT :limit OFFSET :offset""")
    fun products(query: String, type: String, reserve: Boolean?, today: String, limit: Int, offset: Int): Flow<List<ProductWithQuantity>>

    @Query("SELECT COUNT(*) FROM products WHERE deletedAt IS NULL AND (:type = '' OR type = :type) AND (:reserve IS NULL OR reserve = :reserve) AND (:query = '' OR name LIKE '%' || :query || '%' COLLATE NOCASE OR description LIKE '%' || :query || '%' COLLATE NOCASE OR barcode = :query)")
    fun productCount(query: String, type: String, reserve: Boolean?): Flow<Int>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun product(id: String): Product?

    @Query("SELECT * FROM products WHERE barcode = :barcode AND deletedAt IS NULL LIMIT 1")
    suspend fun activeByBarcode(barcode: String): Product?

    @Query("SELECT * FROM batches WHERE productId = :productId ORDER BY (expiresOn IS NULL), expiresOn, id")
    fun batches(productId: String): Flow<List<Batch>>

    @Query("SELECT * FROM batches WHERE productId = :productId AND quantity > 0 AND (expiresOn IS NULL OR expiresOn >= :today) ORDER BY (expiresOn IS NULL), expiresOn, id")
    suspend fun availableBatches(productId: String, today: String): List<Batch>

    @Query("SELECT * FROM batches WHERE id = :id LIMIT 1")
    suspend fun batch(id: String): Batch?

    @Query("SELECT * FROM batches WHERE productId = :productId")
    suspend fun batchRows(productId: String): List<Batch>

    @Query("SELECT COALESCE(SUM(quantity), 0) FROM batches WHERE productId = :productId")
    suspend fun totalQuantity(productId: String): Int

    @Query("SELECT * FROM events ORDER BY occurredAt, id")
    suspend fun allEvents(): List<InventoryEvent>

    @Query("SELECT * FROM sync_log ORDER BY sequence")
    suspend fun allAcceptedEntries(): List<SyncLogEntry>

    @Query("DELETE FROM sync_log")
    suspend fun clearSyncLog()

    @Query("DELETE FROM sync_rejections")
    suspend fun clearSyncRejections()

    @Query("DELETE FROM sync_conflicts")
    suspend fun clearSyncConflicts()

    @Query("UPDATE sync_outbox SET actorId = :actorId, actorName = :actorName WHERE id = :id")
    suspend fun updatePendingActor(id: String, actorId: String, actorName: String)

    @Insert suspend fun insertProduct(product: Product)
    @Insert suspend fun insertBatch(batch: Batch)
    @Query("UPDATE batches SET quantity = :quantity WHERE id = :id")
    suspend fun setQuantity(id: String, quantity: Int)
    @Query("UPDATE products SET deletedAt = :timestamp WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: String, timestamp: Long): Int
    @Insert suspend fun insertEvent(event: InventoryEvent)

    @Query("SELECT * FROM events WHERE id = :id LIMIT 1")
    suspend fun eventById(id: String): InventoryEvent?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSyncOperation(operation: SyncOperation)

    @Query("SELECT * FROM sync_outbox ORDER BY occurredAt, id")
    suspend fun pendingSyncOperations(): List<SyncOperation>

    @Query("SELECT * FROM sync_outbox ORDER BY occurredAt, id")
    fun pendingSyncOperationsFlow(): Flow<List<SyncOperation>>

    @Query("DELETE FROM sync_outbox WHERE id = :id")
    suspend fun removePending(id: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertConflict(conflict: SyncConflict)

    @Query("SELECT * FROM sync_conflicts ORDER BY operationId")
    fun conflicts(): Flow<List<SyncConflict>>

    @Query("SELECT * FROM products")
    suspend fun allProducts(): List<Product>

    @Query("SELECT * FROM batches")
    suspend fun allBatches(): List<Batch>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProductIfAbsent(product: Product): Long

    @Query("UPDATE products SET name = :name, description = :description, type = :type, reserve = :reserve, barcode = :barcode, deletedAt = :deletedAt WHERE id = :id")
    suspend fun updateProduct(id: String, name: String, description: String, type: String, reserve: Boolean, barcode: String?, deletedAt: Long?)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBatchIfAbsent(batch: Batch): Long

    @Query("UPDATE batches SET productId = :productId, quantity = :quantity, expiresOn = :expiresOn WHERE id = :id")
    suspend fun updateBatch(id: String, productId: String, quantity: Int, expiresOn: String?)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEventIfAbsent(event: InventoryEvent): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun importAccepted(entry: SyncLogEntry): Long

    @Query("SELECT * FROM sync_log WHERE operationId = :id LIMIT 1")
    suspend fun acceptedOperation(id: String): SyncLogEntry?

    @Query("SELECT * FROM sync_rejections WHERE operationId = :id LIMIT 1")
    suspend fun rejectedOperation(id: String): SyncRejection?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccepted(entry: SyncLogEntry): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRejected(entry: SyncRejection)

    @Query("SELECT * FROM sync_log WHERE sequence > :cursor ORDER BY sequence LIMIT :limit")
    suspend fun acceptedSince(cursor: Long, limit: Int): List<SyncLogEntry>

    @Query("SELECT * FROM authorized_devices WHERE keyId = :keyId LIMIT 1")
    suspend fun authorizedDevice(keyId: String): AuthorizedDevice?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAuthorizedDevice(device: AuthorizedDevice)

    @Query("UPDATE authorized_devices SET lastSeenAt = :at WHERE keyId = :keyId AND revokedAt IS NULL")
    suspend fun updateLastSeen(keyId: String, at: Long): Int

    @Query("UPDATE authorized_devices SET revokedAt = :at WHERE keyId = :keyId AND revokedAt IS NULL")
    suspend fun revokeDevice(keyId: String, at: Long): Int

    @Query("SELECT * FROM authorized_devices ORDER BY keyId")
    suspend fun authorizedDevices(): List<AuthorizedDevice>

    @Query("SELECT * FROM events WHERE occurredAt >= :since ORDER BY occurredAt DESC, id DESC LIMIT :limit OFFSET :offset")
    fun events(since: Long, limit: Int, offset: Int): Flow<List<InventoryEvent>>

    @Query("""SELECT p.id, p.name, p.description, p.type, p.barcode, p.deletedAt,
        e.actorName AS deletedBy FROM products p JOIN events e ON e.productId = p.id
        AND e.action = 'DELETE' WHERE p.deletedAt IS NOT NULL
        ORDER BY p.deletedAt DESC, p.id DESC LIMIT :limit OFFSET :offset""")
    fun deletedProducts(limit: Int, offset: Int): Flow<List<DeletedProduct>>

    @Query("SELECT COUNT(*) FROM products WHERE deletedAt IS NOT NULL")
    fun deletedCount(): Flow<Int>

    @Query("SELECT b.productId, p.name AS productName, b.id AS batchId, b.quantity, b.expiresOn FROM batches b JOIN products p ON p.id = b.productId WHERE p.deletedAt IS NULL AND b.quantity > 0 AND b.expiresOn BETWEEN :today AND :cutoff ORDER BY b.expiresOn, p.name")
    fun alerts(today: String, cutoff: String): Flow<List<ExpiringBatch>>

    @Query("SELECT b.productId, p.name AS productName, b.id AS batchId, b.quantity, b.expiresOn FROM batches b JOIN products p ON p.id = b.productId WHERE p.deletedAt IS NULL AND b.quantity > 0 AND b.expiresOn < :today ORDER BY b.expiresOn, b.id")
    suspend fun overdueBatches(today: String): List<ExpiringBatch>
}

@Database(
    entities = [Member::class, Product::class, Batch::class, InventoryEvent::class,
        SyncOperation::class, SyncLogEntry::class, SyncRejection::class, AuthorizedDevice::class,
        SyncConflict::class],
    version = 5,
    exportSchema = true,
)
abstract class InventoryDatabase : RoomDatabase() {
    abstract fun inventoryDao(): InventoryDao
}
