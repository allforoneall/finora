package com.finora.app.ui.bills

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.finora.app.data.api.InvoiceOutcome
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.KeyValue
import com.finora.app.ui.components.Tag
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.rupees

/** Which section a bill falls under, how much it deducts, and in which regime. */
@Composable
fun BenefitCard(outcome: InvoiceOutcome?, loading: Boolean, hidden: Boolean, modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tax benefit", style = MaterialTheme.typography.titleMedium, color = Finora.Text, modifier = Modifier.weight(1f))
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Finora.Accent)
        }
        Spacer(Modifier.height(8.dp))
        if (outcome == null) {
            Text(
                if (loading) "Working out what this bill does for your tax…" else "Enter the amount to see which section it falls under and how much tax it saves.",
                style = MaterialTheme.typography.bodyMedium,
                color = Finora.Muted,
            )
            return@GlassCard
        }
        BenefitBody(outcome, hidden)
    }
}

@Composable
fun BenefitBody(outcome: InvoiceOutcome, hidden: Boolean) {
    val saves = (outcome.taxSaving ?: 0.0) > 0 || (outcome.oldRegimeSaving ?: 0.0) > 0
    val noBenefit = outcome.section == null
    Text(
        outcome.headline ?: if (noBenefit) "No income-tax benefit" else "Section ${outcome.section}",
        style = MaterialTheme.typography.titleSmall,
        color = when {
            saves -> Finora.Mint
            noBenefit || !outcome.counted -> Finora.Warning
            else -> Finora.Text
        },
    )
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        outcome.section?.let { Tag("Section $it") }
        val old = "OLD" in outcome.regimes
        val new = "NEW" in outcome.regimes
        Tag(if (old) "Old regime ✓" else "Old regime ✗", if (old) Finora.Mint else Finora.Muted)
        Tag(if (new) "New regime ✓" else "New regime ✗", if (new) Finora.Mint else Finora.Muted)
    }
    if (outcome.deduction != null || outcome.oldRegimeSaving != null) {
        Spacer(Modifier.height(6.dp))
        outcome.deduction?.let { KeyValue("Deduction (old regime)", rupees(it, hidden)) }
        outcome.oldRegimeSaving?.let { KeyValue("Tax saved in old regime", rupees(it, hidden), if (it > 0) Finora.Mint else Finora.Text) }
        outcome.newRegimeSaving?.let { KeyValue("Tax saved in new regime", rupees(it, hidden)) }
        outcome.taxSaving?.let { KeyValue("Lowers what you pay by", rupees(it, hidden), if (it > 0) Finora.Mint else Finora.Text) }
    }
    if (outcome.details.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            outcome.details.forEach { line ->
                Row {
                    Text("•", color = Finora.Muted, modifier = Modifier.padding(end = 8.dp))
                    Text(line, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                }
            }
        }
    }
}

internal val benefitColor: (InvoiceOutcome?) -> Color = { o ->
    when {
        o == null -> Finora.Muted
        (o.taxSaving ?: 0.0) > 0 || (o.oldRegimeSaving ?: 0.0) > 0 -> Finora.Mint
        o.section == null || !o.counted -> Finora.Warning
        else -> Finora.Muted
    }
}
