package com.finora.app.ui.advisor

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.finora.app.data.api.FundingOption
import com.finora.app.data.api.FundingReport
import com.finora.app.data.api.InvestmentPlan
import com.finora.app.data.api.SaleLeg
import com.finora.app.data.api.Strategy
import com.finora.app.data.api.WithdrawalPlan
import com.finora.app.ui.components.BarChart
import com.finora.app.ui.components.Chip
import com.finora.app.ui.components.DonutChart
import com.finora.app.ui.components.DonutPalette
import com.finora.app.ui.components.DonutSlice
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.Tag
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.rupees
import com.finora.app.ui.util.rupeesShort
import java.util.Locale

private val onHero get() = Finora.Text
private val onHeroMuted get() = Finora.Muted

@Composable
private fun Hero(label: String, title: String, summary: String, tag: (@Composable () -> Unit)? = null) {
    GlassCard(Modifier.fillMaxWidth(), hero = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = onHeroMuted, modifier = Modifier.weight(1f))
            tag?.invoke()
        }
        Spacer(Modifier.height(4.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = onHero)
        Spacer(Modifier.height(8.dp))
        Text(summary, style = MaterialTheme.typography.bodyMedium, color = onHeroMuted)
    }
}

@Composable
private fun Legend(color: Color, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Finora.Muted, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
    }
}

// ---- Withdraw ----

@Composable
fun WithdrawalResult(plan: WithdrawalPlan) {
    val best = plan.strategies.firstOrNull { it.id == plan.recommended }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Hero("Withdrawing ${rupees(plan.amount)}", best?.title ?: "Not enough to sell", plan.summary)

        if (best != null && best.grossSale > 0) {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionTitle("Where the sale money goes")
                Spacer(Modifier.height(12.dp))
                val slices = listOf(
                    DonutSlice("Yours after tax", best.afterTax.coerceAtLeast(0.0), DonutPalette[0]),
                    DonutSlice("Tax", best.tax, Finora.Warning),
                    DonutSlice("Exit load", best.exitLoad, DonutPalette[2]),
                    DonutSlice("Charges", best.charges, DonutPalette[5]),
                ).filter { it.value > 0 }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    DonutChart(slices, "Sold", rupeesShort(best.grossSale), diameter = 180.dp)
                }
                Spacer(Modifier.height(12.dp))
                slices.forEach { Legend(it.color, it.label, rupees(it.value)) }
                Spacer(Modifier.height(4.dp))
                Line("Left invested", rupees(best.remainingValue), "of ${rupees(plan.portfolioValue)}")
            }
        }

        ReasonsCard("Why this way", plan.reasons)

        SectionTitle("Ways to raise it")
        plan.strategies.forEach { StrategyCard(it, it.id == plan.recommended, plan.amount) }

        if (plan.retain.isNotEmpty()) {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionTitle("Worth keeping")
                Spacer(Modifier.height(6.dp))
                plan.retain.forEach {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(it.name, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                        Text(it.reason, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                    }
                }
            }
        }
        WarningsCard(plan.warnings)
        SourcesCard(plan.sources)
        DisclaimerNote(plan.disclaimer)
    }
}

@Composable
private fun StrategyCard(s: Strategy, recommended: Boolean, need: Double) {
    var open by remember { mutableStateOf(recommended) }
    GlassCard(Modifier.fillMaxWidth().animateContentSize(), onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.title, style = MaterialTheme.typography.titleMedium, color = Finora.Text, modifier = Modifier.weight(1f))
            when {
                recommended -> Tag("Suggested", Finora.Mint)
                !s.covers -> Tag("Falls short", Finora.Warning)
            }
        }
        if (s.description.isNotBlank()) Text(s.description, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
        Spacer(Modifier.height(6.dp))
        Line("You receive", rupees(s.netReceived), if (!s.covers) "${rupees(need - s.netReceived)} short" else null)
        Line("Tax", rupees(s.tax), valueColor = if (s.tax > 0) Finora.Warning else Finora.Mint)
        Line("Total cost", rupees(s.totalCost), "Tax, exit loads and charges", strong = true)
        if (open) {
            Line("Exit loads", rupees(s.exitLoad))
            Line("STT and charges", rupees(s.charges))
            if (s.shortTermGain != 0.0) Line("Short-term gain", rupees(s.shortTermGain))
            if (s.longTermGain != 0.0) Line("Long-term gain", rupees(s.longTermGain))
            if (s.exemptionUsed > 0) Line("Tax-free limit used", rupees(s.exemptionUsed))
            if (s.lossSetOff > 0) Line("Losses set off", rupees(s.lossSetOff))
            Line("Left invested", rupees(s.remainingValue))
            if (s.legs.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = Finora.Border)
                Spacer(Modifier.height(8.dp))
                Text("What to sell", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
                s.legs.forEach { LegRow(it) }
            }
        } else {
            Text("Tap for details", style = MaterialTheme.typography.bodySmall, color = Finora.AccentSoft)
        }
    }
}

