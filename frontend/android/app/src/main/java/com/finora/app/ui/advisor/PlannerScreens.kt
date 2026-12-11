package com.finora.app.ui.advisor

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finora.app.data.ApiResult
import com.finora.app.data.FinoraRepository
import com.finora.app.data.Remote
import com.finora.app.data.api.AskAnswer
import com.finora.app.data.api.FundingReport
import com.finora.app.data.api.FundingRequest
import com.finora.app.data.api.InvestRequest
import com.finora.app.data.api.InvestmentPlan
import com.finora.app.data.api.WithdrawalPlan
import com.finora.app.data.toRemote
import com.finora.app.ui.components.AmountField
import com.finora.app.ui.components.Chip
import com.finora.app.ui.components.ErrorText
import com.finora.app.ui.components.FinoraTextField
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.LoadingState
import com.finora.app.ui.components.MessageState
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.RoundIconButton
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.components.SegmentedControl
import com.finora.app.ui.components.Tag
import com.finora.app.ui.components.ToggleRow
import com.finora.app.ui.theme.Finora
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Holds one planner's latest answer; null until the user asks. */
abstract class PlanViewModel<T> : ViewModel() {
    private val _result = MutableStateFlow<Remote<T>?>(null)
    val result: StateFlow<Remote<T>?> = _result

    protected fun run(block: suspend () -> ApiResult<T>) = viewModelScope.launch {
        _result.value = Remote.Loading
        _result.value = block().toRemote()
    }
}

@HiltViewModel
class WithdrawViewModel @Inject constructor(private val repository: FinoraRepository) : PlanViewModel<WithdrawalPlan>() {
    fun plan(amount: Double) = run { repository.planWithdrawal(amount) }
}

@HiltViewModel
class NeedMoneyViewModel @Inject constructor(private val repository: FinoraRepository) : PlanViewModel<FundingReport>() {
    fun plan(request: FundingRequest) = run { repository.planFunding(request) }
}

@HiltViewModel
class InvestViewModel @Inject constructor(private val repository: FinoraRepository) : PlanViewModel<InvestmentPlan>() {
    fun plan(request: InvestRequest) = run { repository.planInvestment(request) }
}

/** Form on top, answer underneath, in one scrolling column. */
@Composable
private fun PlannerLayout(title: String, subtitle: String, onBack: () -> Unit, onPortfolio: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title, subtitle = subtitle, onBack = onBack) {
            RoundIconButton(Icons.Outlined.PieChart, "My portfolio", onClick = onPortfolio)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = {
                content()
                Spacer(Modifier.navigationBarsPadding().height(24.dp))
            },
        )
    }
}

@Composable
private fun <T> ResultArea(result: Remote<T>?, onPortfolio: () -> Unit, body: @Composable (T) -> Unit) {
    when (result) {
        null -> Unit
        Remote.Loading -> LoadingState()
        is Remote.Failed -> MessageState(
            "Couldn't work this out",
            result.message,
            action = if (result.message.contains("Portfolio")) "Open portfolio" else null,
            onAction = onPortfolio,
        )
        is Remote.Ready -> body(result.value)
    }
}

@Composable
fun WithdrawScreen(onBack: () -> Unit, onPortfolio: () -> Unit, viewModel: WithdrawViewModel = hiltViewModel()) {
    val result by viewModel.result.collectAsStateWithLifecycle()
    var amount by rememberSaveable { mutableStateOf("") }
    PlannerLayout("I want to withdraw", "Sell for the least tax and charges", onBack, onPortfolio) {
        GlassCard(Modifier.fillMaxWidth()) {
            AmountField(amount, { amount = it }, "How much do you need in the bank?")
            Spacer(Modifier.height(12.dp))
            PrimaryButton("Work it out", Modifier.fillMaxWidth(), enabled = amountOf(amount) != null, loading = result == Remote.Loading) {
                amountOf(amount)?.let(viewModel::plan)
            }
        }
        ResultArea(result, onPortfolio) { WithdrawalResult(it) }
    }
}

private val TENURES = listOf(6, 12, 24, 36, 60)

