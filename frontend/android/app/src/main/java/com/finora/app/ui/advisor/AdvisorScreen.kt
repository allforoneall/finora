package com.finora.app.ui.advisor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Check
import com.finora.app.data.api.Portfolio
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.tour.TourTarget
import com.finora.app.ui.tour.tourTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finora.app.data.FinoraRepository
import com.finora.app.data.Remote
import com.finora.app.data.api.PortfolioView
import com.finora.app.data.toRemote
import com.finora.app.ui.components.Chip
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.IconBadge
import com.finora.app.ui.components.LoadingState
import com.finora.app.ui.components.RoundIconButton
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.prettyDate
import com.finora.app.ui.util.rupees
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AdvisorViewModel @Inject constructor(private val repository: FinoraRepository) : ViewModel() {

    private val _portfolio = MutableStateFlow<Remote<PortfolioView>>(Remote.Loading)
    val portfolio: StateFlow<Remote<PortfolioView>> = _portfolio

    fun load() = viewModelScope.launch {
        repository.cachedPortfolio()?.toRemote()?.let { if (it is Remote.Ready) _portfolio.value = it }
        val fresh = repository.portfolio().toRemote()
        if (fresh is Remote.Ready || _portfolio.value !is Remote.Ready) _portfolio.value = fresh
    }
}

private val suggestions = listOf(
    "Salary 1.5L in hand, spend 30k, SIPs 55k, 12L saved. Plan for me",
    "I need 2 lakh for 12 months",
    "Withdraw 50,000 with the least tax",
    "Invest 5 lakh for 5 years",
    "What is LTCG?",
)

@Composable
fun AdvisorScreen(
    onPortfolio: () -> Unit,
    onNeedMoney: () -> Unit,
    onWithdraw: () -> Unit,
    onInvest: () -> Unit,
    onAsk: (String) -> Unit,
    onGuide: () -> Unit,
    viewModel: AdvisorViewModel = hiltViewModel(),
) {
    val portfolio by viewModel.portfolio.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    var question by rememberSaveable { mutableStateOf("") }
    val send = { if (question.isNotBlank()) onAsk(question.trim()) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(0.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("AI Advisor", style = MaterialTheme.typography.headlineSmall, color = Finora.Text)
                Text("Plans worked out from your own numbers", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            }
            RoundIconButton(Icons.AutoMirrored.Outlined.HelpOutline, "How it works", modifier = Modifier.tourTarget(TourTarget.AdvisorHelp), onClick = onGuide)
            Spacer(Modifier.width(10.dp))
            RoundIconButton(Icons.Outlined.PieChart, "My portfolio", onClick = onPortfolio)
        }

        (portfolio as? Remote.Ready)?.value?.portfolio?.let { GetStarted(it, onPortfolio) }

        GlassCard(Modifier.fillMaxWidth().tourTarget(TourTarget.AdvisorAsk), hero = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Outlined.Psychology, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Text("What would you like to do with your money?", style = MaterialTheme.typography.titleMedium, color = Finora.Text)
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = question,
                onValueChange = { if (it.length <= 1500) question = it },
                placeholder = { Text("Ask in your own words", color = Finora.Muted) },
                modifier = Modifier.fillMaxWidth(),
                shape = Finora.PillShape,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                trailingIcon = {
                    RoundIconButton(Icons.AutoMirrored.Outlined.Send, "Ask", size = 40.dp, highlighted = question.isNotBlank(),
                        modifier = Modifier.padding(end = 6.dp)) { send() }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Finora.Accent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Finora.Input,
                    unfocusedContainerColor = Finora.Input,
                    cursorColor = Finora.Accent,
                    focusedTextColor = Finora.Text,
                    unfocusedTextColor = Finora.Text,
                ),
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { Chip(it, onClick = { onAsk(it) }) }
            }
        }

        Column(Modifier.tourTarget(TourTarget.AdvisorActions), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ActionCard(Icons.Outlined.Payments, "I need money", "Compare loans with selling investments, by total cost", onNeedMoney)
            ActionCard(Icons.Outlined.AccountBalanceWallet, "I want to withdraw", "What to sell for the least tax and charges", onWithdraw)
            ActionCard(Icons.AutoMirrored.Outlined.TrendingUp, "I want to invest", "Split money by goal, time and comfort with risk", onInvest)
        }

        PortfolioSummary(portfolio, onPortfolio, viewModel::load, Modifier.tourTarget(TourTarget.AdvisorPortfolio))

        DisclaimerNote("Educational planning tool, not investment advice. Finora is not a SEBI-registered investment adviser; returns are never guaranteed.")
        Spacer(Modifier.height(110.dp))
    }
}

