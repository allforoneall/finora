package com.finora.app.ui.advisor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.finora.app.data.Remote
import android.net.Uri
import com.finora.app.data.api.CasImport
import com.finora.app.data.api.Finances
import com.finora.app.data.api.FundMatch
import com.finora.app.data.api.Holding
import com.finora.app.data.api.Lot
import com.finora.app.data.api.Portfolio
import com.finora.app.data.api.PortfolioView
import com.finora.app.data.toRemote
import com.finora.app.ui.components.AmountField
import com.finora.app.ui.components.Chip
import com.finora.app.ui.components.ErrorText
import com.finora.app.ui.components.FinoraTextField
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.GlowRing
import androidx.compose.foundation.layout.Box
import com.finora.app.ui.components.ListRow
import com.finora.app.ui.components.LoadingState
import com.finora.app.ui.components.MessageState
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.RoundIconButton
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.components.SecondaryButton
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.SegmentedControl
import com.finora.app.ui.components.Tag
import com.finora.app.ui.components.ToggleRow
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.prettyDate
import com.finora.app.ui.util.rupees
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import javax.inject.Inject

data class PortfolioUiState(
    val view: Remote<PortfolioView> = Remote.Loading,
    val saving: Boolean = false,
    val refreshing: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val searching: Boolean = false,
    val funds: List<FundMatch> = emptyList(),
    val searchError: String? = null,
    val cas: CasState = CasState(),
)

/** A CAS being read: [locked] once the PDF turned out to need a password; [preview] is what it found. */
data class CasState(
    val file: Uri? = null,
    val locked: Boolean = false,
    val password: String = "",
    val reading: Boolean = false,
    val preview: CasImport? = null,
    val error: String? = null,
)

@HiltViewModel
class PortfolioViewModel @Inject constructor(private val repository: FinoraRepository) : ViewModel() {

    private val _state = MutableStateFlow(PortfolioUiState())
    val state: StateFlow<PortfolioUiState> = _state
    private var search: Job? = null

    init { load() }

    fun load() = viewModelScope.launch {
        repository.cachedPortfolio()?.toRemote()?.let { cached -> if (cached is Remote.Ready) _state.update { it.copy(view = cached) } }
        val fresh = repository.portfolio().toRemote()
        if (fresh is Remote.Ready || _state.value.view !is Remote.Ready) _state.update { it.copy(view = fresh) }
    }

    private val current: Portfolio get() = (_state.value.view as? Remote.Ready)?.value?.portfolio ?: Portfolio()

    /** Saves and reports whether it worked, so the editor only closes on success. */
    private suspend fun save(portfolio: Portfolio, done: String): Boolean {
        _state.update { it.copy(saving = true, error = null, message = null) }
        return when (val result = repository.savePortfolio(portfolio)) {
            is ApiResult.Ok -> { _state.update { it.copy(saving = false, view = Remote.Ready(result.value), message = done) }; true }
            is ApiResult.Failed -> { _state.update { it.copy(saving = false, error = result.message) }; false }
        }
    }

    fun saveHolding(holding: Holding, onSaved: () -> Unit) = viewModelScope.launch {
        val holdings = current.holdings
        val next = if (holdings.any { it.id == holding.id }) holdings.map { if (it.id == holding.id) holding else it } else holdings + holding
        if (save(current.copy(holdings = next), "Saved ${holding.name}.")) onSaved()
    }

    fun deleteHolding(id: String, onDone: () -> Unit) = viewModelScope.launch {
        if (save(current.copy(holdings = current.holdings.filterNot { it.id == id }), "Removed.")) onDone()
    }

    fun saveFinances(finances: Finances, onSaved: () -> Unit) = viewModelScope.launch {
        if (save(current.copy(finances = finances), "Saved your details.")) onSaved()
    }

