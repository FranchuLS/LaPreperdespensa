package es.lapreperdespensa.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import es.lapreperdespensa.data.Member
import es.lapreperdespensa.data.SessionStore
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(session: SessionStore, members: List<Member>) {
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("La preperdespensa", style = MaterialTheme.typography.headlineMedium)
        Text(if (members.isEmpty()) "Crea el primer miembro de este móvil" else "Accede con tu nombre y PIN")
        OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text("PIN (4-8 cifras)") },
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true, modifier = Modifier.fillMaxWidth())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Button(enabled = !busy && name.trim().length >= 2 && pin.length in 4..8, onClick = {
            busy = true
            scope.launch {
                try {
                    if (members.isEmpty()) session.register(name, pin)
                    else if (session.login(name, pin) == null) error = "Nombre o PIN incorrecto"
                } catch (e: Exception) { error = e.message ?: "No se pudo acceder" }
                finally { busy = false; pin = "" }
            }
        }) { Text(if (members.isEmpty()) "Crear miembro" else "Entrar") }
        Text("Fase local: el PIN identifica a la persona en este dispositivo; todavía no valida contra el servidor.")
    }
}
