package com.finora.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finora.app.data.ApiResult
import com.finora.app.data.FinoraRepository
import com.finora.app.data.session.SessionStore
import com.finora.app.ui.components.ErrorText
import com.finora.app.ui.components.FinoraTextField
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.theme.Finora
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ForgotUiState(
    val codeSent: Boolean = false,
    val identifier: String = "",
    val sentMessage: String? = null,
    val code: String = "",
    val password: String = "",
    val confirm: String = "",
    /** Seconds until "Resend code" is enabled again. */
    val resendIn: Int = 0,
    val busy: Boolean = false,
    val done: Boolean = false,
    val error: String? = null,
)

private const val RESEND_SECONDS = 60

@HiltViewModel
class ForgotPasswordViewModel @Inject constructor(
    private val repository: FinoraRepository,
    private val session: SessionStore,
) : ViewModel() {

    private val _state = MutableStateFlow(ForgotUiState())
    val state: StateFlow<ForgotUiState> = _state
    private var countdown: Job? = null

    fun update(change: ForgotUiState.() -> ForgotUiState) = _state.update { it.change().copy(error = null) }

    fun back() = _state.update { it.copy(codeSent = false, code = "", password = "", confirm = "", error = null) }

    /** Step 1, and "Resend code" on step 2. */
    fun sendCode() {
        val s = _state.value
        if (s.identifier.isBlank()) {
            _state.update { it.copy(error = "Enter your username or email.") }
            return
        }
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = repository.forgotPassword(s.identifier)) {
                is ApiResult.Ok -> {
                    _state.update { it.copy(busy = false, codeSent = true, sentMessage = result.value) }
                    startCountdown(RESEND_SECONDS)
                }
                is ApiResult.Failed -> {
                    _state.update { it.copy(busy = false, error = result.message) }
                    result.retryAfter?.let(::startCountdown)
                }
            }
        }
    }

    /** Step 2. */
    fun reset() {
        val s = _state.value
        val problem = when {
            !Regex("\\d{6}").matches(s.code) -> "Enter the 6-digit code."
            s.password != s.confirm -> "The two passwords don't match."
            else -> passwordProblem(s.password, s.identifier.takeUnless(::isEmail).orEmpty(), s.identifier.takeIf(::isEmail).orEmpty())
        }
        if (problem != null) {
            _state.update { it.copy(error = problem) }
            return
        }
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = repository.resetPassword(s.identifier, s.code, s.password)) {
                is ApiResult.Ok -> {
                    session.setNotice("Password changed, please sign in.")
                    _state.update { it.copy(busy = false, done = true) }
                }
                is ApiResult.Failed -> {
                    _state.update { it.copy(busy = false, error = result.message) }
                    result.retryAfter?.let(::startCountdown)
                }
            }
        }
    }

    private fun startCountdown(seconds: Int) {
        countdown?.cancel()
        countdown = viewModelScope.launch {
            for (left in seconds downTo 0) {
                _state.update { it.copy(resendIn = left) }
                if (left > 0) delay(1000)
            }
        }
    }
}

@Composable
fun ForgotPasswordScreen(onBack: () -> Unit, onDone: () -> Unit, viewModel: ForgotPasswordViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.done) { if (s.done) onDone() }
    BackHandler(enabled = s.codeSent) { viewModel.back() }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader(
            title = if (s.codeSent) "Enter the code" else "Forgot password",
            subtitle = if (s.codeSent) "Step 2 of 2" else "Step 1 of 2",
            onBack = { if (s.codeSent) viewModel.back() else onBack() },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            if (!s.codeSent) {
                Text(
                    "Enter your username or the email on your account. We'll send a 6-digit code to your registered email.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Finora.Muted,
                )
                FinoraTextField(s.identifier, { v -> viewModel.update { copy(identifier = v) } }, "Username or email", keyboardType = KeyboardType.Email)
            } else {
                s.sentMessage?.let { NoticeCard(it) }
                FinoraTextField(
                    s.code, { v -> viewModel.update { copy(code = v.filter(Char::isDigit).take(6)) } }, "6-digit code",
                    keyboardType = KeyboardType.NumberPassword,
                )
                FinoraTextField(s.password, { v -> viewModel.update { copy(password = v) } }, "New password", password = true, supporting = PASSWORD_HINT)
                FinoraTextField(s.confirm, { v -> viewModel.update { copy(confirm = v) } }, "Confirm new password", password = true)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TextButton(onClick = viewModel::sendCode, enabled = s.resendIn == 0 && !s.busy) {
                        Text(
                            if (s.resendIn > 0) "Resend code in ${s.resendIn}s" else "Resend code",
                            color = if (s.resendIn == 0) Finora.Accent else Finora.Muted,
                        )
                    }
                }
            }
            ErrorText(s.error)
        }
        Column(Modifier.navigationBarsPadding().padding(20.dp)) {
            PrimaryButton(
                when {
                    s.codeSent -> "Change password"
                    s.resendIn > 0 -> "Send code in ${s.resendIn}s"
                    else -> "Send code"
                },
                Modifier.fillMaxWidth(),
                enabled = s.codeSent || s.resendIn == 0,
                loading = s.busy,
            ) { if (s.codeSent) viewModel.reset() else viewModel.sendCode() }
        }
    }
}
