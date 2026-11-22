package com.finora.app.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.finora.app.data.api.AllowanceReport
import com.finora.app.data.api.Allowances
import com.finora.app.data.api.AreaAllowance
import com.finora.app.data.api.Spent
import com.finora.app.data.session.SessionStore
import com.finora.app.data.session.TaxYears
import com.finora.app.ui.components.AmountField
import com.finora.app.ui.components.Chip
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
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.regimeLabel
import com.finora.app.ui.util.rupees
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Allowances whose exempt part is what was actually spent; each has a received and a spent figure. */
enum class SpentAllowance(val label: String, val spentLabel: String, val hint: String) {
    Uniform("Uniform allowance", "Spent on uniform", "Buying and maintaining a uniform worn on duty. Old regime only."),
    Helper("Helper allowance", "Spent on the helper", "A helper engaged for official duties. Old regime only."),
    Academic("Academic or research allowance", "Spent on it", "For academic, research or training work at educational or research institutions. Old regime only."),
    Tour("Travel on tour or transfer", "Fare and moving costs", "Exempt in both regimes."),
    Daily("Daily allowance on tour", "Spent while away", "Ordinary daily costs away from your usual place of work. Exempt in both regimes."),
    Conveyance("Conveyance for official duty", "Spent on travel for work", "Only if your employer gives no free conveyance. Exempt in both regimes."),
    LeaveTravel("Leave travel allowance (LTA)", "Fare paid within India", "Two journeys in a block of four calendar years. Old regime only."),
}

/** Armed-forces and remote-area allowances, as the backend names them. */
private val AREA_KINDS = listOf(
    "SIACHEN" to "Siachen",
    "HIGH_ALTITUDE_MID" to "High altitude, 9,000–15,000 ft",
    "HIGH_ALTITUDE_TOP" to "High altitude, above 15,000 ft",
    "HIGH_ALTITUDE_HIMALAYAN" to "High altitude, J&K, Ladakh, Sikkim, Uttarakhand",
    "HIGHLY_ACTIVE_FIELD_AREA" to "Highly active field area",
    "COUNTER_INSURGENCY" to "Counter-insurgency",
    "FIELD_AREA" to "Compensatory field area",
    "MODIFIED_FIELD_AREA" to "Compensatory modified field area",
    "ISLAND_CAPITAL" to "Island duty, Port Blair / Kavaratti / Agatti",
    "ISLAND_DIFFICULT" to "Island duty, difficult areas",
    "ISLAND_MORE_DIFFICULT" to "Island duty, more difficult areas",
    "REMOTE_LOCALITY_1" to "Remote locality, tough location I",
    "REMOTE_LOCALITY_2" to "Remote locality, tough location II",
    "REMOTE_LOCALITY_3" to "Remote locality, tough location III",
    "TRIBAL_AREA" to "Tribal area or bad climate",
    "UNDERGROUND" to "Underground mines",
)

data class AllowancesUiState(
    val year: String,
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val error: String? = null,
    val saving: Boolean = false,
    val report: AllowanceReport? = null,
    val childrenEducation: String = "",
    val educationChildren: Int = 1,
    val hostel: String = "",
    val hostelChildren: Int = 1,
    val spent: Map<SpentAllowance, Pair<String, String>> = emptyMap(),
    val disabledTransport: String = "",
    val transportSystem: String = "",
    val mealVouchers: String = "",
    val meals: String = "",
    val employerGifts: String = "",
    val area: List<Triple<String, String, String>> = emptyList(),
)

