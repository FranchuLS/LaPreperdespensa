package es.lapreperdespensa.i18n

import android.content.Context
import es.lapreperdespensa.R

/**
 * Legacy exception and conflict reasons are protocol/history data. Keep their original
 * bytes for audit and compatibility; translate only when displaying them.
 */
fun Context.userError(error: Throwable, fallback: Int): String =
    userReason(error.message, fallback)

fun Context.userReason(reason: String?, fallback: Int = R.string.error_unknown): String {
    val resource = when (reason) {
        "El archivo es demasiado grande" -> R.string.error_file_too_large
        "El archivo no es un JSON válido" -> R.string.error_invalid_json
        "No es un archivo de despensa de esta app" -> R.string.error_wrong_file
        "Versión de archivo no admitida; exporta de nuevo desde el central" -> R.string.error_file_version
        "El archivo contiene demasiados registros" -> R.string.error_too_many_records
        "El archivo tiene lotes sin producto válido" -> R.string.error_orphan_batches
        "Este código ya pertenece a un producto; añádelo como lote." -> R.string.error_code_as_batch
        "Este código ya pertenece a otro producto" -> R.string.error_duplicate_code
        "El lote ha alcanzado la cantidad máxima" -> R.string.error_batch_full
        "El nombre no puede estar vacío" -> R.string.error_empty_name
        "El inventario cambió durante la sincronización; vuelve a intentarlo" -> R.string.error_inventory_changed
        "Instantánea inválida del central" -> R.string.error_invalid_snapshot
        "Historial compartido no coincide" -> R.string.error_history_mismatch
        "Hay productos locales antiguos que requieren revisión; no se sobrescriben" -> R.string.error_old_products
        "Identidad de usuario no válida" -> R.string.error_invalid_identity
        "Inicia sesión con tu usuario antes de re-vincular este móvil" -> R.string.error_login_first
        "En el central hay que elegir el usuario de este móvil" -> R.string.error_choose_member
        "Este móvil no está vinculado como cliente" -> R.string.error_not_client
        "Puerto fuera de rango (1024–65535)" -> R.string.error_port_range
        "El cursor no puede retroceder" -> R.string.error_cursor
        "El central no ha aprobado este móvil" -> R.string.error_not_approved
        "El central rechazó la conexión" -> R.string.error_central_rejected
        "Este móvil no está autorizado para este usuario" -> R.string.error_not_authorized
        "Respuesta inesperada del central" -> R.string.error_unexpected_response
        "Secuencia no creciente" -> R.string.error_invalid_sequence
        "La Wi-Fi no tiene dirección IPv4 privada" -> R.string.error_no_private_wifi
        "La dirección debe ser de la red doméstica" -> R.string.error_private_address
        "El QR de emparejamiento ha caducado" -> R.string.error_expired_qr
        "QR demasiado largo" -> R.string.error_qr_too_long
        "QR no reconocido" -> R.string.error_unknown_qr
        "Versión de emparejamiento no admitida" -> R.string.error_pair_version
        "Ya existe ese miembro" -> R.string.error_duplicate_member
        "Operación demasiado grande" -> R.string.error_operation_too_large
        "Versión no admitida" -> R.string.error_operation_version
        "Operación mal formada" -> R.string.error_malformed_operation
        "El certificado del central no coincide" -> R.string.error_certificate_mismatch
        "Usuario no autorizado" -> R.string.error_unknown_user
        "Autor no autorizado" -> R.string.error_unauthorized_actor
        "ID reutilizado con otro contenido" -> R.string.error_reused_id
        "ID ya existe en historial local" -> R.string.error_existing_event
        "Campos o versión no admitidos" -> R.string.error_fields_version
        "Fecha no válida" -> R.string.error_invalid_date
        "Producto o código duplicado" -> R.string.error_duplicate_product
        "Producto o lote no disponible" -> R.string.error_product_batch_missing
        "Lote incompatible o cantidad excesiva" -> R.string.error_incompatible_batch
        "Stock insuficiente o lote no prioritario" -> R.string.error_insufficient_stock
        "Producto modificado o eliminado" -> R.string.error_product_changed
        "Producto ya eliminado" -> R.string.error_already_deleted
        "Producto no disponible para edición" -> R.string.error_product_not_editable
        "Acción no admitida" -> R.string.error_unsupported_action
        else -> null
    }
    if (resource != null) return getString(resource)
    if (reason?.startsWith("Campo ") == true && reason.endsWith(" inválido")) {
        return getString(R.string.error_invalid_field, reason.removePrefix("Campo ").removeSuffix(" inválido"))
    }
    if (reason?.startsWith("Falta el campo ") == true) {
        return getString(R.string.error_missing_field, reason.removePrefix("Falta el campo "))
    }
    return getString(fallback)
}
