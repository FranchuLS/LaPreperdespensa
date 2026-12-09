package es.lapreperdespensa.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.lapreperdespensa.data.InventoryRepository
import es.lapreperdespensa.data.Member
import es.lapreperdespensa.data.SessionStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class SessionUiState(
    val ready: Boolean = false,
    val members: List<Member> = emptyList(),
    val actor: Member? = null,
)

class SessionViewModel(repository: InventoryRepository, session: SessionStore) : ViewModel() {
    val uiState: StateFlow<SessionUiState> =
        combine(repository.members(), session.activeName) { members, activeName ->
            SessionUiState(ready = true, members = members, actor = members.firstOrNull { it.name == activeName })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionUiState())
}
