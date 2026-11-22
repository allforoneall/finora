package com.finora.app.ui.insights

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.InsertChartOutlined
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.data.Remote
import com.finora.app.data.api.SavingsReport
import com.finora.app.data.api.TaxResult
import com.finora.app.data.session.TaxYears
import com.finora.app.ui.components.BarChart
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.GlowRing
import com.finora.app.ui.components.KeyValue
import com.finora.app.ui.components.ListRow
import com.finora.app.ui.components.LoadingState
import com.finora.app.ui.components.MessageState
import com.finora.app.ui.components.ProgressLine
import com.finora.app.ui.components.RoundIconButton
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.SegmentedControl
import com.finora.app.ui.components.Tag
import com.finora.app.ui.components.YearPicker
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.Categories
import com.finora.app.ui.util.regimeLabel
import com.finora.app.ui.util.rupees
import com.finora.app.ui.util.rupeesShort

@Composable
fun InsightsScreen(
    onIdeas: () -> Unit,
    onForm16: () -> Unit,
    onFiling: () -> Unit,
    onAllowances: () -> Unit,
    viewModel: InsightsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val hidden = state.hideAmounts

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Insights") {
            YearPicker(state.year, viewModel::setYear)
            Spacer(Modifier.width(10.dp))
            RoundIconButton(Icons.Outlined.Lightbulb, "Ideas to save", onClick = onIdeas)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            SegmentedControl(listOf("Tax", "Spends"), state.tab, viewModel::setTab)
            Spacer(Modifier.height(16.dp))
            when (val data = state.data) {
                Remote.Loading -> LoadingState()
                is Remote.Failed -> if (data.notFound) {
                    MessageState(
                        "No income for ${TaxYears.label(state.year)}",
                        "Upload your Form 16 for this year to see your tax and savings, or switch to another year at the top.",
                        icon = Icons.Outlined.InsertChartOutlined,
                        action = "Upload Form 16",
                        onAction = onForm16,
                    )
                } else {
                    MessageState("Couldn't load insights", data.message, action = "Try again", onAction = viewModel::retry)
                }
                is Remote.Ready -> if (state.tab == 0) {
                    TaxTab(data.value.report, hidden, onFiling, onAllowances)
                } else {
                    SpendsTab(data.value, state.selectedMonth, hidden, viewModel::selectMonth)
                }
            }
            Spacer(Modifier.height(120.dp))
        }
    }
}

