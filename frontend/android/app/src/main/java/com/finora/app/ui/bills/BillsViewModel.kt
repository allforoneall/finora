package com.finora.app.ui.bills

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.ApiResult
import com.finora.app.data.DataEvents
import com.finora.app.data.FinoraRepository
import com.finora.app.data.Remote
import com.finora.app.data.api.ExtractedInvoice
import com.finora.app.data.api.InvoiceOutcome
import com.finora.app.data.api.InvoiceRequest
import com.finora.app.data.api.InvoiceView
import com.finora.app.data.api.SavingsReport
import com.finora.app.data.session.SessionStore
import com.finora.app.data.session.TaxYears
import com.finora.app.data.toRemote
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BillsUiState(
    val year: String,
    val hideAmounts: Boolean = false,
    val bills: Remote<List<InvoiceView>> = Remote.Loading,
    val error: String? = null,
    /** Tax effect of each saved bill, by bill id. Empty when the year has no Form 16 yet. */
    val outcomes: Map<Long, InvoiceOutcome> = emptyMap(),
)

@HiltViewModel
class BillsViewModel @Inject constructor(
    private val repository: FinoraRepository,
    private val session: SessionStore,
    private val events: DataEvents,
) : ViewModel() {

    private val bills = MutableStateFlow<Remote<List<InvoiceView>>>(Remote.Loading)
    private val error = MutableStateFlow<String?>(null)
    private val outcomes = MutableStateFlow<Map<Long, InvoiceOutcome>>(emptyMap())

    val state: StateFlow<BillsUiState> =
        combine(session.year, session.hideAmounts, bills, error, outcomes) { year, hide, b, e, o ->
            BillsUiState(year, hide, b, e, o)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, BillsUiState(session.year.value))

    init {
        viewModelScope.launch {
            combine(session.year, events.version) { year, _ -> year }.collect { load(it) }
        }
    }

    private suspend fun load(year: String) {
        val cached = repository.cachedInvoices(year)?.toRemote()?.let(::sorted)
        bills.value = cached?.takeIf { it is Remote.Ready } ?: Remote.Loading
        outcomes.value = outcomesOf(repository.cachedSavings(year))
        val report = viewModelScope.async { repository.savings(year) }
        val fresh = sorted(repository.invoices(year).toRemote())
        if (fresh is Remote.Ready || bills.value !is Remote.Ready) bills.value = fresh
        val savings = report.await()
        if (savings is ApiResult.Ok || (savings as ApiResult.Failed).notFound) outcomes.value = outcomesOf(savings)
    }

    private fun sorted(r: Remote<List<InvoiceView>>) =
        if (r is Remote.Ready) Remote.Ready(r.value.sortedByDescending { it.invoiceDate ?: "" }) else r

    private fun outcomesOf(report: ApiResult<SavingsReport>?): Map<Long, InvoiceOutcome> =
        (report as? ApiResult.Ok)?.value?.invoices
            ?.mapNotNull { outcome -> outcome.id?.let { it to outcome } }?.toMap()
            ?: emptyMap()

    fun retry() = viewModelScope.launch { load(session.year.value) }

    fun setYear(year: String) = viewModelScope.launch { session.setYear(year) }

    fun delete(bill: InvoiceView) = viewModelScope.launch {
        when (val result = repository.deleteInvoice(bill.year, bill.id)) {
            is ApiResult.Ok -> {
                bills.update { b -> if (b is Remote.Ready) Remote.Ready(b.value.filterNot { it.id == bill.id }) else b }
                events.changed()
            }
            is ApiResult.Failed -> error.value = result.message
        }
    }

    fun clearError() { error.value = null }
}

