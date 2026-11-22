package com.finora.app.ui.form16

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finora.app.data.ApiResult
import com.finora.app.data.DataEvents
import com.finora.app.data.FinoraRepository
import com.finora.app.data.api.ConsentView
import com.finora.app.data.api.Form16Upload
import com.finora.app.data.session.SessionStore
import com.finora.app.data.session.TaxYears
import com.finora.app.ui.components.ErrorText
import com.finora.app.ui.components.FinoraTextField
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.IconBadge
import com.finora.app.ui.components.KeyValue
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.components.SecondaryButton
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.Tag
import com.finora.app.ui.components.TaxYearChooser
import com.finora.app.ui.components.ToggleRow
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.rupees
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class Form16UiState(
    /** Null until the user picks one; there is no default so the year is always a deliberate choice. */
    val year: String? = null,
    val file: Uri? = null,
    val fileName: String? = null,
    /** The chosen PDF is password protected; [password] is asked for only then. */
    val locked: Boolean = false,
    val password: String = "",
    val uploading: Boolean = false,
    val result: Form16Upload? = null,
    val error: String? = null,
    /** Null until the saved choice has loaded. */
    val training: ConsentView? = null,
    val savingConsent: Boolean = false,
)

private const val FORM16_TRAINING = "FORM16_TRAINING"

@HiltViewModel
class Form16ViewModel @Inject constructor(
    private val repository: FinoraRepository,
    private val session: SessionStore,
    private val events: DataEvents,
) : ViewModel() {

    private val _state = MutableStateFlow(Form16UiState())
    val state: StateFlow<Form16UiState> = _state

    init {
        viewModelScope.launch {
            val consents = (repository.consents() as? ApiResult.Ok)?.value.orEmpty()
            _state.update { it.copy(training = consents.firstOrNull { c -> c.purpose == FORM16_TRAINING }) }
        }
    }

    fun setTraining(granted: Boolean) {
        _state.update { it.copy(savingConsent = true, error = null) }
        viewModelScope.launch {
            when (val result = repository.setConsent(FORM16_TRAINING, granted)) {
                is ApiResult.Ok -> {
                    events.changed()
                    _state.update { it.copy(training = result.value, savingConsent = false) }
                }
                is ApiResult.Failed -> _state.update { it.copy(savingConsent = false, error = result.message) }
            }
        }
    }

    fun setYear(year: String) = _state.update { it.copy(year = year, result = null, error = null) }

    fun setPassword(value: String) = _state.update { it.copy(password = value, error = null) }

    /** Tries the PDF without a password first; asks for one only if the PDF is locked. */
    fun pickFile(uri: Uri) {
        _state.update { it.copy(file = uri, fileName = null, locked = false, password = "", result = null, error = null) }
        viewModelScope.launch {
            val name = repository.fileName(uri)
            _state.update { it.copy(fileName = name) }
            send(null)
        }
    }

    fun unlock() {
        if (_state.value.password.isBlank()) {
            _state.update { it.copy(error = "Enter the PDF password.") }
            return
        }
        viewModelScope.launch { send(_state.value.password) }
    }

    fun retry() = viewModelScope.launch { send(_state.value.password.ifBlank { null }) }

    fun chooseAnother() = _state.update { it.copy(file = null, fileName = null, locked = false, password = "", error = null) }

    fun startOver() = _state.update { Form16UiState(year = it.year, training = it.training) }

    private suspend fun send(password: String?) {
        val s = _state.value
        val year = s.year ?: return
        val file = s.file ?: return
        _state.update { it.copy(uploading = true, error = null) }
        when (val result = repository.uploadForm16(year, file, password)) {
            is ApiResult.Ok -> {
                session.setYear(year)
                events.changed()
                _state.update {
                    it.copy(uploading = false, result = result.value, file = null, fileName = null, locked = false, password = "")
                }
            }
            is ApiResult.Failed -> _state.update {
                if (result.needsPdfPassword) {
                    it.copy(uploading = false, locked = true, error = if (password == null) null else result.message)
                } else {
                    it.copy(uploading = false, error = result.message)
                }
            }
        }
    }
}

