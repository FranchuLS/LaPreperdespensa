package es.lapreperdespensa.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(name: String, onNavigate: (String) -> Unit, onLogout: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("La preperdespensa", style = MaterialTheme.typography.headlineMedium)
        Text("Hola, $name · Inventario de casa")
        listOf(
            "add" to "Añadir un producto nuevo",
            "subtract" to "Restar una unidad",
            "search" to "Buscar un producto",
            "browse" to "Revisar el inventario",
            "delete" to "Ver y eliminar un producto",
            "history" to "Historial de cambios",
            "members" to "Miembros de casa",
        ).forEach { (route, label) ->
            Button(onClick = { onNavigate(route) }, modifier = Modifier.fillMaxWidth()) { Text(label) }
        }
        OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text("Cerrar sesión") }
    }
}
