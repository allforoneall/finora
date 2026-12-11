package com.finora.app.data.api

import kotlinx.serialization.Serializable

// ---- AI Advisor: portfolio ----

/** [kind]: STOCK, EQUITY_FUND, EQUITY_ETF, DEBT_FUND, GOLD_ETF or OTHER_FUND. Dates are yyyy-mm-dd. */
@Serializable
data class Holding(
    val id: String,
    val kind: String,
    val name: String,
    val symbol: String? = null,
    val amfiCode: String? = null,
    val currentPrice: Double,
    val priceAsOf: String? = null,
    /** MANUAL or AMFI. */
    val priceSource: String? = null,
    val exitLoadPercent: Double? = null,
    val exitLoadDays: Int? = null,
    val keep: Boolean? = null,
    val lots: List<Lot> = emptyList(),
) {
    val units get() = lots.sumOf { it.units }
    val value get() = units * currentPrice
    val cost get() = lots.sumOf { it.units * it.price }
}

/** [fmv2018]: the price on 31 January 2018, for equity bought on or before then. */
@Serializable
data class Lot(val units: Double, val price: Double, val date: String, val fmv2018: Double? = null)

/** [risk]: LOW, MODERATE or HIGH. Everything is optional. */
@Serializable
data class Finances(
    val monthlyIncome: Double? = null,
    val monthlyExpenses: Double? = null,
    val emergencyFund: Double? = null,
    val existingEmis: Double? = null,
    val risk: String? = null,
    val slabRatePercent: Double? = null,
    val ltcgBookedThisYear: Double? = null,
    val brokeragePerOrder: Double? = null,
    val dpChargePerScrip: Double? = null,
)

@Serializable
data class Portfolio(val holdings: List<Holding> = emptyList(), val finances: Finances = Finances())

/** [freshness]: CURRENT, AGEING, OUTDATED or UNKNOWN. */
@Serializable
data class DataPoint(
    val label: String,
    val value: String? = null,
    val source: String,
    val asOf: String? = null,
    val freshness: String = "UNKNOWN",
)

@Serializable
data class PortfolioView(
    val portfolio: Portfolio = Portfolio(),
    val value: Double = 0.0,
    val updatedAt: String? = null,
    val warnings: List<String> = emptyList(),
    val sources: List<DataPoint> = emptyList(),
    val disclaimer: String? = null,
)

@Serializable
data class CasSkipped(val name: String, val reason: String)

/** Holdings read from a CAS, for the user to review before they are saved. */
@Serializable
data class CasImport(
    val from: String? = null,
    val to: String? = null,
    val holdings: List<Holding> = emptyList(),
    val skipped: List<CasSkipped> = emptyList(),
    val warnings: List<String> = emptyList(),
    val source: String? = null,
)

@Serializable
data class RefreshResult(val portfolio: PortfolioView, val updated: Int = 0, val notFound: List<String> = emptyList())

@Serializable
data class FundMatch(
    val code: String,
    val name: String,
    val category: String? = null,
    val kind: String = "OTHER_FUND",
    val nav: Double,
    val date: String? = null,
    val source: String? = null,
)

// ---- AI Advisor: withdraw ----

@Serializable
data class WithdrawRequest(val amount: Double)

@Serializable
data class WithdrawalPlan(
    val amount: Double,
    val portfolioValue: Double = 0.0,
    val recommended: String? = null,
    val summary: String = "",
    val reasons: List<String> = emptyList(),
    val strategies: List<Strategy> = emptyList(),
    val retain: List<Retain> = emptyList(),
    val warnings: List<String> = emptyList(),
    val sources: List<DataPoint> = emptyList(),
    val disclaimer: String? = null,
)

@Serializable
data class Strategy(
    val id: String,
    val title: String,
    val description: String = "",
    val covers: Boolean = true,
    val legs: List<SaleLeg> = emptyList(),
    val grossSale: Double = 0.0,
    val shortTermGain: Double = 0.0,
    val longTermGain: Double = 0.0,
    val exemptionUsed: Double = 0.0,
    val lossSetOff: Double = 0.0,
    val tax: Double = 0.0,
    val exitLoad: Double = 0.0,
    val charges: Double = 0.0,
    val netReceived: Double = 0.0,
    val afterTax: Double = 0.0,
    val totalCost: Double = 0.0,
    val remainingValue: Double = 0.0,
)

@Serializable
data class SaleLeg(
    val holdingId: String,
    val name: String,
    val kind: String? = null,
    val units: Double = 0.0,
    val grossSale: Double = 0.0,
    val shortTermGain: Double = 0.0,
    val longTermGain: Double = 0.0,
    val exitLoad: Double = 0.0,
    val charges: Double = 0.0,
    val netReceived: Double = 0.0,
    val wholeHolding: Boolean = false,
)

@Serializable
data class Retain(val holdingId: String, val name: String, val reason: String)

// ---- AI Advisor: need money ----

/** Rates left null use the planner's labelled assumptions. */
@Serializable
data class FundingRequest(
    val amount: Double,
    val purpose: String? = null,
    val tenureMonths: Int,
    val personalLoanRate: Double? = null,
    val personalLoanFeePercent: Double? = null,
    val fundLoanRate: Double? = null,
    val shareLoanRate: Double? = null,
)

@Serializable
data class FundingReport(
    val amount: Double,
    val purpose: String? = null,
    val tenureMonths: Int,
    val cautiousReturnPercent: Double = 0.0,
    val moderateReturnPercent: Double = 0.0,
    val recommended: String? = null,
    val summary: String = "",
    val reasons: List<String> = emptyList(),
    val options: List<FundingOption> = emptyList(),
    val warnings: List<String> = emptyList(),
    val sources: List<DataPoint> = emptyList(),
    val disclaimer: String? = null,
)

