package com.finora.app.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finora.app.data.ApiResult
import com.finora.app.data.FinoraRepository
import com.finora.app.ui.auth.NoticeCard
import com.finora.app.ui.auth.PASSWORD_HINT
import com.finora.app.ui.auth.passwordProblem
import com.finora.app.ui.components.ErrorText
import com.finora.app.ui.components.FinoraTextField
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.components.SecondaryButton
import com.finora.app.ui.theme.Finora
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChangePasswordUiState(
    val current: String = "",
    val password: String = "",
    val confirm: String = "",
    val username: String = "",
    val email: String = "",
    val busy: Boolean = false,
    val done: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ChangePasswordViewModel @Inject constructor(private val repository: FinoraRepository) : ViewModel() {

    private val _state = MutableStateFlow(ChangePasswordUiState())
    val state: StateFlow<ChangePasswordUiState> = _state

    init {
        viewModelScope.launch {
            val user = (repository.me() as? ApiResult.Ok)?.value ?: return@launch
            _state.update { it.copy(username = user.username, email = user.email.orEmpty()) }
        }
    }

    fun update(change: ChangePasswordUiState.() -> ChangePasswordUiState) = _state.update { it.change().copy(error = null) }

    fun submit() {
        val s = _state.value
        val problem = when {
            s.current.isEmpty() -> "Enter your current password."
            s.password != s.confirm -> "The two new passwords don't match."
            s.password == s.current -> "The new password must be different from the current one."
            else -> passwordProblem(s.password, s.username, s.email)
        }
        if (problem != null) {
            _state.update { it.copy(error = problem) }
            return
        }
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = repository.changePassword(s.current, s.password)) {
                is ApiResult.Ok -> _state.update { it.copy(busy = false, done = true, current = "", password = "", confirm = "") }
                is ApiResult.Failed -> _state.update { it.copy(busy = false, error = result.message) }
            }
        }
    }
}

@Composable
fun ChangePasswordScreen(onBack: () -> Unit, viewModel: ChangePasswordViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader("Change password", subtitle = "Other devices will be signed out", onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            if (s.done) {
                NoticeCard("Password changed. You stay signed in here; every other device has been signed out.")
            } else {
                FinoraTextField(s.current, { v -> viewModel.update { copy(current = v) } }, "Current password", password = true)
                FinoraTextField(s.password, { v -> viewModel.update { copy(password = v) } }, "New password", password = true, supporting = PASSWORD_HINT)
                FinoraTextField(s.confirm, { v -> viewModel.update { copy(confirm = v) } }, "Confirm new password", password = true)
                Text(
                    "Don't use your username, your email or a common password.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Finora.Muted,
                )
                ErrorText(s.error)
            }
        }
        Column(Modifier.navigationBarsPadding().padding(20.dp)) {
            if (s.done) {
                SecondaryButton("Done", Modifier.fillMaxWidth(), onClick = onBack)
            } else {
                PrimaryButton("Change password", Modifier.fillMaxWidth(), loading = s.busy, onClick = viewModel::submit)
            }
        }
    }
}
