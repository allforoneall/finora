package com.mark1.tax.planner.portfolio;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Everything the planners know about the user's money. Entered by the user; prices can come from AMFI. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Portfolio(@Valid @Size(max = 200) List<Holding> holdings, @Valid Finances finances) {

    public Portfolio {
        holdings = holdings == null ? List.of() : List.copyOf(holdings);
        finances = finances == null ? Finances.none() : finances;
    }

    public static Portfolio empty() {
        return new Portfolio(List.of(), Finances.none());
    }

    public BigDecimal value() {
        return holdings.stream().map(Holding::value).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** One investment, made of purchase lots that are sold oldest first. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Holding(
            @NotBlank @Size(max = 40) String id,
            @NotNull HoldingKind kind,
            @NotBlank @Size(max = 160) String name,
            @Size(max = 20) String symbol,
            /** AMFI scheme code, for mutual funds whose price comes from AMFI. */
            @Size(max = 12) String amfiCode,
            @NotNull @PositiveOrZero BigDecimal currentPrice,
            LocalDate priceAsOf,
            PriceSource priceSource,
            @PositiveOrZero @DecimalMax("10") BigDecimal exitLoadPercent,
            @PositiveOrZero Integer exitLoadDays,
            /** The user wants to hold on to this one, so planners only sell it if nothing else covers the need. */
            Boolean keep,
            @Valid @NotEmpty @Size(max = 500) List<Lot> lots
    ) {

        public Holding {
            priceSource = priceSource == null ? PriceSource.MANUAL : priceSource;
            lots = lots == null ? List.of() : lots.stream()
                    .sorted(java.util.Comparator.comparing(Lot::date))
                    .toList();
        }

        public boolean kept() {
            return Boolean.TRUE.equals(keep);
        }

        public BigDecimal units() {
            return lots.stream().map(Lot::units).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public BigDecimal value() {
            return units().multiply(currentPrice);
        }

        public BigDecimal cost() {
            return lots.stream().map(lot -> lot.units().multiply(lot.price())).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public Holding withPrice(BigDecimal price, LocalDate asOf, PriceSource source) {
            return new Holding(id, kind, name, symbol, amfiCode, price, asOf, source, exitLoadPercent, exitLoadDays, keep, lots);
        }
    }

    /** {@code fmv2018}: the price on 31 January 2018, for equity bought on or before then. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Lot(@NotNull @Positive BigDecimal units, @NotNull @PositiveOrZero BigDecimal price,
                      @NotNull LocalDate date, @PositiveOrZero BigDecimal fmv2018) {
    }

    /** {@code STATEMENT}: the NAV printed on an imported CAS, used when AMFI doesn't list the scheme. */
    public enum PriceSource { MANUAL, AMFI, STATEMENT }

    public enum RiskLevel { LOW, MODERATE, HIGH }

    /** All optional; planners say which assumption they used for anything missing. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Finances(
            @PositiveOrZero BigDecimal monthlyIncome,
            @PositiveOrZero BigDecimal monthlyExpenses,
            @PositiveOrZero BigDecimal emergencyFund,
            @PositiveOrZero BigDecimal existingEmis,
            RiskLevel risk,
            /** Rate on the next rupee of ordinary income, before cess. Worked out from the tax profile if missing. */
            @PositiveOrZero @DecimalMax("39") BigDecimal slabRatePercent,
            /** Equity long-term gains already booked this tax year, which use up the yearly exemption. */
            @PositiveOrZero BigDecimal ltcgBookedThisYear,
            @PositiveOrZero BigDecimal brokeragePerOrder,
            @PositiveOrZero BigDecimal dpChargePerScrip
    ) {

        public static Finances none() {
            return new Finances(null, null, null, null, null, null, null, null, null);
        }
    }
}
