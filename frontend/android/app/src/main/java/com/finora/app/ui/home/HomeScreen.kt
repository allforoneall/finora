package com.finora.app.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.finora.app.ui.components.IconBadge
import androidx.compose.foundation.pager.rememberPagerState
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
import com.finora.app.ui.components.YearToggle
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
                Column(Modifier.fillMaxWidth().tourTarget(TourTarget.RecentBills)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("RECENT BILLS", style = MaterialTheme.typography.labelSmall, color = Finora.Muted, modifier = Modifier.weight(1f))
                        Text(
                            "See all",
                            style = MaterialTheme.typography.labelMedium,
                            color = Finora.AccentSoft,
                            modifier = Modifier.clip(Finora.PillShape).clickable(onClick = onAllBills).padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    val bills = data.value.invoices
                    if (bills.isEmpty()) {
                        GlassCard(Modifier.fillMaxWidth().padding(vertical = 6.dp), onClick = onAddBill) {
                            Text(
                                "No bills for ${TaxYears.label(state.year)} yet. Add insurance, rent, tuition or donation receipts to lower your tax.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Finora.Muted,
                            )
                        }
                    } else {
                        LazyRow(
                            Modifier.bleed(20.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(bills.sortedByDescending { it.id }.take(3), key = { it.id }) { bill ->
                                BillCard(
                                    icon = Categories.icon(bill.category),
                                    title = bill.seller?.ifBlank { null } ?: Categories.label(bill.category),
                                    subtitle = Categories.label(bill.category),
                                    amount = rupees(bill.amount, state.hideAmounts),
                                    date = prettyDate(bill.invoiceDate),
                                    onClick = onAllBills,
                                )
                            }
                            if (bills.size > 3) {
                                item(key = "more") { MoreBillsCard(bills.size - 3, onAllBills) }
                            }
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
        YearToggle(year, onYear)
        Spacer(Modifier.height(if (report == null) 22.dp else 4.dp))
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
            val pages = buildList {
                add(RingPage("Best regime: ${if (bestIsNew) "New" else "Old"}", if (gap > 0) gap else report.bestTaxWithInvoices,
                    if (gap > 0) "saved this year" else "tax in either regime"))
                add(RingPage(if (bestIsNew) "New regime · best" else "New regime", newTax, "total tax"))
                add(RingPage(if (bestIsNew) "Old regime" else "Old regime · best", oldTax, "total tax"))
                if (report.totalSaving > 0) add(RingPage("Your bills cut", report.totalSaving, "off your tax"))
            }
            val pager = rememberPagerState { pages.size }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                HorizontalPager(pager, Modifier.fillMaxWidth()) { i ->
                    val page = pages[i]
                    Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                        GlowRing {
                            Text(page.title, style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
                            Spacer(Modifier.height(4.dp))
                            Text(rupees(page.amount, hidden), style = MaterialTheme.typography.headlineSmall, color = Finora.Text)
                            Spacer(Modifier.height(4.dp))
                            Text(page.caption, style = MaterialTheme.typography.labelMedium, color = Finora.AccentSoft, textAlign = TextAlign.Center)
                        }
                    }
                }
                Box(Modifier.size(210.dp)) {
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
            }
            PagerDots(pages.size, pager.currentPage)
        }
    }
}

/** Lets a horizontal list run under the screen's side padding so cards scroll in from the edge. */
private fun Modifier.bleed(side: Dp) = layout { measurable, constraints ->
    val extra = side.roundToPx() * 2
    val width = constraints.maxWidth + extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}

@Composable
private fun BillCard(icon: ImageVector, title: String, subtitle: String, amount: String, date: String, onClick: () -> Unit) {
    Row(
        Modifier
            .width(250.dp)
            .softShadow(20.dp, 5.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Finora.Surface)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint = Finora.Text, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Finora.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Finora.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(amount, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
            Text(date, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
        }
    }
}

@Composable
private fun MoreBillsCard(more: Int, onClick: () -> Unit) {
    Column(
        Modifier
            .width(120.dp)
            .height(68.dp)
            .softShadow(20.dp, 5.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Finora.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("+$more more", style = MaterialTheme.typography.titleSmall, color = Finora.AccentSoft)
        Text("See all bills", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
    }
}

private class RingPage(val title: String, val amount: Double, val caption: String)

@Composable
private fun PagerDots(count: Int, current: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val width by animateDpAsState(if (i == current) 18.dp else 6.dp, label = "dot")
            val color by animateColorAsState(if (i == current) Finora.Accent else Finora.Muted.copy(alpha = 0.4f), label = "dotColor")
            Box(Modifier.size(width, 6.dp).clip(CircleShape).background(color))
        }
    }
}
