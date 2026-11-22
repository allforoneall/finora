package com.finora.app.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.ApiResult
import com.finora.app.data.DataEvents
import com.finora.app.data.FinoraRepository
import com.finora.app.data.Remote
import com.finora.app.data.api.ConsentView
import com.finora.app.data.api.KycRequest
import com.finora.app.data.api.UserView
import com.finora.app.data.session.SessionStore
import com.finora.app.data.toRemote
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccountUiState(
    val user: Remote<UserView> = Remote.Loading,
    val consents: List<ConsentView> = emptyList(),
    val hideAmounts: Boolean = false,
    val themeMode: String = "SYSTEM",
    val accent: String = "GREEN",
    val busy: Boolean = false,
    val error: String? = null,
    val emailVerify: EmailVerify = EmailVerify(),
)

/** Optional email check: send a code, then type it in. */
data class EmailVerify(
    val codeSent: Boolean = false,
    val message: String? = null,
    val code: String = "",
    val busy: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class AccountViewModel @Inject constructor(
    private val repository: FinoraRepository,
    private val session: SessionStore,
    events: DataEvents,
) : ViewModel() {

    private val inner = MutableStateFlow(AccountUiState())

    val state: StateFlow<AccountUiState> = combine(inner, session.hideAmounts, session.themeMode, session.accent) { s, hide, mode, accent ->
        s.copy(hideAmounts = hide, themeMode = mode, accent = accent)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AccountUiState())

    init {
        viewModelScope.launch {
            combine(session.token, events.version) { token, _ -> token }
                .filterNotNull()
                .collect {
                    inner.update { s -> s.copy(user = Remote.Loading, consents = emptyList(), busy = false, error = null, emailVerify = EmailVerify()) }
                    load()
                }
        }
    }

    private suspend fun load() {
        val user = repository.me().toRemote()
        val consents = (repository.consents() as? ApiResult.Ok)?.value.orEmpty()
        inner.update { it.copy(user = user, consents = consents) }
    }

    fun retry() = viewModelScope.launch { load() }

    fun setConsent(purpose: String, granted: Boolean) = viewModelScope.launch {
        inner.update { it.copy(error = null) }
        when (val result = repository.setConsent(purpose, granted)) {
            is ApiResult.Ok -> inner.update { s ->
                s.copy(consents = s.consents.map { if (it.purpose == purpose) result.value else it })
            }
            is ApiResult.Failed -> inner.update { it.copy(error = result.message) }
        }
    }

    private fun verify(change: EmailVerify.() -> EmailVerify) = inner.update { it.copy(emailVerify = it.emailVerify.change()) }

    fun sendEmailCode() = viewModelScope.launch {
        verify { copy(busy = true, error = null) }
        when (val result = repository.sendEmailCode()) {
            is ApiResult.Ok -> verify { copy(busy = false, codeSent = true, message = result.value, code = "") }
            is ApiResult.Failed -> verify { copy(busy = false, error = result.message) }
        }
    }

    fun setEmailCode(code: String) = verify { copy(code = code.filter(Char::isDigit).take(6), error = null) }

    fun confirmEmail() {
        val code = inner.value.emailVerify.code
        if (code.length != 6) {
            verify { copy(error = "Enter the 6-digit code.") }
            return
        }
        viewModelScope.launch {
            verify { copy(busy = true, error = null) }
            when (val result = repository.confirmEmail(code)) {
                is ApiResult.Ok -> inner.update { it.copy(user = Remote.Ready(result.value), emailVerify = EmailVerify()) }
                is ApiResult.Failed -> verify { copy(busy = false, error = result.message) }
            }
        }
    }

    fun cancelEmailVerify() = verify { EmailVerify() }

    fun setHideAmounts(hide: Boolean) = viewModelScope.launch { session.setHideAmounts(hide) }

    fun setThemeMode(mode: String) = viewModelScope.launch { session.setThemeMode(mode) }

    fun setAccent(accent: String) = viewModelScope.launch { session.setAccent(accent) }

    fun signOut() = viewModelScope.launch { repository.signOut() }

    fun deleteAccount() = viewModelScope.launch {
        inner.update { it.copy(busy = true, error = null) }
        val result = repository.deleteAccount()
        if (result is ApiResult.Failed) inner.update { it.copy(busy = false, error = result.message) }
    }
}

data class KycForm(
    val name: String = "",
    val dateOfBirth: String = "",
    val phone: String = "",
    val pan: String = "",
    val aadhaarLast4: String = "",
    val addressLine1: String = "",
    val addressLine2: String = "",
    val city: String = "",
    val state: String = "",
    val pincode: String = "",
)

data class KycUiState(
    val form: KycForm = KycForm(),
    val maskedPan: String? = null,
    val panCheck: String? = null,
    val status: String? = null,
    val note: String? = null,
    val pinLookup: PinLookup = PinLookup.Idle,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val error: String? = null,
)

sealed interface PinLookup {
    data object Idle : PinLookup
    data object Searching : PinLookup
    data class Found(val district: String, val state: String) : PinLookup
    data class Failed(val message: String) : PinLookup
}

@HiltViewModel
class KycViewModel @Inject constructor(
    private val repository: FinoraRepository,
    private val events: DataEvents,
) : ViewModel() {

    private val _state = MutableStateFlow(KycUiState())
    val state: StateFlow<KycUiState> = _state

    init {
        viewModelScope.launch {
            val user = (repository.me() as? ApiResult.Ok)?.value ?: return@launch
            val k = user.kyc
            _state.update {
                it.copy(
                    maskedPan = k?.maskedPan,
                    panCheck = k?.panCheck,
                    status = k?.status,
                    note = k?.note,
                    form = KycForm(
                        name = user.name.orEmpty(),
                        dateOfBirth = k?.dateOfBirth.orEmpty(),
                        phone = k?.phone.orEmpty(),
                        aadhaarLast4 = k?.aadhaarLast4.orEmpty(),
                        addressLine1 = k?.addressLine1.orEmpty(),
                        addressLine2 = k?.addressLine2.orEmpty(),
                        city = k?.city.orEmpty(),
                        state = k?.state.orEmpty(),
                        pincode = k?.pincode.orEmpty(),
                    ),
                )
            }
        }
    }

    fun edit(change: KycForm.() -> KycForm) = _state.update { it.copy(form = it.form.change(), error = null) }

    private var pinJob: Job? = null

    /** Fills city and state from the PIN once all 6 digits are typed; both stay editable. */
    fun setPincode(value: String) {
        val pin = value.filter(Char::isDigit).take(6)
        edit { copy(pincode = pin) }
        pinJob?.cancel()
        if (pin.length < 6) {
            _state.update { it.copy(pinLookup = PinLookup.Idle) }
            return
        }
        _state.update { it.copy(pinLookup = PinLookup.Searching) }
        pinJob = viewModelScope.launch {
            when (val result = repository.pincode(pin)) {
                is ApiResult.Ok -> _state.update {
                    it.copy(
                        pinLookup = PinLookup.Found(result.value.district, result.value.state),
                        form = it.form.copy(city = result.value.district, state = result.value.state),
                    )
                }
                is ApiResult.Failed -> _state.update { it.copy(pinLookup = PinLookup.Failed(result.message)) }
            }
        }
    }

    fun save() {
        val f = _state.value.form
        val pan = panHint(f.pan, f.name, null, null)
        val problem = when {
            f.name.isBlank() -> "Enter your name as on PAN."
            !Regex("\\d{4}-\\d{2}-\\d{2}").matches(f.dateOfBirth) -> "Pick your date of birth."
            !Regex("[6-9]\\d{9}").matches(f.phone) -> "Mobile must be a 10-digit Indian number."
            f.pan.length < 10 -> "Enter your 10-character PAN."
            pan is PanHint.Problem -> pan.text
            f.aadhaarLast4.isNotBlank() && !Regex("\\d{4}").matches(f.aadhaarLast4) -> "Enter only the last 4 digits of Aadhaar."
            f.addressLine1.isBlank() || f.city.isBlank() || f.state.isBlank() -> "Enter your address, city and state."
            !Regex("[1-9]\\d{5}").matches(f.pincode) -> "PIN code must have 6 digits."
            else -> null
        }
        if (problem != null) {
            _state.update { it.copy(error = problem) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val request = KycRequest(
                name = f.name.trim(), dateOfBirth = f.dateOfBirth, phone = f.phone, pan = f.pan.uppercase(),
                aadhaarLast4 = f.aadhaarLast4.ifBlank { null }, addressLine1 = f.addressLine1.trim(),
                addressLine2 = f.addressLine2.trim().ifBlank { null }, city = f.city.trim(), state = f.state.trim(),
                pincode = f.pincode,
            )
            when (val result = repository.saveKyc(request)) {
                is ApiResult.Ok -> {
                    events.changed()
                    _state.update { it.copy(saving = false, saved = true) }
                }
                is ApiResult.Failed -> _state.update { it.copy(saving = false, error = result.message) }
            }
        }
    }
}
