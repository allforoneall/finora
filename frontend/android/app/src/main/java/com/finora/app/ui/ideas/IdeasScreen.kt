package com.finora.app.ui.ideas

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Lightbulb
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finora.app.data.DataEvents
import com.finora.app.data.FinoraRepository
import com.finora.app.data.Remote
import com.finora.app.data.api.Benefit
import com.finora.app.data.api.Opportunity
import com.finora.app.data.api.OpportunityReport
import com.finora.app.data.session.SessionStore
import com.finora.app.data.session.TaxYears
import com.finora.app.data.toRemote
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.IconBadge
import com.finora.app.ui.components.LoadingState
import com.finora.app.ui.components.MessageState
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.SecondaryButton
import com.finora.app.ui.components.Tag
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.Categories
import com.finora.app.ui.util.regimeLabel
import com.finora.app.ui.util.rupees
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class IdeasViewModel @Inject constructor(
    private val repository: FinoraRepository,
    private val session: SessionStore,
    events: DataEvents,
) : ViewModel() {

    private val _report = MutableStateFlow<Remote<OpportunityReport>>(Remote.Loading)
    val report: StateFlow<Remote<OpportunityReport>> = _report
    val year: StateFlow<String> = session.year

    init {
        viewModelScope.launch {
            combine(session.year, events.version) { y, _ -> y }.collect { load(it) }
        }
    }

    private suspend fun load(year: String) {
        val cached = repository.cachedOpportunities(year)?.toRemote()
        _report.value = cached?.takeIf { it is Remote.Ready } ?: Remote.Loading
        val fresh = repository.opportunities(year).toRemote()
        if (fresh is Remote.Ready || _report.value !is Remote.Ready) _report.value = fresh
    }

    fun retry() = viewModelScope.launch { load(session.year.value) }
}

@Composable
fun IdeasScreen(onBack: () -> Unit, onAddBill: () -> Unit, viewModel: IdeasViewModel = hiltViewModel()) {
    val report by viewModel.report.collectAsStateWithLifecycle()
    val year by viewModel.year.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Ideas to save", subtitle = TaxYears.label(year), onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (val r = report) {
                Remote.Loading -> LoadingState()
                is Remote.Failed -> MessageState(
                    if (r.notFound) "Add your income first" else "Couldn't load ideas",
                    if (r.notFound) "Ideas are based on your Form 16 or the figures you enter." else r.message,
                    action = if (r.notFound) null else "Try again",
                    onAction = viewModel::retry,
                )
                is Remote.Ready -> Ideas(r.value, onAddBill)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Ideas(report: OpportunityReport, onAddBill: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), hero = true) {
        Text("Your tax now", style = MaterialTheme.typography.bodySmall, color = Finora.Text.copy(alpha = 0.75f))
        Text(rupees(report.currentBestTax), style = MaterialTheme.typography.headlineMedium, color = Finora.Text)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tag(regimeLabel(report.recommendedRegime))
            if (report.savingFromCommonDeductions > 0) {
                Tag("Up to ${rupees(report.savingFromCommonDeductions)} more to save", Finora.Mint)
            }
        }
    }

    val ranked = report.opportunities.sortedByDescending { it.bestTaxSaving }
    if (ranked.isNotEmpty()) SectionTitle("Unused room")
    ranked.forEach { OpportunityCard(it, onAddBill) }

    if (report.otherBenefits.isNotEmpty()) {
        SectionTitle("Other official benefits")
        report.otherBenefits.forEach { BenefitCard(it) }
    }
    report.notes.forEach {
        Text("• $it", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
    }
}

@Composable
private fun OpportunityCard(item: Opportunity, onAddBill: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    GlassCard(Modifier.fillMaxWidth().animateContentSize(), onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(if (item.invoiceCategory != null) Categories.icon(item.invoiceCategory) else Icons.Outlined.Lightbulb)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                Text(item.section?.let { "Section $it" } ?: "", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (item.bestTaxSaving > 0) "Save ${rupees(item.bestTaxSaving)}" else "No saving now",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (item.bestTaxSaving > 0) Finora.Mint else Finora.Muted,
                )
                item.unusedLimit?.takeIf { it > 0 }?.let {
                    Text("${rupees(it)} unused", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                }
            }
        }
        if (open) {
            Spacer(Modifier.height(12.dp))
            item.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Finora.Text.copy(alpha = 0.85f)) }
            if (item.oldRegimeSaving > 0 && item.bestTaxSaving <= 0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "It would cut old-regime tax by ${rupees(item.oldRegimeSaving)}, but the new regime is still cheaper for you.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Finora.Muted,
                )
            }
            if (item.ifApplicable) {
                Spacer(Modifier.height(6.dp))
                Tag("Only if this applies to you", Finora.Warning)
            }
            if (item.documentsToUpload.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("Documents", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
                item.documentsToUpload.forEach {
                    Text("• $it", style = MaterialTheme.typography.bodySmall, color = Finora.Text.copy(alpha = 0.85f))
                }
            }
            if (item.invoiceCategory != null) {
                Spacer(Modifier.height(12.dp))
                SecondaryButton("Add a bill", Modifier.fillMaxWidth(), color = Finora.Accent, onClick = onAddBill)
            }
        }
    }
}

@Composable
private fun BenefitCard(benefit: Benefit) {
    val uri = LocalUriHandler.current
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(benefit.title, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                val meta = listOfNotNull(benefit.section?.let { "Section $it" }, benefit.regimes.joinToString(" & ") { regimeLabel(it) }.ifBlank { null })
                Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            }
            benefit.source?.let { link ->
                Icon(
                    Icons.AutoMirrored.Outlined.OpenInNew, "Official source", tint = Finora.Accent,
                    modifier = Modifier.clickable { runCatching { uri.openUri(link) } }.padding(6.dp),
                )
            }
        }
        benefit.limit?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = Finora.Text.copy(alpha = 0.85f))
        }
        benefit.conditions?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
        }
    }
}
