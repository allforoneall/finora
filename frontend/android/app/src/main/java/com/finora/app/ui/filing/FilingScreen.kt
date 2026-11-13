package com.finora.app.ui.filing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finora.app.data.ApiResult
import com.finora.app.data.FinoraRepository
import com.finora.app.data.api.ArrearsEntry
import com.finora.app.data.api.ArrearsRequest
import com.finora.app.data.api.ArrearsResult
import com.finora.app.data.api.ItrSuggestion
import com.finora.app.data.api.ReturnFacts
import com.finora.app.data.session.SessionStore
import com.finora.app.data.session.TaxYears
import com.finora.app.ui.components.AmountField
import com.finora.app.ui.components.ErrorText
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.KeyValue
import com.finora.app.ui.components.LoadingState
import com.finora.app.ui.components.MessageState
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.components.SecondaryButton
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.SegmentedControl
import com.finora.app.ui.components.Tag
import com.finora.app.ui.components.YearPicker
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.regimeLabel
import com.finora.app.ui.util.rupees
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One earlier year's arrears as typed; blank income and null regime fall back to that year's saved profile. */
data class ArrearsRow(
    val year: String,
    val amount: String = "",
    val taxableIncome: String = "",
    val regime: String? = null,
)

data class FilingUiState(
    val year: String,
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val error: String? = null,
    val suggestion: ItrSuggestion? = null,
    val facts: ReturnFacts = ReturnFacts(),
    val savingFacts: Boolean = false,
    val arrears: List<ArrearsRow> = emptyList(),
    val arrearsResult: ArrearsResult? = null,
    val calculating: Boolean = false,
    val arrearsError: String? = null,
)

@HiltViewModel
class FilingViewModel @Inject constructor(
    private val repository: FinoraRepository,
    session: SessionStore,
) : ViewModel() {

    private val _state = MutableStateFlow(FilingUiState(session.year.value))
    val state: StateFlow<FilingUiState> = _state

    init {
        viewModelScope.launch {
            val year = _state.value.year
            val profile = repository.profile(year)
            val facts = (profile as? ApiResult.Ok)?.value?.profile?.returnFacts ?: ReturnFacts()
            when (val result = repository.itrForm(year)) {
                is ApiResult.Ok -> _state.update { it.copy(loading = false, suggestion = result.value, facts = facts) }
                is ApiResult.Failed -> _state.update {
                    it.copy(loading = false, notFound = result.notFound, error = if (result.notFound) null else result.message)
                }
            }
        }
    }

    fun editFacts(change: ReturnFacts.() -> ReturnFacts) = _state.update { it.copy(facts = it.facts.change()) }

    fun saveFacts() {
        val s = _state.value
        _state.update { it.copy(savingFacts = true, error = null) }
        viewModelScope.launch {
            when (val result = repository.saveReturnFacts(s.year, s.facts)) {
                is ApiResult.Ok -> _state.update { it.copy(savingFacts = false, suggestion = result.value) }
                is ApiResult.Failed -> _state.update { it.copy(savingFacts = false, error = result.message) }
            }
        }
    }

    fun earlierYears(): List<String> = TaxYears.ALL.filter { TaxYears.startYear(it) < TaxYears.startYear(_state.value.year) }

    fun addArrears() {
        val free = earlierYears().lastOrNull { y -> _state.value.arrears.none { it.year == y } } ?: return
        _state.update { it.copy(arrears = it.arrears + ArrearsRow(free), arrearsResult = null) }
    }

    fun editArrears(index: Int, change: ArrearsRow.() -> ArrearsRow) = _state.update {
        it.copy(arrears = it.arrears.mapIndexed { i, row -> if (i == index) row.change() else row }, arrearsResult = null, arrearsError = null)
    }

    fun removeArrears(index: Int) = _state.update {
        it.copy(arrears = it.arrears.filterIndexed { i, _ -> i != index }, arrearsResult = null, arrearsError = null)
    }

    fun calculate() {
        val s = _state.value
        val entries = s.arrears.mapNotNull { row ->
            val amount = row.amount.toDoubleOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            ArrearsEntry(row.year, amount, row.taxableIncome.toDoubleOrNull(), row.regime)
        }
        if (entries.isEmpty()) {
            _state.update { it.copy(arrearsError = "Enter the arrears amount for at least one earlier year.") }
            return
        }
        if (entries.map { it.year }.toSet().size != entries.size) {
            _state.update { it.copy(arrearsError = "Each earlier year can be entered only once.") }
            return
        }
        _state.update { it.copy(calculating = true, arrearsError = null) }
        viewModelScope.launch {
            when (val result = repository.arrearsRelief(s.year, ArrearsRequest(entries))) {
                is ApiResult.Ok -> _state.update { it.copy(calculating = false, arrearsResult = result.value) }
                is ApiResult.Failed -> _state.update { it.copy(calculating = false, arrearsError = result.message) }
            }
        }
    }
}

