package com.finora.app.ui.advisor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.finora.app.data.api.DataPoint
import com.finora.app.ui.components.Chip
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.Tag
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.prettyDate
import com.finora.app.ui.util.rupees
import java.util.Locale
import kotlin.math.abs

/** Shown wherever a plan could be acted on: the app only calculates. */
const val NO_EXECUTION = "Finora never sells, redeems, pledges or applies for a loan for you. To act on this, use your broker, fund house or lender."

fun kindLabel(kind: String?): String = when (kind) {
    "STOCK" -> "Stock"
    "EQUITY_FUND" -> "Equity fund"
    "EQUITY_ETF" -> "Equity ETF"
    "DEBT_FUND" -> "Debt fund"
    "GOLD_ETF" -> "Gold ETF"
    "OTHER_FUND" -> "Other fund"
    else -> kind ?: "Investment"
}

val HOLDING_KINDS = listOf("EQUITY_FUND", "DEBT_FUND", "STOCK", "EQUITY_ETF", "GOLD_ETF", "OTHER_FUND")

fun isFund(kind: String) = kind.endsWith("_FUND")

fun riskColor(risk: String?): Color = when (risk) {
    "HIGH" -> Finora.Negative
    "MEDIUM", "MODERATE" -> Finora.Warning
    else -> Finora.Mint
}

fun riskLabel(risk: String?): String = when (risk) {
    "HIGH" -> "High risk"
    "MEDIUM", "MODERATE" -> "Medium risk"
    else -> "Low risk"
}

fun percent(value: Double?): String = value?.let {
    if (it == Math.floor(it)) "${it.toLong()}%" else String.format(Locale.ENGLISH, "%.1f%%", it)
} ?: "–"

/** Signed rupees for a cost that may be negative, e.g. "saves ₹4,200". */
fun costText(value: Double): String = if (value < 0) "saves ${rupees(abs(value))}" else rupees(value)

/** Parses what the user typed in an amount field; blank or zero is null. */
fun amountOf(text: String): Double? = text.toDoubleOrNull()?.takeIf { it > 0 }

fun duration(months: Int): String =
    if (months % 12 == 0) "${months / 12} ${if (months == 12) "year" else "years"}" else "$months months"

@Composable
fun ReasonsCard(title: String, reasons: List<String>) {
    if (reasons.isEmpty()) return
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(title)
        Spacer(Modifier.height(8.dp))
        reasons.forEach { reason ->
            Row(Modifier.padding(vertical = 5.dp)) {
                Icon(Icons.Outlined.CheckCircle, null, tint = Finora.Accent, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                Spacer(Modifier.width(10.dp))
                Text(reason, style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
            }
        }
    }
}

@Composable
fun WarningsCard(warnings: List<String>) {
    if (warnings.isEmpty()) return
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Before you decide")
        Spacer(Modifier.height(8.dp))
        warnings.forEach { warning ->
            Row(Modifier.padding(vertical = 5.dp)) {
                Icon(Icons.Outlined.WarningAmber, null, tint = Finora.Warning, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                Spacer(Modifier.width(10.dp))
                Text(warning, style = MaterialTheme.typography.bodyMedium, color = Finora.Muted)
            }
        }
    }
}

/** Where each figure came from and how fresh it is. Collapsed by default. */
@Composable
fun SourcesCard(sources: List<DataPoint>) {
    if (sources.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Data used (${sources.size})") { Chip(if (open) "Hide" else "Show", onClick = { open = !open }) }
        if (!open) {
            val stale = sources.count { it.freshness == "OUTDATED" || it.freshness == "AGEING" }
            Text(
                if (stale == 0) "Every figure has a source and date." else "$stale figure${if (stale == 1) " is" else "s are"} getting old.",
                style = MaterialTheme.typography.bodySmall,
                color = if (stale == 0) Finora.Muted else Finora.Warning,
                modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            Spacer(Modifier.height(6.dp))
            sources.forEach { point ->
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(point.label, style = MaterialTheme.typography.titleSmall, color = Finora.Text, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        FreshnessTag(point.freshness)
                    }
                    point.value?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Text) }
                    Text(
                        point.source + (point.asOf?.let { " · as of ${prettyDate(it)}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = Finora.Muted,
                    )
                }
            }
        }
    }
}

@Composable
fun FreshnessTag(freshness: String) {
    when (freshness) {
        "CURRENT" -> Tag("Current", Finora.Mint)
        "AGEING" -> Tag("Ageing", Finora.Warning)
        "OUTDATED" -> Tag("Outdated", Finora.Negative)
        else -> Tag("Date unknown", Finora.Muted)
    }
}

@Composable
fun DisclaimerNote(text: String?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Outlined.Info, null, tint = Finora.Muted, modifier = Modifier.size(16.dp).padding(top = 2.dp))
        Spacer(Modifier.width(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            text?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Muted) }
            Text(NO_EXECUTION, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
        }
    }
}

/** A label and amount on one line, with an optional hint under the label. */
@Composable
fun Line(label: String, value: String, hint: String? = null, valueColor: Color = Finora.Text, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(label, style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                color = if (strong) Finora.Text else Finora.Muted)
            hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Muted) }
        }
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = valueColor)
    }
}