@HiltViewModel
class AllowancesViewModel @Inject constructor(
    private val repository: FinoraRepository,
    session: SessionStore,
    private val events: DataEvents,
) : ViewModel() {

    private val _state = MutableStateFlow(AllowancesUiState(session.year.value))
    val state: StateFlow<AllowancesUiState> = _state

    init {
        viewModelScope.launch {
            when (val result = repository.allowances(_state.value.year)) {
                is ApiResult.Ok -> fill(result.value)
                is ApiResult.Failed -> _state.update {
                    it.copy(loading = false, notFound = result.notFound, error = if (result.notFound) null else result.message)
                }
            }
        }
    }

    private fun fill(report: AllowanceReport) {
        val a = report.allowances
        fun t(v: Double) = if (v == 0.0) "" else if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
        fun pair(s: Spent) = t(s.received) to t(s.spent)
        _state.update {
            it.copy(
                loading = false,
                report = report,
                childrenEducation = t(a.childrenEducation),
                educationChildren = (a.educationChildren ?: 1).coerceIn(1, 2),
                hostel = t(a.hostel),
                hostelChildren = (a.hostelChildren ?: 1).coerceIn(1, 2),
                spent = mapOf(
                    SpentAllowance.Uniform to pair(a.uniform),
                    SpentAllowance.Helper to pair(a.helper),
                    SpentAllowance.Academic to pair(a.academic),
                    SpentAllowance.Tour to pair(a.tourAndTransfer),
                    SpentAllowance.Daily to pair(a.dailyOnTour),
                    SpentAllowance.Conveyance to pair(a.conveyance),
                    SpentAllowance.LeaveTravel to pair(a.leaveTravel),
                ),
                disabledTransport = t(a.disabledTransport),
                transportSystem = t(a.transportSystem),
                mealVouchers = t(a.mealVouchers),
                meals = a.meals?.toString() ?: "",
                employerGifts = t(a.employerGifts),
                area = a.area.map { e -> Triple(e.kind, t(e.amount), e.months?.toString() ?: "") },
            )
        }
    }

    fun edit(change: AllowancesUiState.() -> AllowancesUiState) = _state.update { it.change().copy(error = null) }

    fun setSpent(kind: SpentAllowance, received: String? = null, spent: String? = null) = edit {
        val current = this.spent[kind] ?: ("" to "")
        copy(spent = this.spent + (kind to ((received ?: current.first) to (spent ?: current.second))))
    }

    fun addArea() = edit { copy(area = area + Triple(AREA_KINDS.first().first, "", "")) }
    fun editArea(index: Int, change: Triple<String, String, String>.() -> Triple<String, String, String>) =
        edit { copy(area = area.mapIndexed { i, e -> if (i == index) e.change() else e }) }
    fun removeArea(index: Int) = edit { copy(area = area.filterIndexed { i, _ -> i != index }) }

    fun save() {
        val s = _state.value
        fun d(v: String) = v.toDoubleOrNull() ?: 0.0
        fun spent(kind: SpentAllowance) = s.spent[kind].let { Spent(d(it?.first ?: ""), d(it?.second ?: "")) }
        val body = Allowances(
            childrenEducation = d(s.childrenEducation),
            educationChildren = s.educationChildren,
            hostel = d(s.hostel),
            hostelChildren = s.hostelChildren,
            uniform = spent(SpentAllowance.Uniform),
            helper = spent(SpentAllowance.Helper),
            academic = spent(SpentAllowance.Academic),
            tourAndTransfer = spent(SpentAllowance.Tour),
            dailyOnTour = spent(SpentAllowance.Daily),
            conveyance = spent(SpentAllowance.Conveyance),
            leaveTravel = spent(SpentAllowance.LeaveTravel),
            disabledTransport = d(s.disabledTransport),
            transportSystem = d(s.transportSystem),
            area = s.area.filter { d(it.second) > 0 }.map { AreaAllowance(it.first, d(it.second), it.third.toIntOrNull()) },
            mealVouchers = d(s.mealVouchers),
            meals = s.meals.toIntOrNull(),
            employerGifts = d(s.employerGifts),
        )
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            when (val result = repository.saveAllowances(s.year, body)) {
                is ApiResult.Ok -> {
                    events.changed()
                    _state.update { it.copy(saving = false) }
                    fill(result.value)
                }
                is ApiResult.Failed -> _state.update { it.copy(saving = false, error = result.message) }
            }
        }
    }
}

@Composable
fun AllowancesScreen(onBack: () -> Unit, viewModel: AllowancesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader("Salary allowances", subtitle = TaxYears.label(state.year), onBack = onBack)
        when {
            state.loading -> LoadingState()
            state.notFound -> MessageState(
                "No income for ${TaxYears.label(state.year)}",
                "Upload your Form 16 or enter your salary first, then add the allowances it includes.",
                icon = Icons.Outlined.Payments,
            )
            else -> {
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        "Enter allowances that are part of your gross salary. Finora works out the tax-free part under each year's rules and removes it from your taxable salary.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Finora.Muted,
                    )
                    state.report?.let { Result(it) }
                    Children(state, viewModel)
                    WorkExpenses(state, viewModel)
                    MealsAndGifts(state, viewModel)
                    Transport(state, viewModel)
                    Area(state, viewModel)
                    ErrorText(state.error)
                    Spacer(Modifier.height(8.dp))
                }
                Row(Modifier.navigationBarsPadding().padding(20.dp)) {
                    PrimaryButton("Save and recalculate", Modifier.fillMaxWidth(), loading = state.saving, onClick = viewModel::save)
                }
            }
        }
    }
}