@Composable
fun LegRow(leg: SaleLeg) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row {
            Text(leg.name, style = MaterialTheme.typography.titleSmall, color = Finora.Text, modifier = Modifier.weight(1f))
            Text(rupees(leg.grossSale), style = MaterialTheme.typography.titleSmall, color = Finora.Text)
        }
        val gains = buildList {
            add(if (leg.wholeHolding) "All ${units(leg.units)} units" else "${units(leg.units)} units")
            if (leg.longTermGain != 0.0) add("long-term gain ${rupees(leg.longTermGain)}")
            if (leg.shortTermGain != 0.0) add("short-term gain ${rupees(leg.shortTermGain)}")
            if (leg.exitLoad > 0) add("exit load ${rupees(leg.exitLoad)}")
        }
        Text(gains.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
    }
}

private fun units(value: Double) =
    if (value == Math.floor(value)) value.toLong().toString() else String.format(Locale.ENGLISH, "%.3f", value).trimEnd('0').trimEnd('.')

// ---- Need money ----

private fun shortLabel(option: FundingOption): String = when (option.id) {
    "personal-loan" -> "Personal"
    "loan-against-funds" -> "Pledge MF"
    "loan-against-shares" -> "Pledge shares"
    "sell-funds" -> "Sell MF"
    "sell-stocks" -> "Sell shares"
    "sell-mixed" -> "Sell both"
    "tax-free-plus-loan" -> "Tax-free + loan"
    "half-and-half" -> "Half loan"
    else -> "Other"
}

@Composable
fun FundingResult(report: FundingReport) {
    val best = report.options.firstOrNull { it.id == report.recommended }
    val available = report.options.filter { it.available }
    var selected by remember(report) { mutableStateOf(available.indexOfFirst { it.id == report.recommended }.takeIf { it >= 0 }) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Hero("Raising ${rupees(report.amount)} for ${duration(report.tenureMonths)}", best?.title ?: "No option fits", report.summary,
            tag = best?.let { { Tag(riskLabel(it.risk), riskColor(it.risk)) } })

        if (available.size > 1) {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionTitle("Total you'd pay")
                Text("Interest, fees, tax, exit loads and charges, with no return assumed.", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                Spacer(Modifier.height(12.dp))
                BarChart(
                    labels = available.map(::shortLabel),
                    values = available.map { it.totalPaid.coerceAtLeast(0.0) },
                    selected = selected,
                    onSelect = { selected = it },
                    valueLabel = { rupeesShort(it) },
                )
                selected?.let { i ->
                    available.getOrNull(i)?.let { o ->
                        Spacer(Modifier.height(8.dp))
                        Line(o.title, rupees(o.totalPaid), "In today's money: ${costText(o.costToday)}", strong = true)
                    }
                }
            }
        }

        ReasonsCard("Why", report.reasons)

        SectionTitle("Every option")
        Text(
            "Ranked by cost in today's money, assuming your investments earn a cautious ${percent(report.cautiousReturnPercent)} a year " +
                "(${percent(report.moderateReturnPercent)} at moderate returns shown too).",
            style = MaterialTheme.typography.bodySmall,
            color = Finora.Muted,
        )
        report.options.forEach { FundingCard(it, it.id == report.recommended, report.tenureMonths) }

        WarningsCard(report.warnings)
        SourcesCard(report.sources)
        DisclaimerNote(report.disclaimer)
    }
}

@Composable
private fun FundingCard(o: FundingOption, recommended: Boolean, months: Int) {
    var open by remember { mutableStateOf(recommended) }
    GlassCard(Modifier.fillMaxWidth().animateContentSize(), onClick = { if (o.available) open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(o.title, style = MaterialTheme.typography.titleMedium, color = if (o.available) Finora.Text else Finora.Muted,
                modifier = Modifier.weight(1f))
            when {
                recommended -> Tag("Suggested", Finora.Mint)
                !o.available -> Tag("Not possible", Finora.Muted)
                else -> Tag(riskLabel(o.risk), riskColor(o.risk))
            }
        }
        if (!o.available) {
            Text(o.unavailableReason ?: "Not available with your portfolio.", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            return@GlassCard
        }
        Spacer(Modifier.height(6.dp))
        Line("You get", rupees(o.amountReceived))
        if (o.emi > 0) Line("EMI", "${rupees(o.emi)} × $months", o.ratePercent?.let { "${percent(it)} a year" + if (o.rateAssumed) ", assumed" else "" })
        Line("Total paid", rupees(o.totalPaid), strong = true)
        Line("Cost in today's money", costText(o.costToday), "At moderate returns: ${costText(o.costTodayModerate)}")
        if (open) {
            if (o.borrowed > 0) Line("Borrowed", rupees(o.borrowed))
            if (o.interest > 0) Line("Interest", rupees(o.interest))
            if (o.fees > 0) Line("Processing fee and GST", rupees(o.fees))
            if (o.tax > 0) Line("Capital gains tax", rupees(o.tax), valueColor = Finora.Warning)
            if (o.transactionCosts > 0) Line("Exit loads and charges", rupees(o.transactionCosts))
            if (o.soldValue > 0) Line("Investments sold", rupees(o.soldValue))
            if (o.growthGivenUp > 0) Line("Growth given up", rupees(o.growthGivenUp), "What the sold part might have earned (moderate)")
            if (o.collateral > 0) Line("Pledged as security", rupees(o.collateral),
                o.marginCallFallPercent?.let { "Lender asks for more if it falls about ${percent(it)}" })
            Line("Portfolio at the end", rupees(o.portfolioAtEnd), "At moderate returns")
            o.parts.takeIf { it.size > 1 }?.forEach { Line(it.label, rupees(it.amount)) }
            o.riskNote?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = riskColor(o.risk))
            }
            o.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Muted, modifier = Modifier.padding(top = 4.dp)) }
            if (o.sales.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("What to sell", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
                o.sales.forEach { LegRow(it) }
            }
        } else {
            Text("Tap for details", style = MaterialTheme.typography.bodySmall, color = Finora.AccentSoft)
        }
    }
}