/** [risk]: LOW, MEDIUM or HIGH. [costToday] can be negative when staying invested is expected to earn more than the loan costs. */
@Serializable
data class FundingOption(
    val id: String,
    val kind: String,
    val title: String,
    val available: Boolean = true,
    val unavailableReason: String? = null,
    val amountReceived: Double = 0.0,
    val borrowed: Double = 0.0,
    val ratePercent: Double? = null,
    val rateAssumed: Boolean = false,
    val interest: Double = 0.0,
    val tax: Double = 0.0,
    val fees: Double = 0.0,
    val transactionCosts: Double = 0.0,
    val emi: Double = 0.0,
    val collateral: Double = 0.0,
    val marginCallFallPercent: Double? = null,
    val risk: String = "LOW",
    val riskNote: String? = null,
    val soldValue: Double = 0.0,
    val growthGivenUp: Double = 0.0,
    val portfolioAtEnd: Double = 0.0,
    val totalPaid: Double = 0.0,
    val costToday: Double = 0.0,
    val costTodayModerate: Double = 0.0,
    val parts: List<FundingPart> = emptyList(),
    val sales: List<SaleLeg> = emptyList(),
    val notes: List<String> = emptyList(),
)

@Serializable
data class FundingPart(val label: String, val amount: Double)

// ---- AI Advisor: invest ----

@Serializable
data class InvestRequest(
    val amount: Double,
    val horizonMonths: Int,
    val goal: String? = null,
    val risk: String? = null,
    val needsLiquidity: Boolean? = null,
)

@Serializable
data class InvestmentPlan(
    val amount: Double,
    val horizonMonths: Int,
    val goal: String? = null,
    val risk: String = "MODERATE",
    val riskAssumed: Boolean = false,
    /** LOW, MEDIUM or HIGH. */
    val overallRisk: String = "MEDIUM",
    val summary: String = "",
    val reasons: List<String> = emptyList(),
    val emergencyFirst: Double = 0.0,
    val allocation: List<Allocation> = emptyList(),
    val projections: List<Projection> = emptyList(),
    val staggered: Staggered? = null,
    val equityShareBefore: Double = 0.0,
    val equityShareAfter: Double = 0.0,
    val alternatives: List<Alternative> = emptyList(),
    val warnings: List<String> = emptyList(),
    val sources: List<DataPoint> = emptyList(),
    val disclaimer: String? = null,
)

/** [returns]: yearly percents assumed for the conservative, moderate and optimistic scenarios. */
@Serializable
data class Allocation(
    val assetId: String,
    val name: String,
    val percent: Double,
    val amount: Double,
    val reason: String = "",
    val risk: String? = null,
    val liquidity: String? = null,
    val tax: String? = null,
    val costs: String? = null,
    val drawdown: String? = null,
    val returns: List<Double> = emptyList(),
)

/** [scenario]: CONSERVATIVE, MODERATE or OPTIMISTIC. */
@Serializable
data class Projection(val scenario: String, val yearlyReturn: Double, val value: Double, val afterTax: Double, val gain: Double)

@Serializable
data class Staggered(val equityAmount: Double, val months: Int, val lumpSumValue: Double, val staggeredValue: Double, val note: String)

@Serializable
data class Alternative(
    val title: String,
    val description: String,
    val equityPercent: Double,
    val conservativeValue: Double,
    val moderateValue: Double,
    val optimisticValue: Double,
)

// ---- AI Advisor: ask ----

@Serializable
data class AskRequest(val question: String)

/**
 * [intent]: NEED_MONEY, WITHDRAW, INVEST, EXPLAIN or PLAN.
 * [followUp] names what's missing: amount, months, portfolio or income.
 */
@Serializable
data class AskAnswer(
    val question: String,
    val intent: String,
    val amount: Double? = null,
    val months: Int? = null,
    val answer: String,
    val reasons: List<String> = emptyList(),
    val followUp: String? = null,
    val withdrawal: WithdrawalPlan? = null,
    val funding: FundingReport? = null,
    val investment: InvestmentPlan? = null,
    val moneyPlan: MoneyPlan? = null,
    val byModel: Boolean = false,
    val disclaimer: String? = null,
)

/** A whole-picture plan for salary, savings and SIPs. Values are display text since several are ranges. */
@Serializable
data class MoneyPlan(
    val headline: String,
    val caveat: String,
    val understood: List<String> = emptyList(),
    val cashFlow: List<PlanLine> = emptyList(),
    val protection: List<PlanPoint> = emptyList(),
    val savingsSteps: List<String> = emptyList(),
    val monthlySplit: List<PlanLine> = emptyList(),
    val stepUp: String? = null,
    val allocationFor: String? = null,
    val allocation: List<PlanSlice> = emptyList(),
    val allocationNotes: List<String> = emptyList(),
    val taxTips: List<String> = emptyList(),
    val projections: List<PlanLine> = emptyList(),
    val projectionNote: String? = null,
    val avoid: List<String> = emptyList(),
    val askNext: List<String> = emptyList(),
)

/** [share]: part of the monthly salary from 0 to 1, when the line is a slice of it. */
@Serializable
data class PlanLine(val label: String, val value: String, val hint: String? = null, val share: Double? = null)

@Serializable
data class PlanPoint(val title: String, val detail: String)

@Serializable
data class PlanSlice(val name: String, val minPercent: Int, val maxPercent: Int, val holdAs: String)
