package es.lapreperdespensa.ui.screens

import androidx.compose.ui.res.stringResource
import es.lapreperdespensa.R
import es.lapreperdespensa.i18n.userError

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import es.lapreperdespensa.data.Member
import es.lapreperdespensa.data.SessionStore
import es.lapreperdespensa.ui.components.FieldShape
import es.lapreperdespensa.ui.components.LabelPill
import es.lapreperdespensa.ui.components.MainAction
import es.lapreperdespensa.ui.components.SoftPanel
import es.lapreperdespensa.ui.theme.Cream
import es.lapreperdespensa.ui.theme.Forest
import es.lapreperdespensa.ui.theme.Muted
import es.lapreperdespensa.ui.theme.Paper
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(session: SessionStore, members: List<Member>) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().background(Cream).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.height(40.dp))
        Box(Modifier.size(58.dp).background(Forest, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Inventory2, contentDescription = null, tint = Paper, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(25.dp))
        LabelPill(stringResource(R.string.auth_welcome_pill))
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.auth_headline), style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(9.dp))
        Text(
            if (members.isEmpty()) stringResource(R.string.auth_intro_first)
            else stringResource(R.string.auth_intro_login),
            style = MaterialTheme.typography.bodyLarge, color = Muted,
        )
        Spacer(Modifier.height(30.dp))
        SoftPanel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(if (members.isEmpty()) stringResource(R.string.auth_form_create_title) else stringResource(R.string.auth_form_login_title), style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    name, { name = it }, label = { Text(stringResource(R.string.auth_name_label)) }, singleLine = true,
                    shape = FieldShape, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text(stringResource(R.string.auth_pin_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth(),
                )
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                MainAction(if (members.isEmpty()) stringResource(R.string.auth_action_create) else stringResource(R.string.auth_action_login), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            if (members.isEmpty()) session.register(name, pin)
                            else if (session.login(name, pin) == null) error = context.getString(R.string.auth_error_credentials)
                        } catch (e: Exception) { error = context.userError(e, R.string.auth_error_generic) }
                        finally { busy = false; pin = "" }
                    }
                }, enabled = !busy && name.trim().length >= 2 && pin.length in 4..8)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.auth_pin_hint),
            style = MaterialTheme.typography.bodyMedium, color = Muted,
        )
        Spacer(Modifier.height(40.dp))
    }
}