@Composable
fun NeedMoneyScreen(onBack: () -> Unit, onPortfolio: () -> Unit, viewModel: NeedMoneyViewModel = hiltViewModel()) {
    val result by viewModel.result.collectAsStateWithLifecycle()
    var amount by rememberSaveable { mutableStateOf("") }
    var purpose by rememberSaveable { mutableStateOf("") }
    var tenure by rememberSaveable { mutableStateOf(12) }
    var ownRates by rememberSaveable { mutableStateOf(false) }
    var personalRate by rememberSaveable { mutableStateOf("") }
    var fundRate by rememberSaveable { mutableStateOf("") }
    var shareRate by rememberSaveable { mutableStateOf("") }

    PlannerLayout("I need money", "Loans and sales compared on total cost", onBack, onPortfolio) {
        GlassCard(Modifier.fillMaxWidth()) {
            AmountField(amount, { amount = it }, "How much do you need?")
            Spacer(Modifier.height(10.dp))
            FinoraTextField(purpose, { purpose = it.take(80) }, "What for? (optional)")
            Spacer(Modifier.height(12.dp))
            Text("Repay or need it for", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TENURES.forEach { m -> if (m == tenure) Tag(duration(m)) else Chip(duration(m), onClick = { tenure = m }) }
            }
            ToggleRow("I have a loan offer", "Use your lender's rates instead of typical ones.", ownRates) { ownRates = it }
            if (ownRates) {
                FinoraTextField(personalRate, { v -> personalRate = v.filter { it.isDigit() || it == '.' }.take(5) }, "Personal loan rate % a year",
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
                Spacer(Modifier.height(8.dp))
                FinoraTextField(fundRate, { v -> fundRate = v.filter { it.isDigit() || it == '.' }.take(5) }, "Loan against funds rate %",
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
                Spacer(Modifier.height(8.dp))
                FinoraTextField(shareRate, { v -> shareRate = v.filter { it.isDigit() || it == '.' }.take(5) }, "Loan against shares rate %",
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton("Compare options", Modifier.fillMaxWidth(), enabled = amountOf(amount) != null, loading = result == Remote.Loading) {
                amountOf(amount)?.let {
                    viewModel.plan(
                        FundingRequest(
                            amount = it, purpose = purpose.trim().ifBlank { null }, tenureMonths = tenure,
                            personalLoanRate = personalRate.toDoubleOrNull().takeIf { ownRates },
                            fundLoanRate = fundRate.toDoubleOrNull().takeIf { ownRates },
                            shareLoanRate = shareRate.toDoubleOrNull().takeIf { ownRates },
                        )
                    )
                }
            }
        }
        ResultArea(result, onPortfolio) { FundingResult(it) }
    }
}

private val HORIZONS = listOf(6, 12, 36, 60, 120, 180)

@Composable
fun InvestScreen(onBack: () -> Unit, onPortfolio: () -> Unit, viewModel: InvestViewModel = hiltViewModel()) {
    val result by viewModel.result.collectAsStateWithLifecycle()
    var amount by rememberSaveable { mutableStateOf("") }
    var goal by rememberSaveable { mutableStateOf("") }
    var horizon by rememberSaveable { mutableStateOf(60) }
    var risk by rememberSaveable { mutableStateOf(0) }
    var liquid by rememberSaveable { mutableStateOf(false) }

    PlannerLayout("I want to invest", "A mix that fits your goal and time", onBack, onPortfolio) {
        GlassCard(Modifier.fillMaxWidth()) {
            AmountField(amount, { amount = it }, "How much do you want to invest?")
            Spacer(Modifier.height(10.dp))
            FinoraTextField(goal, { goal = it.take(80) }, "Goal (optional), e.g. house down payment")
            Spacer(Modifier.height(12.dp))
            Text("When will you need it?", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HORIZONS.forEach { m -> if (m == horizon) Tag("In ${duration(m)}") else Chip("In ${duration(m)}", onClick = { horizon = m }) }
            }
            Spacer(Modifier.height(12.dp))
            Text("Comfort with ups and downs", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
            Spacer(Modifier.height(8.dp))
            SegmentedControl(listOf("My setting", "Low", "Medium", "High"), risk, { risk = it })
            ToggleRow("I may need it at short notice", "Keeps more in funds that pay out in a day or two.", liquid) { liquid = it }
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Suggest a mix", Modifier.fillMaxWidth(), enabled = amountOf(amount) != null, loading = result == Remote.Loading) {
                amountOf(amount)?.let {
                    viewModel.plan(
                        InvestRequest(
                            amount = it, horizonMonths = horizon, goal = goal.trim().ifBlank { null },
                            risk = listOf(null, "LOW", "MODERATE", "HIGH")[risk], needsLiquidity = liquid,
                        )
                    )
                }
            }
        }
        ResultArea(result, onPortfolio) { InvestmentResult(it) }
    }
}

// ---- Ask ----

data class Exchange(val question: String, val answer: Remote<AskAnswer>)

@HiltViewModel
class AskViewModel @Inject constructor(private val repository: FinoraRepository) : ViewModel() {
    private val _thread = MutableStateFlow<List<Exchange>>(emptyList())
    val thread: StateFlow<List<Exchange>> = _thread
    private var asked = false

    /** The question typed on the landing page, asked once. */
    fun start(question: String?) {
        if (asked || question.isNullOrBlank()) return
        asked = true
        ask(question)
    }

    fun ask(question: String) {
        val index = _thread.value.size
        _thread.update { it + Exchange(question, Remote.Loading) }
        viewModelScope.launch {
            val answer = repository.ask(question).toRemote()
            _thread.update { list -> list.mapIndexed { i, e -> if (i == index) e.copy(answer = answer) else e } }
        }
    }
}

@Composable
fun AskScreen(
    initial: String?,
    onBack: () -> Unit,
    onPortfolio: () -> Unit,
    onNeedMoney: () -> Unit,
    onWithdraw: () -> Unit,
    onInvest: () -> Unit,
    viewModel: AskViewModel = hiltViewModel(),
) {
    val thread by viewModel.thread.collectAsStateWithLifecycle()
    LaunchedEffect(initial) { viewModel.start(initial) }
    var draft by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(thread.size) { if (thread.isNotEmpty()) list.animateScrollToItem(thread.size - 1) }
    val send = { if (draft.isNotBlank()) { viewModel.ask(draft.trim()); draft = "" } }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader("Ask Finora", subtitle = "Answers worked out from your numbers", onBack = onBack)
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 20.dp),
            state = list,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(thread) { e ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text(
                            e.question,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Finora.OnAccent,
                            modifier = Modifier
                                .padding(start = 48.dp)
                                .clip(Finora.RowShape)
                                .background(Finora.Accent)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                    when (val a = e.answer) {
                        Remote.Loading -> LoadingState(Modifier.height(60.dp))
                        is Remote.Failed -> MessageState("Couldn't answer", a.message)
                        is Remote.Ready -> Answer(a.value, onPortfolio, onNeedMoney, onWithdraw, onInvest)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            FinoraTextField(draft, { if (it.length <= 1500) draft = it }, "Ask another question", Modifier.weight(1f))
            Spacer(Modifier.padding(start = 10.dp))
            RoundIconButton(Icons.AutoMirrored.Outlined.Send, "Ask", size = 52.dp, highlighted = draft.isNotBlank()) { send() }
        }
    }
}

@Composable
private fun Answer(answer: AskAnswer, onPortfolio: () -> Unit, onNeedMoney: () -> Unit, onWithdraw: () -> Unit, onInvest: () -> Unit) {
    answer.moneyPlan?.let {
        MoneyPlanResult(it, answer.answer, answer.byModel, answer.disclaimer)
        return
    }
    val hasPlan = answer.withdrawal != null || answer.funding != null || answer.investment != null
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!hasPlan || answer.byModel) GlassCard(Modifier.fillMaxWidth()) {
            if (answer.byModel) {
                Tag("Worded by AI from the figures below", Finora.AccentSoft)
                Spacer(Modifier.height(8.dp))
            }
            Text(answer.answer, style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
            val open: (() -> Unit)? = when {
                answer.followUp == "portfolio" -> onPortfolio
                answer.followUp != null && answer.intent == "NEED_MONEY" -> onNeedMoney
                answer.followUp != null && answer.intent == "WITHDRAW" -> onWithdraw
                answer.followUp != null && answer.intent == "INVEST" -> onInvest
                else -> null
            }
            if (open != null) {
                Spacer(Modifier.height(12.dp))
                Chip(if (answer.followUp == "portfolio") "Open portfolio" else "Use the planner instead", onClick = open)
            }
        }
        answer.withdrawal?.let { WithdrawalResult(it) }
        answer.funding?.let { FundingResult(it) }
        answer.investment?.let { InvestmentResult(it) }
        if (!hasPlan) DisclaimerNote(answer.disclaimer)
    }
}
