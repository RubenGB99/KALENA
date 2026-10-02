package com.rubengb.kalena.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.data.session.StoredSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val lanUrl: String = "",
    val wanUrl: String = "",
    val username: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    /** Non-null when only the password is needed again (expired token). */
    val expiredSession: StoredSession? = null,
) {
    val canSubmit: Boolean get() = !loading
}

class LoginViewModel(private val session: SessionManager, expired: StoredSession?) : ViewModel() {

    private val _state = MutableStateFlow(
        LoginUiState(
            lanUrl = expired?.lanUrl.orEmpty(),
            wanUrl = expired?.wanUrl.orEmpty(),
            username = expired?.userName.orEmpty(),
            expiredSession = expired,
        )
    )
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    fun onLan(v: String) = _state.update { it.copy(lanUrl = v, error = null) }
    fun onWan(v: String) = _state.update { it.copy(wanUrl = v, error = null) }
    fun onUser(v: String) = _state.update { it.copy(username = v, error = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, error = null) }

    /** Jellyfin allows users without password, so an empty password is valid. */
    fun submit(onWarning: (String) -> Unit) {
        val s = _state.value
        if (s.loading) return
        if (s.expiredSession == null && s.lanUrl.isBlank() && s.wanUrl.isBlank()) {
            _state.update { it.copy(error = "Introduce al menos una dirección del servidor.") }
            return
        }
        if (s.expiredSession == null && s.username.isBlank()) {
            _state.update { it.copy(error = "Introduce tu usuario de Jellyfin.") }
            return
        }
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = if (s.expiredSession != null) session.reauthenticate(s.password)
            else session.login(s.lanUrl, s.wanUrl, s.username, s.password)
            when (result) {
                is Outcome.Success -> {
                    _state.update { it.copy(loading = false, password = "") }
                    result.value.warning?.let(onWarning)
                }
                is Outcome.Failure -> _state.update { it.copy(loading = false, error = result.error.message) }
            }
        }
    }

    fun useAnotherAccount() {
        viewModelScope.launch { session.forget() }
    }

    override fun onCleared() {
        // Never keep the password in memory longer than needed.
        _state.update { it.copy(password = "") }
    }
}
