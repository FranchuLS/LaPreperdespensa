package es.lapreperdespensa.ui.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import es.lapreperdespensa.R

/** Storage and synchronization retain their original category identifiers. */
@Composable
fun productTypeLabel(type: String): String {
    val context = LocalContext.current
    return context.productTypeLabel(type)
}

fun Context.productTypeLabel(type: String): String = when (type) {
    "Alimentación" -> getString(R.string.type_food)
    "Limpieza" -> getString(R.string.type_cleaning)
    "Herramienta" -> getString(R.string.type_tools)
    "Baterías" -> getString(R.string.type_batteries)
    "Otros" -> getString(R.string.type_other)
    else -> type // An imported or user-supplied category is data, not a UI label.
}
