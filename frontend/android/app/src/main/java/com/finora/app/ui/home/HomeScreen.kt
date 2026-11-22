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
import com.finora.app.ui.components.GlowRing
import com.finora.app.ui.components.ListRow
import com.finora.app.ui.components.SecondaryButton
import com.finora.app.ui.theme.softShadow
import androidx.compose.ui.text.style.TextAlign
import com.finora.app.ui.components.LoadingState
import com.finora.app.ui.components.MessageState
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.QuickAction
import com.finora.app.ui.components.RoundIconButton
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.Tag
import com.finora.app.ui.components.YearPicker
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.tour.TourTarget
import com.finora.app.ui.tour.tourTarget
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
            Avatar(state.name, onAccount, Modifier.tourTarget(TourTarget.Account))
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
                    modifier = Modifier.tourTarget(TourTarget.Hero),
                )
                Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth().tourTarget(TourTarget.QuickActions), horizontalArrangement = Arrangement.SpaceBetween) {
                    QuickAction(Icons.Outlined.UploadFile, "Form 16", onForm16)
                    QuickAction(Icons.Outlined.Add, "Add bill", onAddBill)
                    QuickAction(Icons.Outlined.Tune, "Income", onIncome)
                    QuickAction(Icons.Outlined.Lightbulb, "Ideas", onIdeas)
                }
                Spacer(Modifier.height(20.dp))
                GlassCard(Modifier.fillMaxWidth().tourTarget(TourTarget.RecentBills)) {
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
private fun Avatar(name: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val initials = name?.split(" ")?.filter { it.isNotBlank() }?.take(2)?.joinToString("") { it.take(1).uppercase() }
    Box(
        modifier
            .size(46.dp)
            .softShadow(46.dp, 4.dp)
            .clip(CircleShape)
            .background(Finora.SurfaceRaised)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials?.ifBlank { null } ?: "F", style = MaterialTheme.typography.titleSmall, color = Finora.AccentSoft)
    }
}

/** The regime decision is the product: which regime to pick and what it saves in the ring, both taxes side by side below. */
@Composable
private fun HeroCard(
    year: String,
    report: SavingsReport?,
    hidden: Boolean,
    onToggleHidden: () -> Unit,
    onYear: (String) -> Unit,
    onForm16: () -> Unit,
    onIncome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (report != null) "Your best tax regime" else "Old or new regime?",
                style = MaterialTheme.typography.labelSmall,
                color = Finora.Muted,
                modifier = Modifier.weight(1f),
            )
            YearPicker(year, onYear)
        }
        Spacer(Modifier.height(22.dp))
        if (report == null) {
            GlowRing {
                Text("Find the regime", style = MaterialTheme.typography.titleMedium, color = Finora.Text)
                Text("that costs you less", style = MaterialTheme.typography.titleMedium, color = Finora.Text)
                Spacer(Modifier.height(6.dp))
                Text("Both regimes, every deduction", style = MaterialTheme.typography.bodySmall, color = Finora.AccentSoft)
            }
            Spacer(Modifier.height(22.dp))
            Text(
                "Upload your Form 16 or enter your salary. We compare both regimes with every deduction you qualify for.",
                style = MaterialTheme.typography.bodyMedium,
                color = Finora.Muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryButton("Upload Form 16", Modifier.weight(1f), onClick = onForm16)
                SecondaryButton("Enter manually", Modifier.weight(1f), onClick = onIncome)
            }
        } else {
            val newTax = report.withInvoices.newRegime.totalTaxLiability
            val oldTax = report.withInvoices.oldRegime.totalTaxLiability
            val bestIsNew = report.recommendedRegime == "NEW"
            val gap = (if (bestIsNew) oldTax else newTax) - report.bestTaxWithInvoices
            Box {
                GlowRing {
                    Text(regimeLabel(report.recommendedRegime), style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        rupees(if (gap > 0) gap else report.bestTaxWithInvoices, hidden),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Finora.Text,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (gap > 0) "saved this year" else "tax in either regime",
                        style = MaterialTheme.typography.labelMedium,
                        color = Finora.AccentSoft,
                        textAlign = TextAlign.Center,
                    )
                }
                Column(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 6.dp, y = 4.dp)
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(if (Finora.palette.dark) Finora.SurfaceRaised else Finora.Text)
                        .clickable(onClick = onToggleHidden),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val onPill = if (Finora.palette.dark) Finora.Text else Finora.Background
                    Icon(
                        if (hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        null,
                        tint = onPill,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(if (hidden) "Show" else "Hide", style = MaterialTheme.typography.labelSmall, color = onPill)
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RegimeTile("New regime", rupees(newTax, hidden), best = bestIsNew, Modifier.weight(1f))
                RegimeTile("Old regime", rupees(oldTax, hidden), best = !bestIsNew, Modifier.weight(1f))
            }
            if (report.totalSaving > 0) {
                Spacer(Modifier.height(12.dp))
                Tag("Your bills cut ${rupees(report.totalSaving, hidden)} of tax", Finora.Mint)
            }
        }
    }
}

@Composable
private fun RegimeTile(label: String, tax: String, best: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier
            .softShadow(18.dp, 4.dp)
            .clip(Finora.RowShape)
            .background(Finora.Surface)
            .then(if (best) Modifier.border(1.5.dp, Finora.Accent, Finora.RowShape) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
            if (best) {
                Spacer(Modifier.width(6.dp))
                Text("BEST", style = MaterialTheme.typography.labelSmall, color = Finora.OnAccent, modifier = Modifier
                    .clip(Finora.PillShape)
                    .background(Finora.Accent)
                    .padding(horizontal = 6.dp, vertical = 1.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(tax, style = MaterialTheme.typography.titleLarge, color = Finora.Text)
        Text("total tax", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
    }
}