    fun refreshPrices() = viewModelScope.launch {
        _state.update { it.copy(refreshing = true, error = null, message = null) }
        when (val result = repository.refreshPrices()) {
            is ApiResult.Ok -> _state.update {
                val r = result.value
                val missed = if (r.notFound.isEmpty()) "" else " Not found: ${r.notFound.joinToString()}."
                it.copy(refreshing = false, view = Remote.Ready(r.portfolio),
                    message = if (r.updated == 0) "No funds with an AMFI code to update.$missed" else "Updated ${r.updated} fund price${if (r.updated == 1) "" else "s"} from AMFI.$missed")
            }
            is ApiResult.Failed -> _state.update { it.copy(refreshing = false, error = result.message) }
        }
    }

    fun searchFunds(query: String) {
        search?.cancel()
        if (query.trim().length < 3) {
            _state.update { it.copy(funds = emptyList(), searching = false, searchError = null) }
            return
        }
        search = viewModelScope.launch {
            delay(350)
            _state.update { it.copy(searching = true, searchError = null) }
            when (val result = repository.searchFunds(query)) {
                is ApiResult.Ok -> _state.update { it.copy(searching = false, funds = result.value,
                    searchError = if (result.value.isEmpty()) "No fund matches. Check the spelling or enter it yourself." else null) }
                is ApiResult.Failed -> _state.update { it.copy(searching = false, funds = emptyList(), searchError = result.message) }
            }
        }
    }

    fun clearSearch() = _state.update { it.copy(funds = emptyList(), searchError = null) }

    fun pickCas(uri: Uri) {
        _state.update { it.copy(cas = CasState(file = uri)) }
        readCas()
    }

    fun setCasPassword(value: String) = _state.update { it.copy(cas = it.cas.copy(password = value, error = null)) }

    fun readCas() = viewModelScope.launch {
        val cas = _state.value.cas
        val file = cas.file ?: return@launch
        _state.update { it.copy(cas = cas.copy(reading = true, error = null)) }
        when (val result = repository.importCas(file, cas.password)) {
            is ApiResult.Ok -> _state.update { it.copy(cas = it.cas.copy(reading = false, locked = false, preview = result.value)) }
            is ApiResult.Failed -> _state.update {
                val firstAsk = result.needsPdfPassword && cas.password.isBlank()
                it.copy(cas = it.cas.copy(reading = false, locked = it.cas.locked || result.needsPdfPassword,
                    error = if (firstAsk) null else result.message))
            }
        }
    }

    fun cancelCas() = _state.update { it.copy(cas = CasState()) }

    /** True when saving [imported] would replace a holding the user already has. */
    fun replaces(imported: Holding): Boolean = current.holdings.any { sameFund(it, imported) }

    fun confirmCas(onDone: () -> Unit) = viewModelScope.launch {
        val imported = _state.value.cas.preview?.holdings.orEmpty()
        if (imported.isEmpty()) return@launch
        val kept = current.holdings.filterNot { existing -> imported.any { sameFund(existing, it) } }
        val count = imported.size
        if (save(current.copy(holdings = kept + imported), "Imported $count fund${if (count == 1) "" else "s"} from your CAS.")) {
            cancelCas()
            onDone()
        }
    }

    private fun sameFund(a: Holding, b: Holding) = a.id == b.id || (a.amfiCode != null && a.amfiCode == b.amfiCode)
}

private sealed interface PortfolioMode {
    data object List : PortfolioMode
    data class Edit(val holding: Holding?) : PortfolioMode
    data object Details : PortfolioMode
    data object Import : PortfolioMode
}