@Composable
private fun Result(report: AllowanceReport) {
    if (report.lines.isEmpty()) return
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tax payable with these", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                Text(rupees(report.taxPayable), style = MaterialTheme.typography.headlineMedium, color = Finora.Text)
            }
            if (report.saving > 0) Tag("Saves ${rupees(report.saving)}")
        }
        Spacer(Modifier.height(12.dp))
        listOfNotNull(report.oldRegime, report.newRegime).forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(regimeLabel(r.regime), style = MaterialTheme.typography.titleSmall, color = Finora.Text, modifier = Modifier.weight(1f))
                if (r.regime == report.recommendedRegime) {
                    Tag("Best")
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    "${rupees(r.taxWithout)} → ${rupees(r.taxWith)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (r.saving > 0) Finora.Mint else Finora.Muted,
                )
            }
            Spacer(Modifier.height(6.dp))
        }
        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Finora.Border)
        KeyValue("Allowances entered", rupees(report.received))
        KeyValue("Tax-free, old regime", rupees(report.exemptOld), Finora.Mint)
        KeyValue("Tax-free, new regime", rupees(report.exemptNew), Finora.Mint)
        Spacer(Modifier.height(10.dp))
        report.lines.forEach { line ->
            Text(line.label, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
            Text(
                "Old ${rupees(line.exemptOld)} · New ${rupees(line.exemptNew)} of ${rupees(line.received)}" +
                    (line.section?.let { " · section $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = Finora.Accent,
            )
            line.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Muted) }
            Spacer(Modifier.height(8.dp))
        }
        report.notes.forEach {
            Text("• $it", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun Children(state: AllowancesUiState, viewModel: AllowancesViewModel) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Children (old regime)")
        Spacer(Modifier.height(10.dp))
        AmountField(state.childrenEducation, { v -> viewModel.edit { copy(childrenEducation = v) } }, "Children education allowance, yearly")
        Spacer(Modifier.height(6.dp))
        SegmentedControl(listOf("1 child", "2 children"), state.educationChildren - 1, { i -> viewModel.edit { copy(educationChildren = i + 1) } })
        Spacer(Modifier.height(12.dp))
        AmountField(state.hostel, { v -> viewModel.edit { copy(hostel = v) } }, "Children hostel allowance, yearly")
        Spacer(Modifier.height(6.dp))
        SegmentedControl(listOf("1 child", "2 children"), state.hostelChildren - 1, { i -> viewModel.edit { copy(hostelChildren = i + 1) } })
    }
}

@Composable
private fun WorkExpenses(state: AllowancesUiState, viewModel: AllowancesViewModel) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Tax-free up to what you spent")
        SpentAllowance.entries.forEach { kind ->
            val value = state.spent[kind] ?: ("" to "")
            Spacer(Modifier.height(12.dp))
            Text(kind.label, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
            Text(kind.hint, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AmountField(value.first, { v -> viewModel.setSpent(kind, received = v) }, "Received", Modifier.weight(1f))
                AmountField(value.second, { v -> viewModel.setSpent(kind, spent = v) }, kind.spentLabel, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MealsAndGifts(state: AllowancesUiState, viewModel: AllowancesViewModel) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Meals and gifts (both regimes)")
        Spacer(Modifier.height(10.dp))
        AmountField(state.mealVouchers, { v -> viewModel.edit { copy(mealVouchers = v) } }, "Meal card or vouchers, yearly",
            supporting = "Food during working hours, at office or through vouchers usable only at eating places.")
        Spacer(Modifier.height(6.dp))
        AmountField(state.meals, { v -> viewModel.edit { copy(meals = v.filter(Char::isDigit)) } }, "Meals in the year (optional)",
            supporting = "Blank counts one meal for each of 264 working days.")
        Spacer(Modifier.height(12.dp))
        AmountField(state.employerGifts, { v -> viewModel.edit { copy(employerGifts = v) } }, "Gifts and vouchers from employer, yearly",
            supporting = "Tax-free only if the year's total is below the limit; otherwise all of it is taxable.")
    }
}

@Composable
private fun Transport(state: AllowancesUiState, viewModel: AllowancesViewModel) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Transport")
        Spacer(Modifier.height(10.dp))
        AmountField(state.disabledTransport, { v -> viewModel.edit { copy(disabledTransport = v) } }, "Transport allowance (disabled employee), yearly",
            supporting = "For an employee who is blind, deaf and dumb, or orthopaedically disabled. Both regimes.")
        Spacer(Modifier.height(8.dp))
        AmountField(state.transportSystem, { v -> viewModel.edit { copy(transportSystem = v) } }, "Running allowance, transport staff, yearly",
            supporting = "Railway, airline or bus crew with no daily allowance. Old regime only.")
    }
}

@Composable
private fun Area(state: AllowancesUiState, viewModel: AllowancesViewModel) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Armed forces and remote areas (old regime)")
        Text("Siachen, high altitude, field area, island duty, remote locality and similar allowances.",
            style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
        state.area.forEachIndexed { index, (kind, amount, months) ->
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { KindPicker(kind) { k -> viewModel.editArea(index) { copy(first = k) } } }
                TextButton(onClick = { viewModel.removeArea(index) }) { Text("Remove", color = Finora.Muted) }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AmountField(amount, { v -> viewModel.editArea(index) { copy(second = v) } }, "Received in the year", Modifier.weight(1.4f))
                AmountField(months, { v -> viewModel.editArea(index) { copy(third = v.filter(Char::isDigit).take(2)) } }, "Months", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(12.dp))
        SecondaryButton("Add an allowance", Modifier.fillMaxWidth(), onClick = viewModel::addArea)
    }
}

@Composable
private fun KindPicker(kind: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Chip(AREA_KINDS.firstOrNull { it.first == kind }?.second ?: kind, icon = Icons.Outlined.ExpandMore) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Finora.SurfaceRaised) {
            AREA_KINDS.forEach { (key, label) ->
                DropdownMenuItem(
                    text = { Text(label, color = if (key == kind) Finora.Accent else Finora.Text) },
                    onClick = { open = false; onSelect(key) },
                )
            }
        }
    }
}
