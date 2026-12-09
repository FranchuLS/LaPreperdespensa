package es.lapreperdespensa.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import es.lapreperdespensa.ui.components.FieldShape
import es.lapreperdespensa.ui.components.LabelPill
import es.lapreperdespensa.ui.components.MainAction
import es.lapreperdespensa.ui.components.PantryPage
import es.lapreperdespensa.ui.components.SectionHeading
import es.lapreperdespensa.ui.components.SoftPanel
import es.lapreperdespensa.ui.theme.Muted
import kotlinx.coroutines.launch

@Composable
fun MembersScreen(session: SessionStore, members: List<Member>, onHome: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    PantryPage("Miembros", "HOGAR / PERSONAS", onHome) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionHeading("El equipo de casa", "Cada movimiento queda asociado a una persona.")
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabelPill("${members.size} MIEMBROS")
                    members.forEach { Text("•  ${it.name}", style = MaterialTheme.typography.titleMedium) }
                }
            }
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Añadir miembro", style = MaterialTheme.typography.titleLarge)
                    Text("El PIN se guarda solo en este móvil.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    OutlinedTextField(name, { name = it }, label = { Text("Nombre") },
                        shape = FieldShape, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) },
                        label = { Text("PIN de 4–8 cifras") },
                        visualTransformation = PasswordVisualTransformation(), shape = FieldShape,
                        modifier = Modifier.fillMaxWidth())
                    MainAction("Añadir miembro", enabled = name.trim().length >= 2 && pin.length in 4..8, onClick = {
                        scope.launch {
                            try {
                                session.register(name, pin, loginAfter = false)
                                name = ""; pin = ""; message = "Miembro creado"
                            } catch (e: Exception) { message = e.message ?: "No se pudo crear" }
                        }
                    })
                    if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