@Composable
fun PortfolioScreen(onBack: () -> Unit, viewModel: PortfolioViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf<PortfolioMode>(PortfolioMode.List) }
    BackHandler(enabled = mode != PortfolioMode.List) { mode = PortfolioMode.List; viewModel.clearSearch(); viewModel.cancelCas() }
    val toList = { mode = PortfolioMode.List; viewModel.clearSearch(); viewModel.cancelCas() }

    when (val m = mode) {
        PortfolioMode.Import -> CasImportScreen(state.cas, viewModel, saving = state.saving, saveError = state.error, onClose = toList)
        is PortfolioMode.Edit -> HoldingEditor(m.holding, state, viewModel, onClose = toList)
        PortfolioMode.Details -> FinancesEditor(
            (state.view as? Remote.Ready)?.value?.portfolio?.finances ?: Finances(), state,
            onSave = { viewModel.saveFinances(it, toList) }, onClose = toList,
        )
        PortfolioMode.List -> Column(Modifier.fillMaxSize()) {
            ScreenHeader("My portfolio", subtitle = "Kept encrypted; only you can see it", onBack = onBack) {
                RoundIconButton(Icons.Outlined.Refresh, "Refresh fund prices", onClick = viewModel::refreshPrices)
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (val v = state.view) {
                    Remote.Loading -> LoadingState()
                    is Remote.Failed -> MessageState("Couldn't load your portfolio", v.message, action = "Try again", onAction = { viewModel.load() })
                    is Remote.Ready -> PortfolioList(v.value, state, onEdit = { mode = PortfolioMode.Edit(it) },
                        onAdd = { mode = PortfolioMode.Edit(null) }, onImport = { mode = PortfolioMode.Import },
                        onDetails = { mode = PortfolioMode.Details })
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun PortfolioList(
    view: PortfolioView,
    state: PortfolioUiState,
    onEdit: (Holding) -> Unit,
    onAdd: () -> Unit,
    onImport: () -> Unit,
    onDetails: () -> Unit,
) {
    if (state.refreshing) LoadingState(Modifier.height(60.dp))
    state.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Mint) }
    ErrorText(state.error)

    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        GlowRing {
            Text("Total value", style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
            Spacer(Modifier.height(4.dp))
            Text(rupees(view.value), style = MaterialTheme.typography.headlineSmall, color = Finora.Text)
            val cost = view.portfolio.holdings.sumOf { it.cost }
            if (cost > 0) {
                val gain = view.value - cost
                Spacer(Modifier.height(4.dp))
                Text(
                    "${if (gain >= 0) "Up" else "Down"} ${rupees(kotlin.math.abs(gain))}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (gain >= 0) Finora.AccentSoft else Finora.Negative,
                )
                Text("on ${rupees(cost)} invested", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            }
        }
    }

    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Holdings") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Import CAS", icon = Icons.Outlined.UploadFile, onClick = onImport)
                Chip("Add", icon = Icons.Outlined.Add, onClick = onAdd)
            }
        }
        Spacer(Modifier.height(4.dp))
        if (view.portfolio.holdings.isEmpty()) {
            Text(
                "Import your mutual funds from a CAS statement, or add each fund or share you own with the dates and prices you bought at.",
                style = MaterialTheme.typography.bodyMedium,
                color = Finora.Muted,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        view.portfolio.holdings.forEach { h ->
            ListRow(
                icon = if (h.kind == "STOCK") Icons.AutoMirrored.Outlined.ShowChart else Icons.Outlined.PieChart,
                title = h.name,
                subtitle = "${kindLabel(h.kind)} · ${trim(h.units)} units" + (if (h.keep == true) " · keep" else ""),
                amount = rupees(h.value),
                caption = priceTag(h.priceSource) + prettyDate(h.priceAsOf),
                onClick = { onEdit(h) },
            )
        }
    }

    GlassCard(Modifier.fillMaxWidth(), onClick = onDetails) {
        SectionTitle("Your situation") { Chip("Edit", onClick = onDetails) }
        val f = view.portfolio.finances
        Spacer(Modifier.height(4.dp))
        Line("Monthly expenses", f.monthlyExpenses?.let { rupees(it) } ?: "Not set")
        Line("Emergency savings", f.emergencyFund?.let { rupees(it) } ?: "Not set")
        Line("Comfort with risk", when (f.risk) { "LOW" -> "Low"; "HIGH" -> "High"; "MODERATE" -> "Moderate"; else -> "Not set" })
        Line("Tax slab", f.slabRatePercent?.let { percent(it) } ?: "From your tax profile")
    }

    WarningsCard(view.warnings)
    SourcesCard(view.sources)
}

internal fun priceTag(source: String?): String = when (source) {
    "AMFI" -> "AMFI "
    "STATEMENT" -> "CAS "
    else -> ""
}

internal fun trim(value: Double): String =
    if (value == Math.floor(value)) value.toLong().toString() else String.format(java.util.Locale.ENGLISH, "%.3f", value).trimEnd('0').trimEnd('.')

private fun num(value: Double?): String = value?.let(::trim) ?: ""

private data class LotForm(val units: String = "", val price: String = "", val date: String = "", val fmv2018: String = "")

@Composable
private fun HoldingEditor(existing: Holding?, state: PortfolioUiState, viewModel: PortfolioViewModel, onClose: () -> Unit) {
    var kind by remember { mutableStateOf(existing?.kind ?: "EQUITY_FUND") }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var symbol by remember { mutableStateOf(existing?.symbol ?: "") }
    var amfiCode by remember { mutableStateOf(existing?.amfiCode) }
    var price by remember { mutableStateOf(num(existing?.currentPrice)) }
    var priceAsOf by remember { mutableStateOf(existing?.priceAsOf ?: LocalDate.now().toString()) }
    var priceSource by remember { mutableStateOf(existing?.priceSource ?: "MANUAL") }
    var exitLoad by remember { mutableStateOf(num(existing?.exitLoadPercent)) }
    var exitDays by remember { mutableStateOf(existing?.exitLoadDays?.toString() ?: "") }
    var keep by remember { mutableStateOf(existing?.keep == true) }
    var lots by remember {
        mutableStateOf(existing?.lots?.map { LotForm(num(it.units), num(it.price), it.date, num(it.fmv2018)) } ?: listOf(LotForm()))
    }
    var query by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var pickDateFor by remember { mutableStateOf<Int?>(null) }

    fun build(): Holding? {
        val p = price.toDoubleOrNull()
        val parsedLots = lots.filter { it.units.isNotBlank() || it.price.isNotBlank() }.map { l ->
            val units = l.units.toDoubleOrNull()
            val cost = l.price.toDoubleOrNull()
            if (units == null || units <= 0 || cost == null || cost < 0 || l.date.isBlank()) return null.also { problem = "Each purchase needs units, the price paid and a date." }
            Lot(units, cost, l.date, l.fmv2018.toDoubleOrNull())
        }
        problem = when {
            name.isBlank() -> "Enter the name."
            p == null || p < 0 -> "Enter today's price per unit."
            parsedLots.isEmpty() -> "Add at least one purchase."
            else -> null
        }
        if (problem != null) return null
        return Holding(
            id = existing?.id ?: UUID.randomUUID().toString().take(12),
            kind = kind, name = name.trim(), symbol = symbol.trim().ifBlank { null }, amfiCode = amfiCode,
            currentPrice = p!!, priceAsOf = priceAsOf, priceSource = priceSource,
            exitLoadPercent = exitLoad.toDoubleOrNull()?.takeIf { isFund(kind) },
            exitLoadDays = exitDays.toIntOrNull()?.takeIf { isFund(kind) },
            keep = keep, lots = parsedLots,
        )
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (existing == null) "Add holding" else "Edit holding", onBack = onClose) {
            if (existing != null) RoundIconButton(Icons.Outlined.Delete, "Remove") { viewModel.deleteHolding(existing.id, onClose) }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Type", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HOLDING_KINDS.forEach { k ->
                    if (k == kind) Tag(kindLabel(k)) else Chip(kindLabel(k), onClick = { kind = k })
                }
            }

            if (isFund(kind)) {
                FinoraTextField(
                    query, { query = it; viewModel.searchFunds(it) }, "Search AMFI by fund name",
                    trailing = { androidx.compose.material3.Icon(Icons.Outlined.Search, null, tint = Finora.Muted) },
                    supporting = if (amfiCode != null) "Linked to AMFI scheme $amfiCode; prices can refresh automatically." else "Fills in the name and the latest NAV.",
                )
                if (state.searching) LoadingState(Modifier.height(50.dp))
                state.searchError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Warning) }
                state.funds.take(8).forEach { fund ->
                    ListRow(
                        icon = Icons.Outlined.PieChart,
                        title = fund.name,
                        subtitle = fund.name.substringAfter(" - ", "").ifBlank { fund.category ?: kindLabel(fund.kind) },
                        amount = "₹" + trim(fund.nav),
                        caption = prettyDate(fund.date),
                        onClick = {
                            name = fund.name; amfiCode = fund.code; price = trim(fund.nav)
                            priceAsOf = fund.date ?: LocalDate.now().toString(); priceSource = "AMFI"
                            if (isFund(fund.kind) || fund.kind.endsWith("ETF")) kind = fund.kind
                            query = ""; viewModel.clearSearch()
                        },
                    )
                }
            }

            FinoraTextField(name, { name = it }, "Name")
            if (kind == "STOCK" || kind.endsWith("ETF")) FinoraTextField(symbol, { symbol = it.uppercase().take(20) }, "NSE symbol (optional)")
            FinoraTextField(
                price, { v -> price = v.filter { it.isDigit() || it == '.' }; priceSource = "MANUAL"; priceAsOf = LocalDate.now().toString() },
                "Price per unit today", keyboardType = KeyboardType.Decimal, prefix = "₹ ",
                supporting = when (priceSource) {
                    "AMFI" -> "From AMFI, NAV of ${prettyDate(priceAsOf)}"
                    "STATEMENT" -> "From your CAS, NAV of ${prettyDate(priceAsOf)}"
                    else -> "Entered by you on ${prettyDate(priceAsOf)}"
                },
            )
            if (isFund(kind)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FinoraTextField(exitLoad, { v -> exitLoad = v.filter { it.isDigit() || it == '.' } }, "Exit load %",
                        Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                    FinoraTextField(exitDays, { v -> exitDays = v.filter(Char::isDigit).take(4) }, "If sold within days",
                        Modifier.weight(1f), keyboardType = KeyboardType.Number)
                }
            }
            ToggleRow("I want to keep this", "Plans sell it only if nothing else covers the need.", keep) { keep = it }

            SectionTitle("Purchases") { Chip("Add", icon = Icons.Outlined.Add, onClick = { lots = lots + LotForm() }) }
            lots.forEachIndexed { i, lot ->
                GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Purchase ${i + 1}", style = MaterialTheme.typography.titleSmall, color = Finora.Text, modifier = Modifier.weight(1f))
                        if (lots.size > 1) Chip("Remove", onClick = { lots = lots.filterIndexed { j, _ -> j != i } })
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FinoraTextField(lot.units, { v -> lots = lots.edit(i) { copy(units = v.filter { it.isDigit() || it == '.' }) } },
                            "Units", Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                        FinoraTextField(lot.price, { v -> lots = lots.edit(i) { copy(price = v.filter { it.isDigit() || it == '.' }) } },
                            "Price paid", Modifier.weight(1f), keyboardType = KeyboardType.Decimal, prefix = "₹")
                    }
                    Spacer(Modifier.height(8.dp))
                    ListRow(Icons.Outlined.CalendarMonth, "Bought on", if (lot.date.isBlank()) "Tap to choose" else prettyDate(lot.date), "",
                        onClick = { pickDateFor = i })
                    if (kind != "DEBT_FUND" && lot.date.isNotBlank() && lot.date <= "2018-01-31") {
                        FinoraTextField(lot.fmv2018, { v -> lots = lots.edit(i) { copy(fmv2018 = v.filter { it.isDigit() || it == '.' }) } },
                            "Price on 31 Jan 2018 (optional)", keyboardType = KeyboardType.Decimal, prefix = "₹",
                            supporting = "Gains before this date aren't taxed.")
                    }
                }
            }
            ErrorText(problem ?: state.error)
            Spacer(Modifier.height(12.dp))
        }
        Row(Modifier.navigationBarsPadding().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Cancel", Modifier.weight(1f), onClick = onClose)
            PrimaryButton("Save", Modifier.weight(1.4f), loading = state.saving) { build()?.let { viewModel.saveHolding(it, onClose) } }
        }
    }

    pickDateFor?.let { index ->
        LotDatePicker(lots.getOrNull(index)?.date, onPick = { d -> lots = lots.edit(index) { copy(date = d) } }, onDismiss = { pickDateFor = null })
    }
}

