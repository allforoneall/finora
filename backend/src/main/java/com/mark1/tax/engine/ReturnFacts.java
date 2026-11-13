package com.mark1.tax.engine;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

/** Answers that decide which ITR form a person can file. Null means not answered. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReturnFacts(
        Boolean companyDirector,
        Boolean unlistedShares,
        /** Assets or signing authority outside India, or income from outside India. */
        Boolean foreignAssetsOrIncome,
        Boolean shortTermCapitalGains,
        /** Long-term gains on listed shares and equity funds (section 112A). */
        BigDecimal longTermGains112A,
        /** Long-term gains on anything else, such as property, gold or debt funds. */
        Boolean otherCapitalGains,
        BusinessIncome businessIncome,
        Integer houseProperties,
        BigDecimal agriculturalIncome,
        /** Losses brought forward from earlier years or to be carried forward. */
        Boolean carriedForwardLosses,
        /** Tax on ESOPs from an eligible start-up deferred. */
        Boolean esopTaxDeferred,
        /** TDS on cash withdrawals under section 194N. */
        Boolean cashWithdrawalTds
) {

    public enum BusinessIncome {
        NONE,
        /** Presumptive income under 44AD, 44ADA or 44AE. */
        PRESUMPTIVE,
        REGULAR
    }

    public static ReturnFacts none() {
        return new ReturnFacts(null, null, null, null, null, null, null, null, null, null, null, null);
    }

    public BusinessIncome business() {
        return businessIncome == null ? BusinessIncome.NONE : businessIncome;
    }
}