@Composable
private fun TaxTab(report: SavingsReport, hidden: Boolean, onFiling: () -> Unit, onAllowances: () -> Unit) {
    val comparison = report.withInvoices
    val best = if (comparison.recommendedRegime == "OLD") comparison.oldRegime else comparison.newRegime
    val max = maxOf(comparison.oldRegime.totalTaxLiability, comparison.newRegime.totalTaxLiability, 1.0)

    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        GlowRing(size = 180.dp) {
            Text("Tax payable", style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
            Spacer(Modifier.height(4.dp))
            Text(rupees(best.totalTaxLiability, hidden), style = MaterialTheme.typography.headlineSmall, color = Finora.Text)
            Text(regimeLabel(comparison.recommendedRegime), style = MaterialTheme.typography.labelMedium, color = Finora.AccentSoft)
        }
    }
    Spacer(Modifier.height(20.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        listOf(comparison.oldRegime, comparison.newRegime).forEach { result ->
            val recommended = result.regime == comparison.recommendedRegime
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(regimeLabel(result.regime), style = MaterialTheme.typography.titleSmall, color = Finora.Text, modifier = Modifier.weight(1f))
                if (recommended) {
                    Tag("Best")
                    Spacer(Modifier.width(8.dp))
                }
                Text(rupees(result.totalTaxLiability, hidden), style = MaterialTheme.typography.titleSmall, color = if (recommended) Finora.Mint else Finora.Muted)
            }
            Spacer(Modifier.height(8.dp))
            ProgressLine((result.totalTaxLiability / max).toFloat())
            Spacer(Modifier.height(14.dp))
        }
        if (comparison.savingsByChoosingRecommended > 0) {
            Text(
                "Choosing the ${regimeLabel(comparison.recommendedRegime).lowercase()} saves ${rupees(comparison.savingsByChoosingRecommended, hidden)}.",
                style = MaterialTheme.typography.bodySmall,
                color = Finora.Muted,
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        ListRow(
            icon = Icons.Outlined.Description,
            title = "Which ITR form to file",
            subtitle = "Form suggestion, documents, arrears relief",
            amount = "",
            onClick = onFiling,
        )
        ListRow(
            icon = Icons.Outlined.Payments,
            title = "Tax-free salary allowances",
            subtitle = "Children, meals, uniform, LTA, travel, armed forces",
            amount = "",
            onClick = onAllowances,
        )
    }
    Spacer(Modifier.height(16.dp))
    Breakdown(best, hidden)
    if (report.sections.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle("Deductions used (old regime)")
            Spacer(Modifier.height(12.dp))
            report.sections.forEach { section ->
                Row {
                    Column(Modifier.weight(1f)) {
                        Text(section.title, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                        if (section.section != null) Text("Section ${section.section}", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                    }
                    Text(
                        rupees(section.counted, hidden) + (section.limit?.let { " / " + rupees(it, hidden) } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = Finora.Text,
                    )
                }
                Spacer(Modifier.height(8.dp))
                val limit = section.limit
                ProgressLine(if (limit != null && limit > 0) (section.counted / limit).toFloat() else if (section.counted > 0) 1f else 0f)
                Spacer(Modifier.height(14.dp))
            }
        }
    }
    Notes(report.notes)
}

@Composable
private fun Breakdown(result: TaxResult, hidden: Boolean) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("How it adds up · ${regimeLabel(result.regime)}")
        Spacer(Modifier.height(8.dp))
        KeyValue("Gross salary", rupees(result.grossSalary, hidden))
        KeyValue("Exemptions", "-" + rupees(result.exemptions, hidden))
        KeyValue("Standard deduction", "-" + rupees(result.standardDeduction, hidden))
        KeyValue("Deductions (Chapter VI-A)", "-" + rupees(result.chapterViaDeductions, hidden))
        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Finora.Border)
        KeyValue("Taxable income", rupees(result.taxableIncome, hidden))
        KeyValue("Tax incl. cess", rupees(result.totalTaxLiability, hidden))
        KeyValue("TDS already paid", rupees(result.tds, hidden))
        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Finora.Border)
        val balance = result.balance
        KeyValue(
            if (balance >= 0) "Still to pay" else "Refund due",
            rupees(kotlin.math.abs(balance), hidden),
            valueColor = if (balance > 0) Finora.Negative else Finora.Mint,
        )
    }
}

@Composable
private fun SpendsTab(
    data: InsightsData,
    selected: Int?,
    hidden: Boolean,
    onSelect: (Int) -> Unit,
) {
    val report = data.report
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Bills this year", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                Text(rupees(data.monthly.sum(), hidden), style = MaterialTheme.typography.headlineMedium, color = Finora.Text)
            }
        }
        Spacer(Modifier.height(16.dp))
        BarChart(
            labels = TAX_YEAR_MONTHS,
            values = data.monthly,
            selected = selected,
            onSelect = onSelect,
            valueLabel = { rupeesShort(it, hidden) },
        )
        if (report.totalSaving > 0) {
            Spacer(Modifier.height(14.dp))
            Tag("These bills lower your tax by ${rupees(report.totalSaving, hidden)}")
        }
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("What counted")
        Spacer(Modifier.height(4.dp))
        if (report.invoices.isEmpty()) {
            Text("Add bills to see which ones lower your tax.", style = MaterialTheme.typography.bodyMedium, color = Finora.Muted, modifier = Modifier.padding(vertical = 8.dp))
        }
        report.invoices.forEach { outcome ->
            ListRow(
                icon = if (outcome.counted) Icons.Outlined.CheckCircle else Icons.Outlined.RemoveCircleOutline,
                iconTint = if (outcome.counted) Finora.Mint else Finora.Muted,
                title = outcome.seller?.ifBlank { null } ?: Categories.label(outcome.category),
                subtitle = (if (hidden) null else outcome.headline) ?: outcome.reason ?: Categories.label(outcome.category),
                amount = rupees(outcome.amount, hidden),
                caption = outcome.section?.let { "Sec $it" } ?: if (outcome.counted) "Counted" else "Not counted",
                amountColor = if (outcome.counted) Finora.Text else Finora.Muted,
            )
        }
    }
}

@Composable
private fun Notes(notes: List<String>) {
    if (notes.isEmpty()) return
    Spacer(Modifier.height(16.dp))
    notes.forEach {
        Text("• $it", style = MaterialTheme.typography.bodySmall, color = Finora.Muted, modifier = Modifier.padding(vertical = 3.dp))
    }
}
