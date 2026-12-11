package es.lapreperdespensa.data

import org.json.JSONArray
import org.json.JSONException

/** Positional v1 payload, persisted verbatim for retry and operation-ID collision checks. */
object SyncOperationCodec {
    const val VERSION = 1
    const val MAX_BYTES = 16_384

    fun encode(op: SyncOperation): String = JSONArray().apply {
        put(op.protocolVersion)
        put(op.id)
        put(op.productId)
        put(op.batchId)
        put(op.actorId)
        put(op.actorName)
        put(op.action)
        put(op.delta)
        put(op.occurredAt)
        put(op.productName)
        put(op.description)
        put(op.type)
        put(op.reserve)
        put(op.barcode)
        put(op.expiresOn)
        put(op.deletedAt)
    }.toString()

    fun decode(payload: String): SyncOperation {
        require(payload.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "Operación demasiado grande" }
        try {
            val fields = JSONArray(payload)
            require(fields.length() == 16 && fields.getInt(0) == VERSION) { "Versión no admitida" }
            return SyncOperation(
                protocolVersion = fields.getInt(0),
                id = fields.getString(1),
                productId = fields.getString(2),
                batchId = fields.optionalString(3),
                actorId = fields.getString(4),
                actorName = fields.getString(5),
                action = fields.getString(6),
                delta = fields.getInt(7),
                occurredAt = fields.getLong(8),
                productName = fields.getString(9),
                description = fields.getString(10),
                type = fields.getString(11),
                reserve = fields.getBoolean(12),
                barcode = fields.optionalString(13),
                expiresOn = fields.optionalString(14),
                deletedAt = if (fields.isNull(15)) null else fields.getLong(15),
            )
        } catch (e: JSONException) {
            throw IllegalArgumentException("Operación mal formada", e)
        }
    }

    private fun JSONArray.optionalString(index: Int): String? =
        if (isNull(index)) null else getString(index)
}
