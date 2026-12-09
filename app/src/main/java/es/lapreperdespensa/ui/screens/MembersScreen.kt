package es.lapreperdespensa.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import es.lapreperdespensa.data.Member
import es.lapreperdespensa.data.SessionStore
import kotlinx.coroutines.launch

@Composable
fun MembersScreen(session: SessionStore, members: List<Member>, onHome: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Miembros", style = MaterialTheme.typography.headlineSmall)
        members.forEach { Text("• ${it.name}") }
        Text("Añadir miembro local (el PIN no se comparte con otros móviles)")
        OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text("PIN de 4–8 cifras") },
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Button(enabled = name.trim().length >= 2 && pin.length in 4..8, onClick = {
            scope.launch {
                try {
                    session.register(name, pin, loginAfter = false)
                    name = ""; pin = ""; message = "Miembro creado"
                } catch (e: Exception) { message = e.message ?: "No se pudo crear" }
            }
        }) { Text("Añadir miembro") }
        Text(message)
        OutlinedButton(onClick = onHome) { Text("Volver al menú") }
    }
}