@Composable
fun Form16Screen(onBack: () -> Unit, onIncome: () -> Unit, viewModel: Form16ViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.pickFile(uri)
    }
    val choosePdf = { picker.launch(arrayOf("application/pdf")) }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader("Form 16", subtitle = "From your employer, via TRACES", onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val result = state.result
            if (result != null) {
                Summary(result)
            } else {
                GlassCard(Modifier.fillMaxWidth(), hero = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Outlined.Description, size = 52.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Upload your Form 16", style = MaterialTheme.typography.titleMedium, color = Finora.Text)
                            Text(
                                "Pick the year, then the PDF. Your salary, deductions and TDS are read and saved for that year.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Finora.Text.copy(alpha = 0.7f),
                            )
                        }
                    }
                }

                SectionTitle("Which year is this Form 16 for?")
                TaxYearChooser(state.year, viewModel::setYear, Modifier.fillMaxWidth())
                state.year?.let { year ->
                    Text(
                        if (TaxYears.inProgress(year)) "This year is still running. Its Form 16 comes in ${TaxYears.form16Month(year)}."
                        else "The Form 16 for this year was issued around ${TaxYears.form16Month(year)}. The year is printed at the top of the PDF.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (TaxYears.inProgress(year)) Finora.Warning else Finora.Muted,
                    )
                }

                if (state.locked) {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Lock, null, tint = Finora.Accent)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("This PDF is password protected", style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                                state.fileName?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Muted) }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        FinoraTextField(
                            state.password, viewModel::setPassword, "PDF password", password = true,
                            supporting = "Usually in the email your employer sent with it. It is used once and never stored.",
                        )
                    }
                }

                state.training?.let { consent ->
                    var asking by remember { mutableStateOf(false) }
                    GlassCard(Modifier.fillMaxWidth()) {
                        ToggleRow(
                            title = "I agree to improve Form 16 reading",
                            checked = consent.granted,
                            enabled = !state.savingConsent && !state.uploading,
                            onChange = { on -> if (on) asking = true else viewModel.setTraining(false) },
                        )
                    }
                    if (asking) {
                        Form16TrainingDialog(
                            onAllow = { asking = false; viewModel.setTraining(true) },
                            onDismiss = { asking = false },
                        )
                    }
                }
                ErrorText(state.error)
            }
        }
        Column(Modifier.navigationBarsPadding().padding(20.dp)) {
            val busy = state.uploading || state.savingConsent
            when {
                state.result?.extracted?.missing?.isNotEmpty() == true -> {
                    PrimaryButton("Enter the missing figures", Modifier.fillMaxWidth(), onClick = onIncome)
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("Upload another", Modifier.fillMaxWidth(), onClick = viewModel::startOver)
                }
                state.result != null -> {
                    PrimaryButton("Done", Modifier.fillMaxWidth(), onClick = onBack)
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("Upload another", Modifier.fillMaxWidth(), onClick = viewModel::startOver)
                }
                state.locked -> {
                    PrimaryButton("Unlock and read", Modifier.fillMaxWidth(), loading = busy, onClick = viewModel::unlock)
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("Choose another file", Modifier.fillMaxWidth()) { viewModel.chooseAnother(); choosePdf() }
                }
                else -> {
                    if (state.file != null && state.error != null && !busy) {
                        SecondaryButton("Try ${state.fileName ?: "the same file"} again", Modifier.fillMaxWidth(), onClick = { viewModel.retry() })
                        Spacer(Modifier.height(10.dp))
                    }
                    PrimaryButton(
                        if (state.year == null) "Pick the year first" else "Choose PDF",
                        Modifier.fillMaxWidth(),
                        enabled = state.year != null,
                        loading = busy,
                        onClick = choosePdf,
                    )
                }
            }
        }
    }
}

@Composable
private fun Summary(upload: Form16Upload) {
    val form = upload.extracted
    val passed = form.checks.count { it.passed }
    GlassCard(Modifier.fillMaxWidth(), hero = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CheckCircle, null, tint = Finora.Mint)
            Spacer(Modifier.width(8.dp))
            Text("Saved for ${TaxYears.label(upload.saved.year)}", style = MaterialTheme.typography.titleMedium, color = Finora.Text)
        }
        Spacer(Modifier.height(12.dp))
        Text(form.employerName.value ?: upload.saved.employer ?: "Employer", style = MaterialTheme.typography.headlineSmall, color = Finora.Text)
        (form.maskedPan ?: upload.saved.maskedPan)?.let {
            Text("PAN $it", style = MaterialTheme.typography.bodySmall, color = Finora.Text.copy(alpha = 0.7f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (form.checks.isNotEmpty()) Tag("$passed of ${form.checks.size} checks passed", if (passed == form.checks.size) Finora.Mint else Finora.Warning)
            if (form.newRegime.value != null) Tag(if (form.newRegime.value == true) "Filed under new regime" else "Filed under old regime", Finora.AccentSoft)
        }
    }
    if (form.missing.isNotEmpty()) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WarningAmber, null, tint = Finora.Warning)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (form.layout == "PART_A_ONLY") "Only Part A was in this PDF" else "Some figures could not be read",
                    style = MaterialTheme.typography.titleSmall,
                    color = Finora.Text,
                )
            }
            Text(
                "Everything that was read is saved. Enter these in Income so the regime comparison is right:",
                style = MaterialTheme.typography.bodySmall,
                color = Finora.Muted,
                modifier = Modifier.padding(top = 6.dp),
            )
            form.missing.forEach {
                Text("• $it", style = MaterialTheme.typography.bodyMedium, color = Finora.Text, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
    GlassCard(Modifier.fillMaxWidth()) {
        KeyValue("Salary (17(1))", rupees(form.salarySection17_1.value))
        KeyValue("Gross total income", rupees(form.grossTotalIncome.value))
        KeyValue("Taxable income", rupees(form.taxableIncome.value))
        KeyValue("Tax payable", rupees(form.taxPayable.value))
        KeyValue("TDS deducted", rupees(form.tds.value))
    }
    if (form.warnings.isNotEmpty()) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WarningAmber, null, tint = Finora.Warning)
                Spacer(Modifier.width(8.dp))
                Text("Worth a look", style = MaterialTheme.typography.titleSmall, color = Finora.Text)
            }
            form.warnings.forEach {
                Text("• $it", style = MaterialTheme.typography.bodySmall, color = Finora.Muted, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
    Text(
        if (upload.storedForTraining) "An encrypted copy was kept to improve Form 16 reading. You can delete it any time."
        else "Nothing from the PDF was kept.",
        style = MaterialTheme.typography.bodySmall,
        color = Finora.Muted,
    )
}