// ---- Invest ----

private fun scenarioLabel(s: String) = when (s) {
    "CONSERVATIVE" -> "Cautious"
    "OPTIMISTIC" -> "Optimistic"
    else -> "Moderate"
}

@Composable
fun InvestmentResult(plan: InvestmentPlan) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Hero("Investing ${rupees(plan.amount)} for ${duration(plan.horizonMonths)}", plan.goal?.ifBlank { null } ?: "Suggested mix", plan.summary,
            tag = { Tag(riskLabel(plan.overallRisk), riskColor(plan.overallRisk)) })

        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle("Suggested mix")
            Spacer(Modifier.height(12.dp))
            val slices = plan.allocation.mapIndexed { i, a -> DonutSlice(a.name, a.amount, DonutPalette[i % DonutPalette.size]) }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                DonutChart(slices, "Investing", rupeesShort(plan.amount), diameter = 180.dp)
            }
            Spacer(Modifier.height(12.dp))
            slices.forEachIndexed { i, s -> Legend(s.color, "${s.label} · ${percent(plan.allocation[i].percent)}", rupees(s.value)) }
            if (plan.equityShareBefore > 0 || plan.equityShareAfter > 0) {
                Spacer(Modifier.height(6.dp))
                Line("Equity share of all your investments", "${percent(plan.equityShareBefore)} → ${percent(plan.equityShareAfter)}")
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle("What it could become")
            Text("After tax if sold at the end. Assumptions, not promises.", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                plan.projections.forEach { p ->
                    Column(
                        Modifier.weight(1f).clip(Finora.RowShape)
                            .background(if (p.scenario == "MODERATE") Finora.Accent.copy(alpha = 0.22f) else Finora.SurfaceRaised)
                            .padding(12.dp),
                    ) {
                        Text(scenarioLabel(p.scenario), style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
                        Text(rupeesShort(p.afterTax), style = MaterialTheme.typography.titleMedium, color = Finora.Text)
                        Text("${percent(p.yearlyReturn)} a year", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                    }
                }
            }
        }

        ReasonsCard("Why this mix", plan.reasons)

        SectionTitle("Each part")
        plan.allocation.forEach { a ->
            var open by remember { mutableStateOf(false) }
            GlassCard(Modifier.fillMaxWidth().animateContentSize(), onClick = { open = !open }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.name, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                        Text(a.reason, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(rupees(a.amount), style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                }
                if (open) {
                    Spacer(Modifier.height(6.dp))
                    if (a.returns.size == 3) Line("Yearly return assumed", "${percent(a.returns[0])} – ${percent(a.returns[2])}")
                    a.liquidity?.let { Line("Getting money out", "", it) }
                    a.tax?.let { Line("Tax", "", it) }
                    a.costs?.let { Line("Costs", "", it) }
                    a.drawdown?.let { Line("Past falls", "", it) }
                }
            }
        }

        plan.staggered?.let { s ->
            GlassCard(Modifier.fillMaxWidth()) {
                SectionTitle("All at once, or over ${s.months} months?")
                Spacer(Modifier.height(6.dp))
                Line("Equity part invested today", rupees(s.lumpSumValue), "Moderate returns, before tax")
                Line("Moved in over ${s.months} months", rupees(s.staggeredValue), "Via a liquid fund (STP)")
                Spacer(Modifier.height(4.dp))
                Text(s.note, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            }
        }

        if (plan.alternatives.isNotEmpty()) {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionTitle("Other ways")
                plan.alternatives.forEach { alt ->
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Row {
                            Text(alt.title, style = MaterialTheme.typography.titleSmall, color = Finora.Text, modifier = Modifier.weight(1f))
                            Text(rupeesShort(alt.moderateValue), style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                        }
                        Text("${alt.description} Range ${rupeesShort(alt.conservativeValue)}–${rupeesShort(alt.optimisticValue)} after tax; ${percent(alt.equityPercent)} equity.",
                            style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                    }
                }
            }
        }

        WarningsCard(plan.warnings)
        SourcesCard(plan.sources)
        DisclaimerNote(plan.disclaimer)
    }
}
