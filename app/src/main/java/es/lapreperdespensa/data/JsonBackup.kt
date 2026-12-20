package es.lapreperdespensa.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Portable pantry export used to hand the data of a lost central to another
 * phone, or to leave the central role. It carries inventory, movements and
 * member identities: never PINs, salts or device keys.
 */
data class ExportBundle(
    val exportedAt: Long,
    val members: List<Member>,
    val products: List<Product>,
    val batches: List<Batch>,
    val events: List<InventoryEvent>,
    val log: List<SyncLogEntry>,
)

enum class ConflictKind { SAME_ID, BARCODE }

enum class ConflictResolution { LOCAL, JSON, MERGE }

/** A product whose data differs between the file and this phone. */
data class ProductConflict(
    val kind: ConflictKind,
    val incoming: Product,
    val local: Product,
    val localQuantity: Int,
    val incomingQuantity: Int,
    val metadataDiffers: Boolean,
    val stockDiffers: Boolean,
)

data class ImportSummary(
    val productsImported: Int,
    val productsUpdated: Int,
    val productsMerged: Int,
    val productsKeptLocal: Int,
    val batchesImported: Int,
    val batchesSkipped: Int,
    val eventsImported: Int,
    val eventsOnlyLocal: Int,
    val membersImported: Int,
    val membersSkipped: Int,
    val logImported: Int,
    val logSkipped: Int,
    val clearedBarcodes: Int,
    val conflictsResolved: Int,
)

object JsonBackup {
    const val FORMAT = "preper-export"
    const val VERSION = 1
    const val MAX_TEXT_BYTES = 64 * 1024 * 1024
    private const val MAX_ITEMS = 500_000

    fun toJson(bundle: ExportBundle): String = JSONObject().apply {
        put("format", FORMAT)
        put("version", VERSION)
        put("exportedAt", bundle.exportedAt)
        put("members", JSONArray().apply {
            bundle.members.forEach { put(JSONObject().put("id", it.id).put("name", it.name)) }
        })
        put("products", JSONArray().apply {
            bundle.products.forEach {
                put(JSONObject().put("id", it.id).put("name", it.name)
                    .put("description", it.description).put("type", it.type)
                    .put("reserve", it.reserve).put("barcode", it.barcode)
                    .put("deletedAt", it.deletedAt))
            }
        })
        put("batches", JSONArray().apply {
            bundle.batches.forEach {
                put(JSONObject().put("id", it.id).put("productId", it.productId)
                    .put("quantity", it.quantity).put("expiresOn", it.expiresOn))
            }
        })
        put("events", JSONArray().apply {
            bundle.events.forEach {
                put(JSONObject().put("id", it.id).put("productId", it.productId)
                    .put("batchId", it.batchId).put("actorId", it.actorId)
                    .put("actorName", it.actorName).put("action", it.action)
                    .put("delta", it.delta).put("occurredAt", it.occurredAt)
                    .put("snapshot", it.snapshot))
            }
        })
        put("log", JSONArray().apply {
            bundle.log.forEach {
                put(JSONObject().put("operationId", it.operationId).put("payload", it.payload))
            }
        })
    }.toString()

    fun parse(text: String): ExportBundle {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_TEXT_BYTES) { "El archivo es demasiado grande" }
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) { throw IllegalArgumentException("El archivo no es un JSON válido") }
        require(root.optString("format") == FORMAT) { "No es un archivo de despensa de esta app" }
        require(root.optInt("version", -1) == VERSION) {
            "Versión de archivo no admitida; exporta de nuevo desde el central"
        }
        return ExportBundle(
            exportedAt = root.optLong("exportedAt", 0),
            members = root.objects("members").map { item ->
                Member(item.reqString("id"), item.reqString("name"), "", "")
            },
            products = root.objects("products").map { item ->
                Product(item.reqString("id"), item.reqString("name"),
                    item.optString("description"), item.optString("type"),
                    item.optBoolean("reserve"), item.optNullableString("barcode"),
                    item.optNullableLong("deletedAt"))
            },
            batches = root.objects("batches").map { item ->
                Batch(item.reqString("id"), item.reqString("productId"),
                    item.getInt("quantity"), item.optNullableString("expiresOn"))
            },
            events = root.objects("events").map { item ->
                InventoryEvent(item.reqString("id"), item.reqString("productId"),
                    item.optNullableString("batchId"), item.reqString("actorId"),
                    item.reqString("actorName"), item.reqString("action"),
                    item.getInt("delta"), item.getLong("occurredAt"),
                    item.optString("snapshot"))
            },
            log = root.objects("log").map { item ->
                SyncLogEntry(operationId = item.reqString("operationId"),
                    payload = item.reqString("payload"))
            },
        ).also { bundle ->
            require(bundle.products.size <= MAX_ITEMS && bundle.batches.size <= MAX_ITEMS &&
                bundle.events.size <= MAX_ITEMS && bundle.log.size <= MAX_ITEMS
            ) { "El archivo contiene demasiados registros" }
            val productIds = bundle.products.map { it.id }.toSet()
            require(bundle.batches.all { it.productId in productIds && it.quantity >= 0 }) {
                "El archivo tiene lotes sin producto válido"
            }
        }
    }

    private fun JSONObject.objects(key: String): List<JSONObject> {
        val value = opt(key) ?: return emptyList()
        require(value is JSONArray) { "Campo $key inválido" }
        require(value.length() <= MAX_ITEMS) { "El archivo contiene demasiados registros" }
        return (0 until value.length()).map { index ->
            val item = value.opt(index)
            require(item is JSONObject) { "Campo $key inválido" }
            item
        }
    }

    private fun JSONObject.reqString(key: String): String {
        require(!isNull(key)) { "Falta el campo $key" }
        val value = getString(key)
        require(value.isNotBlank() && value.length <= 4096) { "Campo $key inválido" }
        return value
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key)) null else getString(key).takeIf { it.isNotBlank() }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (isNull(key)) null else getLong(key)
}
