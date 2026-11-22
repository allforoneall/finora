package com.finora.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.ApiResult
import com.finora.app.data.FinoraRepository
import com.finora.app.data.session.SessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val name: String = "",
    val username: String = "",
    val email: String = "",
    /** The 10 national digits; "+91" is shown as a fixed prefix. */
    val phone: String = "",
    val password: String = "",
    val busy: Boolean = false,
    val error: String? = null,
)

private val USERNAME = Regex("[A-Za-z0-9._-]{3,50}")

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val repository: FinoraRepository,
    private val session: SessionStore,
) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state

    /** Why the user landed on sign-in, e.g. after a password reset or a revoked session. */
    val notice: StateFlow<String?> = session.notice

    fun update(change: AuthUiState.() -> AuthUiState) = _state.update { it.change().copy(error = null) }

    /** Navigation to Home happens when the session token appears. */
    fun submit(signUp: Boolean) {
        val s = _state.value
        val problem = if (signUp) {
            when {
                s.name.isBlank() -> "Enter your name."
                !USERNAME.matches(s.username.trim()) -> "Username must be 3 to 50 letters, digits, dots, dashes or underscores."
                !isEmail(s.email) -> "Enter a valid email address."
                !isIndianMobile(s.phone) -> "Enter a 10-digit Indian mobile number starting with 6, 7, 8 or 9."
                else -> passwordProblem(s.password, s.username, s.email)
            }
        } else {
            // Older accounts may predate the password rules, so sign-in only checks that something was typed.
            when {
                s.username.isBlank() -> "Enter your username or email."
                s.password.isEmpty() -> "Enter your password."
                else -> null
            }
        }
        if (problem != null) {
            _state.update { it.copy(error = problem) }
            return
        }
        session.setNotice(null)
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val result = if (signUp) {
                repository.register(s.username, s.password, s.name, s.email, s.phone)
            } else {
                repository.login(s.username, s.password)
            }
            _state.update {
                it.copy(busy = false, error = (result as? ApiResult.Failed)?.message, password = if (result is ApiResult.Ok) "" else it.password)
            }
        }
    }
}