private val YES_NO = listOf("No", "Yes")
private val BUSINESS = listOf("NONE", "PRESUMPTIVE", "REGULAR")
private val REGIMES = listOf(null, "OLD", "NEW")

private val QUESTIONS: List<Triple<String, (ReturnFacts) -> Boolean?, ReturnFacts.(Boolean) -> ReturnFacts>> = listOf(
    Triple("Were you a director in a company?", { it.companyDirector }, { copy(companyDirector = it) }),
    Triple("Did you hold unlisted equity shares?", { it.unlistedShares }, { copy(unlistedShares = it) }),
    Triple("Any foreign assets, accounts or income?", { it.foreignAssetsOrIncome }, { copy(foreignAssetsOrIncome = it) }),
    Triple("Sold shares or equity funds held under a year?", { it.shortTermCapitalGains }, { copy(shortTermCapitalGains = it) }),
    Triple("Sold property, gold, debt funds or other assets?", { it.otherCapitalGains }, { copy(otherCapitalGains = it) }),
    Triple("Losses carried forward from earlier years?", { it.carriedForwardLosses }, { copy(carriedForwardLosses = it) }),
    Triple("Tax on start-up ESOPs deferred?", { it.esopTaxDeferred }, { copy(esopTaxDeferred = it) }),
    Triple("TDS cut on cash withdrawals (section 194N)?", { it.cashWithdrawalTds }, { copy(cashWithdrawalTds = it) }),
)

@Composable
fun FilingScreen(onBack: () -> Unit, viewModel: FilingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader("Filing your return", subtitle = TaxYears.label(state.year), onBack = onBack)
        when {
            state.loading -> LoadingState()
            state.notFound -> MessageState(
                "No income for ${TaxYears.label(state.year)}",
                "Upload your Form 16 or enter your income first, then come back to see which ITR form fits.",
                icon = Icons.Outlined.Description,
            )
            else -> Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                state.suggestion?.let { Suggestion(it) }
                Questions(state, viewModel)
                state.suggestion?.documents?.takeIf { it.isNotEmpty() }?.let { Documents(it) }
                Arrears(state, viewModel)
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

@Composable
private fun Suggestion(s: ItrSuggestion) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("File this form", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                Text(s.form, style = MaterialTheme.typography.headlineMedium, color = Finora.Text)
            }
            if (s.name.isNotBlank()) Tag(s.name)
        }
        if (s.summary.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(s.summary, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
        }
        Bullets("Why", s.why)
        Bullets("Why not a simpler form", s.notSimpler)
        if (s.unanswered.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                "${s.unanswered.size} question${if (s.unanswered.size == 1) "" else "s"} below still unanswered. The form may change once you answer.",
                style = MaterialTheme.typography.bodySmall,
                color = Finora.Warning,
            )
        }
    }
}

@Composable
private fun Bullets(title: String, lines: List<String>) {
    if (lines.isEmpty()) return
    Spacer(Modifier.height(12.dp))
    Text(title, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
    Spacer(Modifier.height(4.dp))
    lines.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = Finora.Muted) }
}