data class BillForm(
    val category: String = "HEALTH_INSURANCE_SELF",
    val seller: String = "",
    val sellerGstin: String = "",
    val invoiceNumber: String = "",
    val invoiceDate: String = "",
    val amount: String = "",
    val gstAmount: String = "",
    val digital: Boolean = true,
    val declaredToEmployer: Boolean = false,
    val donationPercent: Int = 50,
    val donationCapped: Boolean = true,
    val note: String = "",
    /** Rent is entered per month; the bill amount is monthly rent times months. */
    val rentMonthly: String = "",
    val rentMonths: Int = 12,
    /** Whether the rented home is in a 50% HRA city; null until known. */
    val rentMetro: Boolean? = null,
    /** Home-loan interest: sanction date, yyyy-mm-dd, and whether it is a repair loan. */
    val loanSanctionedOn: String = "",
    val repairLoan: Boolean = false,
    /** Dependant with a disability of 80% or more. */
    val severeDisability: Boolean = false,
) {
    val rent: Boolean get() = category == "RENT"

    /** The amount the bill is saved with. */
    val total: Double?
        get() = if (rent) rentMonthly.toDoubleOrNull()?.let { it * rentMonths } else amount.toDoubleOrNull()
}

data class AddBillUiState(
    val year: String,
    val form: BillForm = BillForm(),
    val extracted: ExtractedInvoice? = null,
    /** Set when the year was changed to match the bill date, to tell the user why. */
    val yearNote: String? = null,
    val pdf: Uri? = null,
    /** The chosen PDF is password protected; [pdfPassword] is asked for only then. */
    val pdfLocked: Boolean = false,
    val pdfPassword: String = "",
    val reading: Boolean = false,
    val saving: Boolean = false,
    val warnings: List<String> = emptyList(),
    val lowConfidence: Set<String> = emptySet(),
    val error: String? = null,
    val saved: Boolean = false,
    /** What the bill would do for the user's tax, worked out by the server as the form changes. */
    val benefit: InvoiceOutcome? = null,
    val checkingBenefit: Boolean = false,
    /** Set when changing a saved bill rather than adding one. */
    val editingId: Long? = null,
    /** The year the bill being edited was saved under, which may differ from [year] after a date change. */
    val savedYear: String? = null,
    val loadingBill: Boolean = false,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddBillViewModel @Inject constructor(
    private val repository: FinoraRepository,
    private val session: SessionStore,
    private val events: DataEvents,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val editYear: String? = savedState["year"]
    private val editId: Long? = savedState.get<String>("id")?.toLongOrNull()

    private val _state = MutableStateFlow(
        AddBillUiState(
            year = editYear ?: session.year.value,
            editingId = editId,
            savedYear = editYear,
            loadingBill = editId != null,
        ),
    )
    val state: StateFlow<AddBillUiState> = _state

    private val previewInput = MutableStateFlow<Pair<String, InvoiceRequest>?>(null)

    init {
        if (editYear != null && editId != null) loadBill(editYear, editId)
        viewModelScope.launch {
            previewInput.debounce(400).distinctUntilChanged().mapLatest { input ->
                if (input == null) return@mapLatest null
                _state.update { it.copy(checkingBenefit = true) }
                (repository.previewInvoice(input.first, input.second) as? ApiResult.Ok)?.value
            }.collect { outcome -> _state.update { it.copy(benefit = outcome, checkingBenefit = false) } }
        }
        loadCity(_state.value.year)
    }

    private fun loadBill(year: String, id: Long) = viewModelScope.launch {
        when (val result = repository.invoices(year)) {
            is ApiResult.Ok -> {
                val bill = result.value.firstOrNull { it.id == id }
                _state.update {
                    if (bill == null) it.copy(loadingBill = false, error = "This bill no longer exists.")
                    else it.copy(loadingBill = false, form = formOf(bill).copy(rentMetro = it.form.rentMetro))
                }
                refreshBenefit()
            }
            is ApiResult.Failed -> _state.update { it.copy(loadingBill = false, error = result.message) }
        }
    }

    /** Rent was saved as monthly rent × months in the note; that is split back out so it can be edited. */
    private fun formOf(bill: InvoiceView): BillForm {
        val rentNote = Regex("^Rent ([\\d.]+) × (\\d+) months$").find(bill.note.orEmpty())
        val rent = bill.category == "RENT"
        return BillForm(
            category = bill.category,
            seller = bill.seller.orEmpty(),
            sellerGstin = bill.sellerGstin.orEmpty(),
            invoiceNumber = bill.invoiceNumber.orEmpty(),
            invoiceDate = bill.invoiceDate.orEmpty(),
            amount = plain(bill.amount),
            gstAmount = bill.gstAmount?.let(::plain).orEmpty(),
            digital = bill.paymentMode != "CASH",
            declaredToEmployer = bill.declaredToEmployer,
            donationPercent = bill.donationPercent ?: 50,
            donationCapped = bill.donationCapped,
            note = if (rentNote != null) "" else bill.note.orEmpty(),
            rentMonthly = if (rent) rentNote?.groupValues?.get(1) ?: plain(bill.amount) else "",
            rentMonths = if (rent) rentNote?.groupValues?.get(2)?.toIntOrNull() ?: 1 else 12,
            loanSanctionedOn = bill.loanSanctionedOn.orEmpty(),
            repairLoan = bill.repairLoan,
            severeDisability = bill.severeDisability,
        )
    }

    fun edit(change: BillForm.() -> BillForm) {
        _state.update { it.copy(form = it.form.change(), error = null) }
        refreshBenefit()
    }

    fun setPassword(value: String) = _state.update { it.copy(pdfPassword = value, error = null) }

    fun setYear(year: String) {
        _state.update { it.copy(year = year, yearNote = null, error = null) }
        loadCity(year)
        refreshBenefit()
    }

    private fun loadCity(year: String) = viewModelScope.launch {
        val metro = (repository.profile(year) as? ApiResult.Ok)?.value?.profile?.metro ?: return@launch
        _state.update { if (it.form.rentMetro == null) it.copy(form = it.form.copy(rentMetro = metro)) else it }
        refreshBenefit()
    }

    private fun refreshBenefit() {
        val s = _state.value
        previewInput.value = request(s)?.let { s.year to it }
        if (previewInput.value == null) _state.update { it.copy(benefit = null) }
    }

    /** Also moves the bill to the tax year its date falls in. */
    fun setDate(date: String) {
        edit { copy(invoiceDate = date) }
        followDate(date)
    }

    private fun followDate(date: String?) {
        val year = date?.let(TaxYears::forDate) ?: return
        if (year == _state.value.year) return
        _state.update { it.copy(year = year, yearNote = "Set to ${TaxYears.label(year)} to match the bill date.") }
        loadCity(year)
        refreshBenefit()
    }

    /** Tries the PDF without a password first; asks for one only if the PDF is locked. */
    fun readPdf(uri: Uri) {
        _state.update { it.copy(pdf = uri, pdfLocked = false, pdfPassword = "") }
        extract(null)
    }

    fun unlockPdf() {
        if (_state.value.pdfPassword.isBlank()) {
            _state.update { it.copy(error = "Enter the PDF password.") }
            return
        }
        extract(_state.value.pdfPassword)
    }

    fun cancelPdf() = _state.update { it.copy(pdf = null, pdfLocked = false, pdfPassword = "", error = null) }

    private fun extract(password: String?) {
        val uri = _state.value.pdf ?: return
        _state.update { it.copy(reading = true, error = null, warnings = emptyList()) }
        viewModelScope.launch {
            when (val result = repository.extractInvoice(uri, password)) {
                is ApiResult.Failed -> _state.update {
                    if (result.needsPdfPassword) {
                        it.copy(reading = false, pdfLocked = true, error = if (password == null) null else result.message)
                    } else {
                        it.copy(reading = false, error = result.message)
                    }
                }
                is ApiResult.Ok -> {
                    val d = result.value
                    val low = buildSet {
                        if (d.seller.confidence in 0.01..0.6) add("seller")
                        if (d.amount.confidence in 0.01..0.6) add("amount")
                        if (d.invoiceDate.confidence in 0.01..0.6) add("date")
                        if (d.category.confidence in 0.01..0.6) add("category")
                    }
                    _state.update { s ->
                        s.copy(
                            reading = false,
                            pdf = null,
                            pdfLocked = false,
                            pdfPassword = "",
                            warnings = d.warnings,
                            lowConfidence = low,
                            extracted = ExtractedInvoice(d.category.value, d.amount.value, d.gstAmount.value, d.invoiceDate.value),
                            form = s.form.copy(
                                category = d.category.value ?: s.form.category,
                                seller = d.seller.value ?: s.form.seller,
                                sellerGstin = d.sellerGstin.value ?: s.form.sellerGstin,
                                invoiceNumber = d.invoiceNumber.value ?: s.form.invoiceNumber,
                                invoiceDate = d.invoiceDate.value ?: s.form.invoiceDate,
                                amount = d.amount.value?.let(::plain) ?: s.form.amount,
                                gstAmount = d.gstAmount.value?.let(::plain) ?: s.form.gstAmount,
                            ).let { f ->
                                if (f.rent && d.amount.value != null) f.copy(rentMonthly = plain(d.amount.value), rentMonths = 1) else f
                            },
                        )
                    }
                    followDate(d.invoiceDate.value)
                    refreshBenefit()
                }
            }
        }
    }

    fun save() {
        val s = _state.value
        val f = s.form
        val problem = when {
            f.rent && (f.rentMonthly.toDoubleOrNull() ?: 0.0) <= 0 -> "Enter the rent you pay each month."
            (f.total ?: 0.0) <= 0 -> "Enter the amount paid."
            f.invoiceDate.isNotBlank() && !Regex("\\d{4}-\\d{2}-\\d{2}").matches(f.invoiceDate) -> "Date must look like 2025-01-31."
            else -> null
        }
        val request = request(s)
        if (problem != null || request == null) {
            _state.update { it.copy(error = problem ?: "Enter the amount paid.") }
            return
        }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val result = if (s.editingId != null && s.savedYear != null) {
                repository.updateInvoice(s.savedYear, s.editingId, request, toYear = s.year)
            } else {
                repository.addInvoice(s.year, request)
            }
            when (result) {
                is ApiResult.Ok -> {
                    session.setYear(s.year)
                    events.changed()
                    _state.update { it.copy(saving = false, saved = true) }
                }
                is ApiResult.Failed -> _state.update { it.copy(saving = false, error = result.message) }
            }
        }
    }

    private fun request(s: AddBillUiState): InvoiceRequest? {
        val f = s.form
        val amount = f.total?.takeIf { it > 0 } ?: return null
        val donation = f.category == "DONATION"
        val rentNote = if (f.rent && f.rentMonths > 1) "Rent ${plain(f.rentMonthly.toDouble())} × ${f.rentMonths} months" else null
        return InvoiceRequest(
            category = f.category,
            seller = f.seller.trim().ifBlank { null },
            sellerGstin = f.sellerGstin.trim().uppercase().ifBlank { null },
            invoiceNumber = f.invoiceNumber.trim().ifBlank { null },
            invoiceDate = f.invoiceDate.takeIf { Regex("\\d{4}-\\d{2}-\\d{2}").matches(it) },
            amount = amount,
            gstAmount = f.gstAmount.toDoubleOrNull(),
            paymentMode = if (f.digital) "DIGITAL" else "CASH",
            declaredToEmployer = f.declaredToEmployer,
            donationPercent = if (donation) f.donationPercent else null,
            donationCapped = if (donation) f.donationCapped else null,
            note = f.note.trim().ifBlank { null } ?: rentNote,
            extracted = s.extracted,
            rentMetro = if (f.rent) f.rentMetro else null,
            loanSanctionedOn = f.loanSanctionedOn.takeIf { f.category == "HOME_LOAN_INTEREST" && it.isNotBlank() },
            repairLoan = if (f.category == "HOME_LOAN_INTEREST") f.repairLoan else null,
            severeDisability = if (f.category == "DISABLED_DEPENDENT") f.severeDisability else null,
        )
    }

    private fun plain(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
}
