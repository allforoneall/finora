package com.finora.app.ui.advisor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.finora.app.data.api.MoneyPlan
import com.finora.app.data.api.PlanLine
import com.finora.app.data.api.PlanSlice
import com.finora.app.ui.components.Chip
import com.finora.app.ui.components.DonutPalette
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.Tag
import com.finora.app.ui.theme.Finora

/** The whole-picture plan for salary, savings and SIPs, one card per step. */
@Composable
fun MoneyPlanResult(plan: MoneyPlan, summary: String, byModel: Boolean, disclaimer: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tag("Your money plan")
                if (byModel) Tag("Worded by AI from the figures below", Finora.AccentSoft)
            }
            Spacer(Modifier.height(10.dp))
            Text(summary, style = MaterialTheme.typography.bodyLarge, color = Finora.Text)
            Spacer(Modifier.height(10.dp))
            Text(plan.caveat, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            if (plan.understood.isNotEmpty()) {
                var open by rememberSaveable { mutableStateOf(false) }
                Spacer(Modifier.height(10.dp))
                Chip(if (open) "Hide what I read" else "How I read your question", onClick = { open = !open })
                if (open) {
                    Spacer(Modifier.height(6.dp))
                    plan.understood.forEach { Bullet(it, Finora.Muted) }
                }
            }
        }

        if (plan.cashFlow.isNotEmpty()) PlanCard("Where your money goes now") { SplitLines(plan.cashFlow) }

        if (plan.protection.isNotEmpty()) PlanCard("Step 1 · Protect first") {
            plan.protection.forEachIndexed { i, point ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Text(point.title, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                    Text(point.detail, style = MaterialTheme.typography.bodyMedium, color = Finora.Muted)
                }
                if (i < plan.protection.lastIndex) Spacer(Modifier.height(2.dp))
            }
        }

        if (plan.savingsSteps.isNotEmpty()) PlanCard("Step 2 · Your savings") {
            plan.savingsSteps.forEachIndexed { i, step -> Numbered(i + 1, step) }
        }

        if (plan.monthlySplit.isNotEmpty()) PlanCard("Step 3 · Each month from now") {
            SplitLines(plan.monthlySplit)
            plan.stepUp?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.AccentSoft)
            }
        }

        if (plan.allocation.isNotEmpty()) PlanCard("Step 4 · Target mix") {
            plan.allocationFor?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Muted) }
            Spacer(Modifier.height(6.dp))
            plan.allocation.forEachIndexed { i, slice -> SliceRow(slice, DonutPalette[i % DonutPalette.size]) }
            plan.allocationNotes.forEach { Bullet(it, Finora.Muted) }
        }

        if (plan.taxTips.isNotEmpty()) PlanCard("Save tax on the way") { plan.taxTips.forEach { Bullet(it) } }

        if (plan.projections.isNotEmpty()) PlanCard("Where this could reach in 10 years") {
            plan.projections.forEach { Line(it.label, it.value) }
            plan.projectionNote?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            }
        }

        if (plan.avoid.isNotEmpty()) PlanCard("Avoid") {
            plan.avoid.forEach { IconLine(Icons.Outlined.Block, Finora.Warning, it) }
        }

        if (plan.askNext.isNotEmpty()) PlanCard("Tell me these for a sharper plan") {
            plan.askNext.forEach { IconLine(Icons.AutoMirrored.Outlined.HelpOutline, Finora.AccentSoft, it) }
        }

        DisclaimerNote(disclaimer)
    }
}

@Composable
private fun PlanCard(title: String, content: @Composable () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(title)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** A stacked bar of the lines that are slices of the salary, then each line with its colour. */
@Composable
private fun SplitLines(lines: List<PlanLine>) {
    val parts = lines.filter { (it.share ?: 0.0) > 0.0 }
    val colors = parts.mapIndexed { i, line -> line.label to DonutPalette[i % DonutPalette.size] }.toMap()
    if (parts.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().height(12.dp).clip(Finora.PillShape).background(Finora.Input),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            parts.forEach { Box(Modifier.weight(it.share!!.toFloat()).fillMaxHeight().background(colors.getValue(it.label))) }
            val rest = 1.0 - parts.sumOf { it.share!! }
            if (rest > 0.005) Spacer(Modifier.weight(rest.toFloat()))
        }
        Spacer(Modifier.height(8.dp))
    }
    lines.forEach { line ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            val color = colors[line.label]
            Box(Modifier.size(10.dp).clip(CircleShape).background(color ?: Color.Transparent))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                Line(line.label, line.value, hint = line.hint, strong = color == null)
            }
        }
    }
}

@Composable
private fun SliceRow(slice: PlanSlice, color: Color) {
    val label = if (slice.minPercent == slice.maxPercent) "${slice.minPercent}%" else "${slice.minPercent}–${slice.maxPercent}%"
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(slice.name, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                Text(slice.holdAs, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            }
            Text(label, style = MaterialTheme.typography.titleSmall, color = Finora.Text, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
        val fraction = ((slice.minPercent + slice.maxPercent) / 2f / 50f).coerceIn(0.02f, 1f)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(Finora.PillShape).background(Finora.Input)) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(Finora.PillShape).background(color))
        }
    }
}

@Composable
private fun Numbered(n: Int, text: String) {
    Row(Modifier.padding(vertical = 5.dp)) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(Finora.Accent), contentAlignment = Alignment.Center) {
            Text("$n", style = MaterialTheme.typography.labelMedium, color = Finora.OnAccent)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
    }
}

@Composable
private fun Bullet(text: String, color: Color = Finora.Text) {
    Row(Modifier.padding(vertical = 4.dp)) {
        Box(Modifier.padding(top = 8.dp).size(6.dp).clip(CircleShape).background(Finora.Accent))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

@Composable
private fun IconLine(icon: ImageVector, tint: Color, text: String) {
    Row(Modifier.padding(vertical = 5.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp).padding(top = 2.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
    }
}