@Composable
private fun Questions(state: FilingUiState, viewModel: FilingViewModel) {
    val f = state.facts
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("A few questions")
        Text("These decide between ITR-1, 2, 3 and 4.", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
        QUESTIONS.forEach { (question, read, write) ->
            Spacer(Modifier.height(12.dp))
            Text(question, style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
            Spacer(Modifier.height(6.dp))
            SegmentedControl(YES_NO, read(f)?.let { if (it) 1 else 0 } ?: -1, { i -> viewModel.editFacts { write(i == 1) } })
        }
        Spacer(Modifier.height(12.dp))
        Text("Business or professional income?", style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
        Spacer(Modifier.height(6.dp))
        SegmentedControl(
            listOf("None", "Presumptive", "Regular"),
            BUSINESS.indexOf(f.businessIncome),
            { i -> viewModel.editFacts { copy(businessIncome = BUSINESS[i]) } },
        )
        Text(
            "Presumptive means sections 44AD, 44ADA or 44AE, where tax is on a fixed share of turnover.",
            style = MaterialTheme.typography.bodySmall,
            color = Finora.Muted,
        )
        Spacer(Modifier.height(12.dp))
        Text("How many houses do you own?", style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
        Spacer(Modifier.height(6.dp))
        SegmentedControl(
            listOf("None or one", "Two or more"),
            when (f.houseProperties) { null -> -1; in 0..1 -> 0; else -> 1 },
            { i -> viewModel.editFacts { copy(houseProperties = if (i == 0) 1 else 2) } },
        )
        Spacer(Modifier.height(12.dp))
        AmountField(
            f.longTermGains112A?.let(::plain) ?: "",
            { v -> viewModel.editFacts { copy(longTermGains112A = v.toDoubleOrNull()) } },
            "Long-term gains on listed shares/equity funds (112A)",
            supporting = "Leave blank if none. Up to ₹1.25 lakh still allows ITR-1 or ITR-4.",
        )
        Spacer(Modifier.height(8.dp))
        AmountField(
            f.agriculturalIncome?.let(::plain) ?: "",
            { v -> viewModel.editFacts { copy(agriculturalIncome = v.toDoubleOrNull()) } },
            "Agricultural income",
            supporting = "Leave blank if none. Above ₹5,000 needs ITR-2 or higher.",
        )
        Spacer(Modifier.height(12.dp))
        ErrorText(state.error)
        PrimaryButton("Save answers", Modifier.fillMaxWidth(), loading = state.savingFacts, onClick = viewModel::saveFacts)
    }
}

@Composable
private fun Documents(documents: List<String>) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Keep these ready")
        Spacer(Modifier.height(6.dp))
        documents.forEach {
            Text("• $it", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun Arrears(state: FilingUiState, viewModel: FilingViewModel) {
    val earlier = viewModel.earlierYears()
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Salary arrears relief · 89(1)")
        Text(
            "Got salary for an earlier year paid this year? Relief spreads the tax back to those years. Claim it by filing Form 10E before your return.",
            style = MaterialTheme.typography.bodySmall,
            color = Finora.Muted,
        )
        if (earlier.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("No earlier year with known tax rates to compare against.", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            return@GlassCard
        }
        state.arrears.forEachIndexed { index, row ->
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Arrears for", style = MaterialTheme.typography.bodyMedium, color = Finora.Text, modifier = Modifier.weight(1f))
                YearPicker(row.year) { y -> if (y in earlier) viewModel.editArrears(index) { copy(year = y) } }
                Spacer(Modifier.width(6.dp))
                TextButton(onClick = { viewModel.removeArrears(index) }) { Text("Remove", color = Finora.Muted) }
            }
            Spacer(Modifier.height(6.dp))
            AmountField(row.amount, { v -> viewModel.editArrears(index) { copy(amount = v) } }, "Arrears received for that year")
            Spacer(Modifier.height(6.dp))
            AmountField(
                row.taxableIncome,
                { v -> viewModel.editArrears(index) { copy(taxableIncome = v) } },
                "That year's taxable income (optional)",
                supporting = "Blank uses the profile saved for ${TaxYears.label(row.year)}.",
            )
            Spacer(Modifier.height(6.dp))
            SegmentedControl(listOf("Saved regime", "Old", "New"), REGIMES.indexOf(row.regime), { i ->
                viewModel.editArrears(index) { copy(regime = REGIMES[i]) }
            })
        }
        Spacer(Modifier.height(12.dp))
        if (state.arrears.size < earlier.size) {
            SecondaryButton("Add an earlier year", Modifier.fillMaxWidth(), onClick = viewModel::addArrears)
            Spacer(Modifier.height(8.dp))
        }
        ErrorText(state.arrearsError)
        if (state.arrears.isNotEmpty()) {
            PrimaryButton("Calculate relief", Modifier.fillMaxWidth(), loading = state.calculating, onClick = viewModel::calculate)
        }
        state.arrearsResult?.let { ArrearsResultPanel(it) }
    }
}

@Composable
private fun ArrearsResultPanel(result: ArrearsResult) {
    Spacer(Modifier.height(16.dp))
    result.regimes.forEach { r ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(regimeLabel(r.regime), style = MaterialTheme.typography.titleSmall, color = Finora.Text, modifier = Modifier.weight(1f))
            Text(rupees(r.relief), style = MaterialTheme.typography.titleSmall, color = if (r.relief > 0) Finora.Mint else Finora.Muted)
        }
        KeyValue("Extra tax this year from arrears", rupees(r.extraTaxThisYear))
        KeyValue("Extra tax if paid in those years", rupees(r.extraTaxEarlierYears))
        Spacer(Modifier.height(10.dp))
    }
    result.earlierYears.forEach { y ->
        KeyValue(
            "${y.displayName.ifBlank { TaxYears.label(y.year) }} · ${regimeLabel(y.regime)}",
            "+" + rupees(y.extraTax),
        )
    }
    result.notes.forEach {
        Spacer(Modifier.height(6.dp))
        Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
    }
}

private fun plain(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
