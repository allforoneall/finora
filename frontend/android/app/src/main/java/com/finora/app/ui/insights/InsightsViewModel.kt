package com.finora.app.ui.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.DataEvents
import com.finora.app.data.FinoraRepository
import com.finora.app.data.Remote
import com.finora.app.data.api.InvoiceView
import com.finora.app.data.api.SavingsReport
import com.finora.app.data.session.SessionStore
import com.finora.app.data.session.TaxYears
import com.finora.app.data.toRemote
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class InsightsData(
    val report: SavingsReport,
    /** Bill totals per month of the tax year, April first. */
    val monthly: List<Double>,
)

data class InsightsUiState(
    val year: String,
    val tab: Int = 0,
    val selectedMonth: Int? = null,
    val hideAmounts: Boolean = false,
    val data: Remote<InsightsData> = Remote.Loading,
)

val TAX_YEAR_MONTHS = listOf("Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec", "Jan", "Feb", "Mar")

@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val repository: FinoraRepository,
    private val session: SessionStore,
    events: DataEvents,
) : ViewModel() {

    private val data = MutableStateFlow<Remote<InsightsData>>(Remote.Loading)
    private val tab = MutableStateFlow(0)
    private val month = MutableStateFlow<Int?>(null)

    val state: StateFlow<InsightsUiState> =
        combine(session.year, tab, month, session.hideAmounts, data) { year, t, m, hide, d ->
            InsightsUiState(year, t, m, hide, d)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, InsightsUiState(session.year.value))

    init {
        viewModelScope.launch {
            combine(session.year, events.version) { year, _ -> year }.collect { load(it) }
        }
    }

    private suspend fun load(year: String) {
        data.value = Remote.Loading
        val invoices = viewModelScope.async { repository.invoices(year).toRemote() }
        val report = repository.savings(year).toRemote()
        val bills = invoices.await()
        data.value = when {
            report is Remote.Failed -> report
            bills is Remote.Failed -> bills
            else -> {
                val monthly = monthlyTotals(year, (bills as Remote.Ready).value)
                month.value = monthly.indices.maxByOrNull { monthly[it] }?.takeIf { monthly[it] > 0 }
                Remote.Ready(InsightsData((report as Remote.Ready).value, monthly))
            }
        }
    }

    fun retry() = viewModelScope.launch { load(session.year.value) }
    fun setTab(index: Int) { tab.value = index }
    fun selectMonth(index: Int) { month.value = index }
    fun setYear(year: String) = viewModelScope.launch { session.setYear(year) }

    private fun monthlyTotals(year: String, bills: List<InvoiceView>): List<Double> {
        val start = LocalDate.of(TaxYears.startYear(year), 4, 1)
        val totals = DoubleArray(12)
        bills.forEach { bill ->
            val date = bill.invoiceDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@forEach
            val index = (date.year - start.year) * 12 + date.monthValue - 4
            if (index in 0..11) totals[index] += bill.amount
        }
        return totals.toList()
    }
}
