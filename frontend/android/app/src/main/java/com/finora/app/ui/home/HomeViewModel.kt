package com.finora.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.DataEvents
import com.finora.app.data.FinoraRepository
import com.finora.app.data.Remote
import com.finora.app.data.api.InvoiceView
import com.finora.app.data.api.SavingsReport
import com.finora.app.data.session.SessionStore
import com.finora.app.data.toRemote
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeData(val savings: Remote<SavingsReport>, val invoices: List<InvoiceView>)

data class HomeUiState(
    val year: String,
    val name: String? = null,
    val hideAmounts: Boolean = false,
    val data: Remote<HomeData> = Remote.Loading,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: FinoraRepository,
    private val session: SessionStore,
    events: DataEvents,
) : ViewModel() {

    private val data = MutableStateFlow<Remote<HomeData>>(Remote.Loading)

    val state: StateFlow<HomeUiState> = combine(session.year, session.displayName, session.hideAmounts, data) { year, name, hide, d ->
        HomeUiState(year, name, hide, d)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState(session.year.value))

    init {
        viewModelScope.launch { repository.me() }
        viewModelScope.launch {
            combine(session.year, events.version) { year, _ -> year }.collect { load(it) }
        }
    }

    private suspend fun load(year: String) {
        val cached = homeData(repository.cachedSavings(year)?.toRemote(), repository.cachedInvoices(year)?.toRemote())
        data.value = cached?.takeIf { it is Remote.Ready } ?: Remote.Loading
        val savings = viewModelScope.async { repository.savings(year).toRemote() }
        val invoices = repository.invoices(year).toRemote()
        val fresh = homeData(savings.await(), invoices)!!
        if (fresh is Remote.Ready || data.value !is Remote.Ready) data.value = fresh
    }

    private fun homeData(report: Remote<SavingsReport>?, invoices: Remote<List<InvoiceView>>?): Remote<HomeData>? = when {
        report == null || invoices == null -> null
        report is Remote.Failed && !report.notFound -> report
        invoices is Remote.Failed -> invoices
        else -> Remote.Ready(HomeData(report, (invoices as Remote.Ready).value.sortedByDescending { it.invoiceDate ?: "" }))
    }

    fun retry() = viewModelScope.launch { load(session.year.value) }

    fun setYear(year: String) = viewModelScope.launch { session.setYear(year) }

    fun toggleHidden() = viewModelScope.launch { session.setHideAmounts(!state.value.hideAmounts) }
}
