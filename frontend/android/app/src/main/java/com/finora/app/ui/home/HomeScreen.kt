package com.finora.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.data.Remote
import com.finora.app.data.api.SavingsReport
import com.finora.app.data.session.TaxYears
import com.finora.app.ui.components.Chip
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.ListRow
import com.finora.app.ui.components.LoadingState
import com.finora.app.ui.components.MessageState
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.QuickAction
import com.finora.app.ui.components.RoundIconButton
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.Tag
import com.finora.app.ui.components.YearPicker
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.Categories
import com.finora.app.ui.util.greeting
import com.finora.app.ui.util.prettyDate
import com.finora.app.ui.util.regimeLabel
import com.finora.app.ui.util.rupees

@Composable
fun HomeScreen(
    onForm16: () -> Unit,
    onAddBill: () -> Unit,
    onIncome: () -> Unit,
    onIdeas: () -> Unit,
    onAllBills: () -> Unit,
    onAccount: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(state.name, onAccount)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${greeting()}!", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                Text(state.name ?: "Welcome", style = MaterialTheme.typography.titleMedium, color = Finora.Text, maxLines = 1)
            }
            RoundIconButton(Icons.Outlined.Lightbulb, "Ideas to save", onClick = onIdeas)
        }
        Spacer(Modifier.height(20.dp))

        when (val data = state.data) {
            Remote.Loading -> LoadingState()
            is Remote.Failed -> MessageState("Couldn't load your data", data.message, action = "Try again", onAction = viewModel::retry)
            is Remote.Ready -> {
                HeroCard(
                    year = state.year,
                    report = (data.value.savings as? Remote.Ready)?.value,
                    hidden = state.hideAmounts,
                    onToggleHidden = viewModel::toggleHidden,
                    onYear = viewModel::setYear,
                    onForm16 = onForm16,
                    onIncome = onIncome,
                )
                Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    QuickAction(Icons.Outlined.UploadFile, "Form 16", onForm16)
                    QuickAction(Icons.Outlined.Add, "Add bill", onAddBill)
                    QuickAction(Icons.Outlined.Tune, "Income", onIncome)
                    QuickAction(Icons.Outlined.Lightbulb, "Ideas", onIdeas)
                }
                Spacer(Modifier.height(20.dp))
                GlassCard(Modifier.fillMaxWidth()) {
                    SectionTitle("Recent bills") { Chip("All", onClick = onAllBills) }
                    Spacer(Modifier.height(8.dp))
                    val bills = data.value.invoices
                    if (bills.isEmpty()) {
                        Text(
                            "No bills for ${TaxYears.label(state.year)} yet. Add insurance, rent, tuition or donation receipts to lower your tax.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Finora.Muted,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    } else {
                        bills.take(4).forEach { bill ->
                            ListRow(
                                icon = Categories.icon(bill.category),
                                title = bill.seller?.ifBlank { null } ?: Categories.label(bill.category),
                                subtitle = prettyDate(bill.invoiceDate),
                                amount = rupees(bill.amount, state.hideAmounts),
                                caption = Categories.label(bill.category),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(120.dp))
    }
}

@Composable
private fun Avatar(name: String?, onClick: () -> Unit) {
    val initials = name?.split(" ")?.filter { it.isNotBlank() }?.take(2)?.joinToString("") { it.take(1).uppercase() }
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Finora.Deep, Finora.SurfaceRaised)))
            .border(1.dp, Finora.Mint.copy(alpha = 0.5f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials?.ifBlank { null } ?: "F", style = MaterialTheme.typography.titleSmall, color = Finora.Text)
    }
}

/** The main number, styled like the wallet card in the reference: layered cards behind a glass panel. */
@Composable
private fun HeroCard(
    year: String,
    report: SavingsReport?,
    hidden: Boolean,
    onToggleHidden: () -> Unit,
    onYear: (String) -> Unit,
    onForm16: () -> Unit,
    onIncome: () -> Unit,
) {
    Box(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 26.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF7C6CF2), Color(0xFFE66BB4)))),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .offset(y = 12.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF2BC6E8), Finora.Mint))),
        )
        GlassCard(
            Modifier
                .fillMaxWidth()
                .padding(top = 26.dp),
            brush = Finora.heroBrush,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (report != null) "Estimated tax" else "Get started",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Finora.Text.copy(alpha = 0.75f),
                    modifier = Modifier.weight(1f),
                )
                YearPicker(year, onYear)
            }
            Spacer(Modifier.height(10.dp))
            if (report == null) {
                Text("Add your income", style = MaterialTheme.typography.headlineMedium, color = Finora.Text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Upload your Form 16 or enter your salary to see your tax under both regimes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Finora.Text.copy(alpha = 0.7f),
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Upload Form 16", Modifier.weight(1f), onClick = onForm16)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(Finora.PillShape)
                            .border(1.dp, Finora.Mint.copy(alpha = 0.6f), Finora.PillShape)
                            .clickable(onClick = onIncome),
                        contentAlignment = Alignment.Center,
                    ) { Text("Enter manually", style = MaterialTheme.typography.labelLarge, color = Finora.Mint) }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(rupees(report.bestTaxWithInvoices, hidden), style = MaterialTheme.typography.displaySmall, color = Finora.Text)
                    Spacer(Modifier.width(10.dp))
                    Icon(
                        if (hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        if (hidden) "Show amounts" else "Hide amounts",
                        tint = Finora.Text,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onToggleHidden)
                            .padding(6.dp)
                            .size(22.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tag("${regimeLabel(report.recommendedRegime)} is cheaper")
                    Spacer(Modifier.width(8.dp))
                    if (report.totalSaving > 0) {
                        Tag("Bills save ${rupees(report.totalSaving, hidden)}", Finora.MintSoft)
                    }
                }
                val other = if (report.recommendedRegime == "NEW") report.withInvoices.oldRegime else report.withInvoices.newRegime
                val gap = other.totalTaxLiability - report.bestTaxWithInvoices
                if (gap > 0) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "${rupees(gap, hidden)} less than the ${regimeLabel(other.regime).lowercase()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Finora.Text.copy(alpha = 0.7f),
                    )
                }
            }
        }
    }
}
