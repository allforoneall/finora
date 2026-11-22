package com.finora.app.ui.bills

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.finora.app.ui.components.DonutChart
import com.finora.app.ui.components.DonutPalette
import com.finora.app.ui.components.DonutSlice
import kotlin.math.roundToInt
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.data.Remote
import com.finora.app.data.api.InvoiceView
import com.finora.app.data.session.TaxYears
import com.finora.app.ui.components.AmountField
import com.finora.app.ui.components.Chip
import com.finora.app.ui.components.ErrorText
import com.finora.app.ui.components.FinoraTextField
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.ListRow
import com.finora.app.ui.components.LoadingState
import com.finora.app.ui.components.MessageState
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.RoundIconButton
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.components.SecondaryButton
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.SegmentedControl
import com.finora.app.ui.components.TaxYearChooser
import com.finora.app.ui.components.ToggleRow
import com.finora.app.ui.components.YearPicker
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.Categories
import com.finora.app.ui.util.hraMetroText
import com.finora.app.ui.util.prettyDate
import com.finora.app.ui.util.rupees
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun BillsScreen(onAdd: () -> Unit, onEdit: (InvoiceView) -> Unit, viewModel: BillsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<InvoiceView?>(null) }
    var showing by remember { mutableStateOf<InvoiceView?>(null) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Bills", subtitle = "Receipts that can lower your tax") {
            RoundIconButton(Icons.Outlined.Add, "Add bill", highlighted = true, onClick = onAdd)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Row { YearPicker(state.year, viewModel::setYear) }
            Spacer(Modifier.height(14.dp))
            ErrorText(state.error)
            when (val bills = state.bills) {
                Remote.Loading -> LoadingState()
                is Remote.Failed -> MessageState("Couldn't load bills", bills.message, action = "Try again", onAction = viewModel::retry)
                is Remote.Ready -> if (bills.value.isEmpty()) {
                    MessageState(
                        "No bills for ${TaxYears.label(state.year)}",
                        "Health insurance, life insurance, tuition fees, rent, NPS, home-loan interest and donations can all lower your tax.",
                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                        action = "Add a bill",
                        onAction = onAdd,
                    )
                } else {
                    SpendingDonut(bills.value, state.year, state.hideAmounts)
                    Spacer(Modifier.height(14.dp))
                    GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                        bills.value.forEach { bill ->
                            val outcome = state.outcomes[bill.id]
                            ListRow(
                                icon = Categories.icon(bill.category),
                                title = bill.seller?.ifBlank { null } ?: Categories.label(bill.category),
                                subtitle = "${Categories.label(bill.category)} · ${prettyDate(bill.invoiceDate)}",
                                amount = rupees(bill.amount, state.hideAmounts),
                                caption = if (bill.declaredToEmployer) "In Form 16" else bill.paymentMode?.lowercase()?.replaceFirstChar { it.uppercase() },
                                onClick = if (outcome != null) ({ showing = bill }) else ({ onEdit(bill) }),
                                trailing = {
                                    Row {
                                        IconButton(onClick = { onEdit(bill) }, modifier = Modifier.size(40.dp)) {
                                            Icon(Icons.Outlined.Edit, "Edit", tint = Finora.Muted, modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = { pendingDelete = bill }, modifier = Modifier.size(40.dp)) {
                                            Icon(Icons.Outlined.DeleteOutline, "Delete", tint = Finora.Muted, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                },
                            )
                            outcome?.headline?.let { headline ->
                                Text(
                                    if (state.hideAmounts) outcome.section?.let { "Section $it" } ?: headline else headline,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = benefitColor(outcome),
                                    modifier = Modifier.padding(start = 64.dp, bottom = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(120.dp))
        }
    }

    pendingDelete?.let { bill ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = Finora.SurfaceRaised,
            title = { Text("Delete this bill?") },
            text = { Text("${bill.seller ?: Categories.label(bill.category)} · ${rupees(bill.amount)}") },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(bill); pendingDelete = null }) { Text("Delete", color = Finora.Negative) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel", color = Finora.Text) } },
        )
    }

    val shown = showing
    val outcome = shown?.let { state.outcomes[it.id] }
    if (shown != null && outcome != null) {
        val bill = shown
        AlertDialog(
            onDismissRequest = { showing = null },
            containerColor = Finora.SurfaceRaised,
            title = { Text("${bill.seller?.ifBlank { null } ?: Categories.label(bill.category)} · ${rupees(bill.amount, state.hideAmounts)}") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { BenefitBody(outcome, state.hideAmounts) } },
            confirmButton = { TextButton(onClick = { showing = null }) { Text("Close", color = Finora.Accent) } },
            dismissButton = {
                TextButton(onClick = { showing = null; onEdit(bill) }) { Text("Edit bill", color = Finora.Text) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBillScreen(onBack: () -> Unit, viewModel: AddBillViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val form = state.form
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.readPdf(uri)
    }
    var dateTarget by remember { mutableStateOf<DateTarget?>(null) }

    LaunchedEffect(state.saved) { if (state.saved) onBack() }

    Column(Modifier.fillMaxSize().imePadding()) {
        val editing = state.editingId != null
        ScreenHeader(if (editing) "Edit bill" else "Add bill", subtitle = TaxYears.label(state.year), onBack = onBack)
        if (state.loadingBill) {
            Column(Modifier.weight(1f)) { LoadingState() }
        } else Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle("Which year is this bill for?")
            TaxYearChooser(state.year, viewModel::setYear, Modifier.fillMaxWidth())
            Text(
                state.yearNote ?: "It follows the bill date automatically; tap a year to change it.",
                style = MaterialTheme.typography.bodySmall,
                color = if (state.yearNote != null) Finora.Accent else Finora.Muted,
            )

            if (!editing) GlassCard(Modifier.fillMaxWidth()) {
                Text("Have the PDF?", style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                Text(
                    "Finora reads the seller, amount, GST and date. Check them before saving. The PDF is not stored.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Finora.Muted,
                )
                Spacer(Modifier.height(12.dp))
                if (state.pdfLocked) {
                    FinoraTextField(
                        state.pdfPassword, viewModel::setPassword, "This PDF is locked – enter its password", password = true,
                        supporting = "Used once and never stored.",
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton("Cancel", Modifier.weight(1f), onClick = viewModel::cancelPdf)
                        PrimaryButton("Unlock and read", Modifier.weight(1.4f), loading = state.reading, onClick = viewModel::unlockPdf)
                    }
                } else {
                    PrimaryButton("Read from PDF", Modifier.fillMaxWidth(), loading = state.reading) {
                        picker.launch(arrayOf("application/pdf"))
                    }
                }
                state.warnings.forEach {
                    Text("• $it", style = MaterialTheme.typography.bodySmall, color = Finora.Warning, modifier = Modifier.padding(top = 6.dp))
                }
            }

            CategoryPicker(form.category) { c -> viewModel.edit { copy(category = c) } }
            if ("category" in state.lowConfidence) LowConfidence()
            FinoraTextField(form.seller, { v -> viewModel.edit { copy(seller = v) } }, "Seller or insurer")
            if (form.rent) {
                AmountField(form.rentMonthly, { v -> viewModel.edit { copy(rentMonthly = v) } }, "Rent per month",
                    supporting = if ("amount" in state.lowConfidence) "Please double-check this amount" else null)
                Text("Months of rent on this bill", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
                val months = listOf(1, 3, 6, 12)
                SegmentedControl(months.map { if (it == 1) "1 month" else "$it months" }, months.indexOf(form.rentMonths).coerceAtLeast(0),
                    { i -> viewModel.edit { copy(rentMonths = months[i]) } })
                form.total?.let {
                    Text("Total rent counted: ${rupees(it)}", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                }
                Text("Where is the rented home?", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
                SegmentedControl(listOf("Metro city", "Other city"), if (form.rentMetro == false) 1 else 0,
                    { i -> viewModel.edit { copy(rentMetro = i == 0) } })
                Text(
                    if (form.rentMetro == null) "Pick one: in ${hraMetroText(state.year)} up to 50% of basic pay is tax-free as HRA; elsewhere 40%."
                    else "Metro for ${TaxYears.label(state.year)} means ${hraMetroText(state.year)} (50% of basic pay); anywhere else is 40%.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (form.rentMetro == null) Finora.Warning else Finora.Muted,
                )
            } else if (Categories.interest(form.category)) {
                AmountField(form.amount, { v -> viewModel.edit { copy(amount = v) } }, "Interest earned this year",
                    supporting = "From the bank's interest certificate or passbook.")
            } else {
                AmountField(form.amount, { v -> viewModel.edit { copy(amount = v) } }, "Amount paid (incl. GST)",
                    supporting = if ("amount" in state.lowConfidence) "Please double-check this amount" else null)
                AmountField(form.gstAmount, { v -> viewModel.edit { copy(gstAmount = v) } }, "GST included (optional)")
            }
            if (form.category == "HOME_LOAN_INTEREST") {
                ListRow(
                    icon = Icons.Outlined.CalendarMonth,
                    title = if (form.loanSanctionedOn.isBlank()) "Pick the loan sanction date" else prettyDate(form.loanSanctionedOn),
                    subtitle = "Loan sanction date · decides 80EE / 80EEA",
                    amount = "",
                    onClick = { dateTarget = DateTarget.LOAN },
                )
                ToggleRow("Loan is for repairs or renovation", "Repair loans are limited to ₹30,000 of interest a year.", form.repairLoan) { v ->
                    viewModel.edit { copy(repairLoan = v) }
                }
            }
            if (form.category == "DISABLED_DEPENDENT") {
                ToggleRow("Disability is 80% or more", "Raises the flat deduction from ₹75,000 to ₹1,25,000.", form.severeDisability) { v ->
                    viewModel.edit { copy(severeDisability = v) }
                }
            }
            ListRow(
                icon = Icons.Outlined.CalendarMonth,
                title = if (form.invoiceDate.isBlank()) "Pick the bill date" else prettyDate(form.invoiceDate),
                subtitle = if ("date" in state.lowConfidence) "Please double-check this date" else "Bill date",
                amount = "",
                onClick = { dateTarget = DateTarget.BILL },
            )
            FinoraTextField(form.invoiceNumber, { v -> viewModel.edit { copy(invoiceNumber = v) } }, "Invoice or receipt number (optional)")
            FinoraTextField(form.sellerGstin, { v -> viewModel.edit { copy(sellerGstin = v) } }, "Seller GSTIN (optional)")

            Text("Paid by", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
            SegmentedControl(listOf("Digital", "Cash"), if (form.digital) 0 else 1, { i -> viewModel.edit { copy(digital = i == 0) } })
            if (form.category == "DONATION") {
                Text("Deduction rate", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
                SegmentedControl(listOf("50%", "100%"), if (form.donationPercent == 100) 1 else 0, { i -> viewModel.edit { copy(donationPercent = if (i == 1) 100 else 50) } })
                ToggleRow("10% income limit applies", "Most trusts are capped; PM CARES and some funds are not.", form.donationCapped) { v ->
                    viewModel.edit { copy(donationCapped = v) }
                }
            }
            ToggleRow("Already in my Form 16", "Turn on if your employer already counted this, so it isn't counted twice.", form.declaredToEmployer) { v ->
                viewModel.edit { copy(declaredToEmployer = v) }
            }
            if (form.category == "OTHER") {
                Text(
                    "GST on ordinary purchases (phones, clothes, groceries) does not reduce income tax. The bill is kept but not counted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Finora.Warning,
                )
            }
            BenefitCard(state.benefit, state.checkingBenefit, hidden = false)
            ErrorText(state.error)
        }
        Row(Modifier.navigationBarsPadding().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Cancel", Modifier.weight(1f), onClick = onBack)
            PrimaryButton(if (editing) "Save changes" else "Save bill", Modifier.weight(1.4f), loading = state.saving,
                enabled = !state.loadingBill, onClick = viewModel::save)
        }
    }

    dateTarget?.let { target ->
        val current = if (target == DateTarget.BILL) form.invoiceDate else form.loanSanctionedOn
        val initial = runCatching { LocalDate.parse(current) }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { dateTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        if (target == DateTarget.BILL) viewModel.setDate(date) else viewModel.edit { copy(loanSanctionedOn = date) }
                    }
                    dateTarget = null
                }) { Text("OK", color = Finora.Accent) }
            },
            dismissButton = { TextButton(onClick = { dateTarget = null }) { Text("Cancel", color = Finora.Text) } },
        ) { DatePicker(pickerState) }
    }
}

private enum class DateTarget { BILL, LOAN }

@Composable
private fun CategoryPicker(selected: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text("What is this bill for?", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
        Spacer(Modifier.height(8.dp))
        Box {
            ListRow(
                icon = Categories.icon(selected),
                title = Categories.label(selected),
                subtitle = "Tap to change",
                amount = "",
                onClick = { open = true },
                trailing = { Icon(Icons.Outlined.ExpandMore, null, tint = Finora.Muted) },
            )
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = Finora.SurfaceRaised,
            title = { Text("What is this bill for?", color = Finora.Text) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Categories.ALL.forEach { c ->
                        DropdownMenuItem(
                            leadingIcon = { Icon(Categories.icon(c), null, tint = Finora.Accent) },
                            text = { Text(Categories.label(c), color = if (c == selected) Finora.Accent else Finora.Text) },
                            onClick = { open = false; onSelect(c) },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Cancel", color = Finora.Accent) } },
        )
    }
}

/** Where the year's money went, by category. The five biggest get their own slice; the rest are grouped. */
@Composable
private fun SpendingDonut(bills: List<InvoiceView>, year: String, hidden: Boolean) {
    val byCategory = bills.groupBy { it.category }
        .map { (category, list) -> category to list.sumOf { it.amount } }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
    if (byCategory.isEmpty()) return
    val top = byCategory.take(5)
    val rest = byCategory.drop(5).sumOf { it.second }
    val slices = top.mapIndexed { i, (category, amount) -> DonutSlice(Categories.label(category), amount, DonutPalette[i]) } +
        if (rest > 0) listOf(DonutSlice("Everything else", rest, DonutPalette.last())) else emptyList()
    val total = byCategory.sumOf { it.second }

    GlassCard(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DonutChart(slices, caption = "Spent in ${TaxYears.label(year)}", value = rupees(total, hidden))
        }
        Spacer(Modifier.height(18.dp))
        SectionTitle("Spending categories")
        Spacer(Modifier.height(6.dp))
        slices.forEach { slice ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(Finora.RowShape)
                    .background(Finora.Input)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(slice.color))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(slice.label, style = MaterialTheme.typography.bodySmall, color = Finora.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(rupees(slice.value, hidden), style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                }
                Text("${(slice.value / total * 100).roundToInt()}%", style = MaterialTheme.typography.titleSmall, color = Finora.Text)
            }
        }
    }
}

@Composable
private fun LowConfidence() {
    Row { Chip("Read with low confidence – please check", icon = Icons.Outlined.DocumentScanner) }
}
