package com.mark1.tax.planner.portfolio;

/** How a holding is taxed and charged when sold. */
public enum HoldingKind {
    /** Listed shares, sold on an exchange with STT paid. */
    STOCK,
    /** Equity-oriented mutual funds (65% or more in Indian equity), including arbitrage and ELSS. */
    EQUITY_FUND,
    /** Equity ETFs, sold on an exchange. */
    EQUITY_ETF,
    /** Debt mutual funds (65% or more in debt). */
    DEBT_FUND,
    /** Gold and silver ETFs, sold on an exchange. */
    GOLD_ETF,
    /** Gold, international and hybrid funds that are neither equity nor debt funds. */
    OTHER_FUND;

    public boolean exchangeTraded() {
        return this == STOCK || this == EQUITY_ETF || this == GOLD_ETF;
    }

    public boolean equity() {
        return this == STOCK || this == EQUITY_FUND || this == EQUITY_ETF;
    }

    /** Units held with an AMC or registrar, which lenders accept for a loan against mutual funds. */
    public boolean mutualFund() {
        return this == EQUITY_FUND || this == DEBT_FUND || this == OTHER_FUND;
    }
}
