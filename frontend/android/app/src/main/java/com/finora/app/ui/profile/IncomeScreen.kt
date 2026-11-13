package com.finora.app.ui.profile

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finora.app.data.ApiResult
import com.finora.app.data.DataEvents
import com.finora.app.data.FinoraRepository
import com.finora.app.data.api.TaxProfile
import com.finora.app.data.session.SessionStore
import com.finora.app.data.session.TaxYears
import com.finora.app.ui.components.AmountField
import com.finora.app.ui.components.ErrorText
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.ListRow
import com.finora.app.ui.components.LoadingState
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.SegmentedControl
import com.finora.app.ui.components.ToggleRow
import com.finora.app.ui.theme.Finora
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The figures the editor shows; everything else in the saved profile is kept as it was. */
enum class Figure(val label: String, val hint: String? = null) {
    Salary("Salary from this employer", "Section 17(1) in Form 16"),
    OtherEmployers("Salary from other employers"),
    Basic("Basic + DA"),
    Hra("HRA received"),
    Rent("Rent paid in the year"),
    ProfessionalTax("Professional tax"),
    OtherIncome("Interest and other income"),
    Sec80C("80C: PPF, ELSS, LIC, tuition, EPF"),
    Nps("80CCD(1B): your own NPS"),
    EmployerNps("80CCD(2): employer NPS"),
    Health("80D: health insurance"),
    EducationLoan("80E: education-loan interest"),
    Donations("80G: donations (deductible part)"),
    Tds("TDS already deducted"),
}

data class IncomeUiState(
    val year: String,
    val loading: Boolean = true,
    val base: TaxProfile? = null,
    val values: Map<Figure, String> = emptyMap(),
    val ageGroup: String = "BELOW_60",
    val metro: Boolean = false,
    val parentsCovered: Boolean = false,
    val governmentEmployer: Boolean = false,
    val disability: String = "NONE",
    val saving: Boolean = false,
    val saved: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class IncomeViewModel @Inject constructor(
    private val repository: FinoraRepository,
    session: SessionStore,
    private val events: DataEvents,
) : ViewModel() {

    private val _state = MutableStateFlow(IncomeUiState(session.year.value))
    val state: StateFlow<IncomeUiState> = _state

    init {
        viewModelScope.launch {
            val year = _state.value.year
            when (val result = repository.profile(year)) {
                is ApiResult.Ok -> fill(result.value.profile)
                is ApiResult.Failed -> if (result.notFound) {
                    fill(TaxProfile(year = year))
                } else {
                    _state.update { it.copy(loading = false, error = result.message) }
                }
            }
        }
    }

    private fun fill(p: TaxProfile) {
        val i = p.income
        val d = p.deductions
        val values = mapOf(
            Figure.Salary to i.salarySection17_1,
            Figure.OtherEmployers to i.salaryFromOtherEmployers,
            Figure.Basic to i.basicPlusDa,
            Figure.Hra to i.hraReceived,
            Figure.Rent to i.rentPaid,
            Figure.ProfessionalTax to i.professionalTax,
            Figure.OtherIncome to i.otherIncome,
            Figure.Sec80C to d.section80C,
            Figure.Nps to d.section80CCD1B,
            Figure.EmployerNps to d.section80CCD2,
            Figure.Health to d.section80D,
            Figure.EducationLoan to d.section80E,
            Figure.Donations to d.section80G,
            Figure.Tds to p.tds,
        ).mapValues { (_, v) -> if (v == 0.0) "" else if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() }
        _state.update {
            it.copy(
                loading = false, base = p, values = values, ageGroup = p.ageGroup,
                metro = p.metro == true, parentsCovered = d.parentsCovered,
                governmentEmployer = p.governmentEmployer == true, disability = p.disability,
            )
        }
    }

    fun set(figure: Figure, value: String) = _state.update { it.copy(values = it.values + (figure to value), error = null) }
    fun setAge(age: String) = _state.update { it.copy(ageGroup = age) }
    fun setMetro(metro: Boolean) = _state.update { it.copy(metro = metro) }
    fun setParents(covered: Boolean) = _state.update { it.copy(parentsCovered = covered) }
    fun setGovernmentEmployer(government: Boolean) = _state.update { it.copy(governmentEmployer = government) }
    fun setDisability(disability: String) = _state.update { it.copy(disability = disability) }

    fun save() {
        val s = _state.value
        val base = s.base ?: return
        fun v(f: Figure) = s.values[f]?.toDoubleOrNull() ?: 0.0
        if (v(Figure.Salary) + v(Figure.OtherEmployers) + v(Figure.OtherIncome) <= 0) {
            _state.update { it.copy(error = "Enter at least your salary.") }
            return
        }
        val profile = base.copy(
            ageGroup = s.ageGroup,
            metro = s.metro,
            governmentEmployer = s.governmentEmployer,
            disability = s.disability,
            income = base.income.copy(
                salarySection17_1 = v(Figure.Salary),
                salaryFromOtherEmployers = v(Figure.OtherEmployers),
                basicPlusDa = v(Figure.Basic),
                hraReceived = v(Figure.Hra),
                rentPaid = v(Figure.Rent),
                professionalTax = v(Figure.ProfessionalTax),
                otherIncome = v(Figure.OtherIncome),
            ),
            deductions = base.deductions.copy(
                section80C = v(Figure.Sec80C),
                section80CCD1B = v(Figure.Nps),
                section80CCD2 = v(Figure.EmployerNps),
                section80D = v(Figure.Health),
                section80E = v(Figure.EducationLoan),
                section80G = v(Figure.Donations),
                selfSenior = s.ageGroup != "BELOW_60",
                parentsCovered = s.parentsCovered,
            ),
            tds = v(Figure.Tds),
        )
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            // Allowances are edited on their own screen and may have changed since this one loaded.
            val latest = (repository.profile(s.year) as? ApiResult.Ok)?.value?.profile
            val toSave = latest?.let { profile.copy(allowances = it.allowances, returnFacts = it.returnFacts) } ?: profile
            when (val result = repository.saveProfile(s.year, toSave)) {
                is ApiResult.Ok -> {
                    events.changed()
                    _state.update { it.copy(saving = false, saved = true) }
                }
                is ApiResult.Failed -> _state.update { it.copy(saving = false, error = result.message) }
            }
        }
    }
}