private fun <T> List<T>.edit(index: Int, change: T.() -> T): List<T> = mapIndexed { i, v -> if (i == index) v.change() else v }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LotDatePicker(current: String?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val initial = current?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val today = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                onDismiss()
            }) { Text("OK", color = Finora.Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Finora.Text) } },
    ) { DatePicker(pickerState) }
}

private val SLABS = listOf<Double?>(null, 0.0, 5.0, 10.0, 15.0, 20.0, 30.0)

@Composable
private fun FinancesEditor(initial: Finances, state: PortfolioUiState, onSave: (Finances) -> Unit, onClose: () -> Unit) {
    var income by remember { mutableStateOf(num(initial.monthlyIncome)) }
    var expenses by remember { mutableStateOf(num(initial.monthlyExpenses)) }
    var emergency by remember { mutableStateOf(num(initial.emergencyFund)) }
    var emis by remember { mutableStateOf(num(initial.existingEmis)) }
    var risk by remember { mutableStateOf(initial.risk) }
    var slab by remember { mutableStateOf(initial.slabRatePercent) }
    var ltcg by remember { mutableStateOf(num(initial.ltcgBookedThisYear)) }
    var brokerage by remember { mutableStateOf(num(initial.brokeragePerOrder)) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Your situation", subtitle = "All optional; plans say what they assume", onBack = onClose)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AmountField(income, { income = it }, "Take-home pay a month")
            AmountField(expenses, { expenses = it }, "Spending a month", supporting = "Used to size a 6-month emergency fund.")
            AmountField(emergency, { emergency = it }, "Emergency savings", supporting = "Cash, savings account or liquid funds kept for emergencies.")
            AmountField(emis, { emis = it }, "EMIs you already pay a month")
            Text("How much fall can you live with?", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
            SegmentedControl(listOf("Low", "Moderate", "High"), when (risk) { "LOW" -> 0; "HIGH" -> 2; "MODERATE" -> 1; else -> -1 },
                { risk = listOf("LOW", "MODERATE", "HIGH")[it] })
            Text("Your income-tax slab", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SLABS.forEach { s ->
                    val label = s?.let { percent(it) } ?: "Work it out"
                    if (s == slab) Tag(label) else Chip(label, onClick = { slab = s })
                }
            }
            Text("\"Work it out\" uses the income in your tax profile.", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            AmountField(ltcg, { ltcg = it }, "Equity long-term gains already booked this year",
                supporting = "Uses up part of the ₹1.25 lakh tax-free limit.")
            AmountField(brokerage, { brokerage = it }, "Brokerage per sell order", supporting = "Zero for most discount brokers on delivery.")
            ErrorText(state.error)
            Spacer(Modifier.height(12.dp))
        }
        Row(Modifier.navigationBarsPadding().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Cancel", Modifier.weight(1f), onClick = onClose)
            PrimaryButton("Save", Modifier.weight(1.4f), loading = state.saving) {
                onSave(
                    initial.copy(
                        monthlyIncome = income.toDoubleOrNull(), monthlyExpenses = expenses.toDoubleOrNull(),
                        emergencyFund = emergency.toDoubleOrNull(), existingEmis = emis.toDoubleOrNull(), risk = risk,
                        slabRatePercent = slab, ltcgBookedThisYear = ltcg.toDoubleOrNull(), brokeragePerOrder = brokerage.toDoubleOrNull(),
                    )
                )
            }
        }
    }
}