/** Shown until the user has added holdings and their situation, which every plan depends on. */
@Composable
private fun GetStarted(portfolio: Portfolio, onPortfolio: () -> Unit) {
    val hasHoldings = portfolio.holdings.isNotEmpty()
    val finances = portfolio.finances
    val hasSituation = finances.monthlyExpenses != null || finances.risk != null
    if (hasHoldings && hasSituation) return
    GlassCard(Modifier.fillMaxWidth(), onClick = onPortfolio) {
        SectionTitle("Let's get started")
        Text(
            "Set up the first two once, so every plan fits you.",
            style = MaterialTheme.typography.bodySmall,
            color = Finora.Muted,
        )
        Spacer(Modifier.height(12.dp))
        StartStep(1, "Add your investments", "Import funds from your CAS statement, or add them by hand", hasHoldings)
        Spacer(Modifier.height(10.dp))
        StartStep(2, "Tell us about your situation", "Monthly spending, savings and comfort with risk", hasSituation)
        Spacer(Modifier.height(10.dp))
        StartStep(3, "Ask or pick a plan", "Need money, withdraw or invest", false)
        Spacer(Modifier.height(14.dp))
        PrimaryButton(if (hasHoldings) "Add your situation" else "Add your investments", Modifier.fillMaxWidth(), onClick = onPortfolio)
    }
}

@Composable
private fun StartStep(number: Int, title: String, subtitle: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(28.dp)
                .background(if (done) Finora.Accent else Finora.Input, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Outlined.Check, "Done", tint = Color.White, modifier = Modifier.size(16.dp))
            else Text("$number", style = MaterialTheme.typography.labelMedium, color = Finora.AccentSoft)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (done) Finora.Muted else Finora.Text)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
        }
    }
}

@Composable
private fun ActionCard(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, padding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, size = 48.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Finora.Text)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = Finora.Muted, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun PortfolioSummary(portfolio: Remote<PortfolioView>, onPortfolio: () -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth(), onClick = onPortfolio) {
        SectionTitle("My portfolio") { Chip("Manage", onClick = onPortfolio) }
        Spacer(Modifier.height(8.dp))
        when (portfolio) {
            Remote.Loading -> LoadingState(Modifier.height(60.dp))
            is Remote.Failed -> {
                Text(portfolio.message, style = MaterialTheme.typography.bodyMedium, color = Finora.Negative)
                Spacer(Modifier.height(8.dp))
                Chip("Try again", onClick = onRetry)
            }
            is Remote.Ready -> {
                val view = portfolio.value
                val holdings = view.portfolio.holdings
                if (holdings.isEmpty()) {
                    Text(
                        "Add your mutual funds and shares, with when you bought them, so plans can work out tax on each sale.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Finora.Muted,
                    )
                } else {
                    Text(rupees(view.value), style = MaterialTheme.typography.headlineSmall, color = Finora.Text)
                    Text(
                        "${holdings.size} holding${if (holdings.size == 1) "" else "s"}" +
                            (view.updatedAt?.let { " · updated ${prettyDate(it)}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = Finora.Muted,
                    )
                    val stale = view.warnings.count { it.contains("price", ignoreCase = true) }
                    if (stale > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text("Some prices are old. Refresh them before planning.", style = MaterialTheme.typography.bodySmall, color = Finora.Warning)
                    }
                }
            }
        }
    }
}