private val AGE_GROUPS = listOf("BELOW_60", "SENIOR", "SUPER_SENIOR")
private val DISABILITY = listOf("NONE", "DISABLED", "SEVERE")

@Composable
fun IncomeScreen(onBack: () -> Unit, onAllowances: () -> Unit, viewModel: IncomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onBack() }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader("Income & deductions", subtitle = TaxYears.label(state.year), onBack = onBack)
        if (state.loading) {
            LoadingState()
            return@Column
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.base?.let { it.income.salarySection17_1 > 0 } == true) {
                Text(
                    "These figures came from your last save. Changing them replaces the Form 16 values for this year.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Finora.Muted,
                )
            }
            GlassCard(Modifier.fillMaxWidth()) {
                SectionTitle("About you")
                Spacer(Modifier.height(10.dp))
                SegmentedControl(
                    listOf("Below 60", "60 – 79", "80+"),
                    AGE_GROUPS.indexOf(state.ageGroup).coerceAtLeast(0),
                    { viewModel.setAge(AGE_GROUPS[it]) },
                )
                Spacer(Modifier.height(6.dp))
                ToggleRow("I live in a metro", "${com.finora.app.ui.util.hraMetroText(state.year)} (affects HRA)", state.metro, onChange = viewModel::setMetro)
                ToggleRow(
                    "Central or state government employer",
                    "Employer NPS is deductible up to 14% of basic + DA in both regimes.",
                    state.governmentEmployer,
                    onChange = viewModel::setGovernmentEmployer,
                )
                Spacer(Modifier.height(10.dp))
                Text("Your own certified disability (80U, old regime)", style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
                Spacer(Modifier.height(6.dp))
                SegmentedControl(
                    listOf("None", "40% or more", "80% or more"),
                    DISABILITY.indexOf(state.disability).coerceAtLeast(0),
                    { viewModel.setDisability(DISABILITY[it]) },
                )
            }
            GlassCard(Modifier.fillMaxWidth()) {
                ListRow(
                    icon = Icons.Outlined.Payments,
                    title = "Salary allowances",
                    subtitle = "Children, uniform, meals, LTA, travel, armed forces",
                    amount = "",
                    onClick = onAllowances,
                )
            }
            Group("Income", listOf(Figure.Salary, Figure.OtherEmployers, Figure.Basic, Figure.Hra, Figure.Rent, Figure.ProfessionalTax, Figure.OtherIncome), state, viewModel)
            Group("Deductions (old regime)", listOf(Figure.Sec80C, Figure.Nps, Figure.EmployerNps, Figure.Health, Figure.EducationLoan, Figure.Donations), state, viewModel) {
                ToggleRow("80D includes parents' policy", null, state.parentsCovered, onChange = viewModel::setParents)
            }
            Group("Tax paid", listOf(Figure.Tds), state, viewModel)
            ErrorText(state.error)
        }
        Row(Modifier.navigationBarsPadding().padding(20.dp)) {
            PrimaryButton("Save and recalculate", Modifier.fillMaxWidth(), loading = state.saving, enabled = state.base != null, onClick = viewModel::save)
        }
    }
}

@Composable
private fun Group(
    title: String,
    figures: List<Figure>,
    state: IncomeUiState,
    viewModel: IncomeViewModel,
    extra: @Composable () -> Unit = {},
) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(title)
        Spacer(Modifier.height(10.dp))
        figures.forEach { f ->
            AmountField(state.values[f] ?: "", { viewModel.set(f, it) }, f.label, supporting = f.hint)
            Spacer(Modifier.height(8.dp))
        }
        extra()
    }
}
