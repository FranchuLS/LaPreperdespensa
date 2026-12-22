package es.lapreperdespensa.ui.screens

import androidx.compose.ui.res.stringResource
import es.lapreperdespensa.R
import es.lapreperdespensa.i18n.userError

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import es.lapreperdespensa.data.Member
import es.lapreperdespensa.data.SessionStore
import es.lapreperdespensa.data.SyncSettings
import es.lapreperdespensa.ui.components.FieldShape
import es.lapreperdespensa.ui.components.LabelPill
import es.lapreperdespensa.ui.components.MainAction
import es.lapreperdespensa.ui.components.PantryPage
import es.lapreperdespensa.ui.components.SectionHeading
import es.lapreperdespensa.ui.components.SoftPanel
import es.lapreperdespensa.ui.theme.Muted
import kotlinx.coroutines.launch

@Composable
fun MembersScreen(session: SessionStore, settings: SyncSettings, members: List<Member>, isCentral: Boolean, onHome: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    PantryPage(stringResource(R.string.members_title), stringResource(R.string.members_subtitle), onHome) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionHeading(stringResource(R.string.members_section_title), stringResource(R.string.members_section_caption))
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabelPill(stringResource(R.string.members_count, members.size))
                    members.forEach { Text(stringResource(R.string.members_item_name, it.name), style = MaterialTheme.typography.titleMedium) }
                }
            }
            if (isCentral) SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.members_add_member), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.members_pin_note), style = MaterialTheme.typography.bodyMedium, color = Muted)
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.members_name_label)) },
                        shape = FieldShape, modifier = Modifier.fillMaxWidth())
                    MainAction(stringResource(R.string.members_add_member), enabled = name.trim().length >= 2, onClick = {
                        scope.launch {
                            try {
                                session.registerRemoteMember(name, settings)
                                name = ""; message = context.getString(R.string.members_created_message)
                            } catch (e: Exception) { message = context.userError(e, R.string.members_error_generic) }
                        }
                    })
                    if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
