package com.mark1.tax.planner.tax;

import com.mark1.tax.planner.PlannerRules;
import com.mark1.tax.planner.portfolio.HoldingKind;
import com.mark1.tax.planner.portfolio.Portfolio.Finances;
import com.mark1.tax.planner.portfolio.Portfolio.Holding;
import com.mark1.tax.planner.portfolio.Portfolio.Lot;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** Works out what selling part of a holding yields: lots used oldest first (FIFO), exit load, STT and other charges. */
@Component
public class SaleSimulator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final PlannerRules rules;

    public SaleSimulator(PlannerRules rules) {
        this.rules = rules;
    }

    /** Sells units worth {@code grossValue} at today's price, capped at what the holding has. */
    public HoldingSale sell(Holding holding, BigDecimal grossValue, LocalDate today, Finances finances) {
        BigDecimal price = holding.currentPrice();
        if (price.signum() <= 0 || grossValue.signum() <= 0) {
            return HoldingSale.none(holding);
        }
        BigDecimal wanted = grossValue.divide(price, 6, RoundingMode.HALF_UP).min(holding.units());
        return sellUnits(holding, wanted, today, finances);
    }

    public HoldingSale sellAll(Holding holding, LocalDate today, Finances finances) {
        return sellUnits(holding, holding.units(), today, finances);
    }

    private HoldingSale sellUnits(Holding holding, BigDecimal units, LocalDate today, Finances finances) {
        List<LotSale> sold = new ArrayList<>();
        BigDecimal left = units;
        for (Lot lot : holding.lots()) {
            if (left.signum() <= 0) {
                break;
            }
            BigDecimal take = lot.units().min(left);
            sold.add(lotSale(holding, lot, take, today));
            left = left.subtract(take);
        }
        BigDecimal gross = sold.stream().map(LotSale::saleValue).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal exitLoad = sold.stream().map(LotSale::exitLoad).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal charges = charges(holding.kind(), gross, finances);
        return new HoldingSale(holding.id(), holding.name(), holding.kind(), units.subtract(left), gross, exitLoad, charges, sold);
    }

    public LotSale lotSale(Holding holding, Lot lot, BigDecimal units, LocalDate today) {
        PlannerRules.CapitalGains cg = rules.capitalGains();
        BigDecimal value = units.multiply(holding.currentPrice());
        long daysHeld = ChronoUnit.DAYS.between(lot.date(), today);
        BigDecimal exitLoad = BigDecimal.ZERO;
        if (holding.exitLoadPercent() != null && holding.exitLoadDays() != null && daysHeld < holding.exitLoadDays()) {
            exitLoad = percent(value, holding.exitLoadPercent());
        }
        BigDecimal unitCost = lot.price();
        if (holding.kind().equity() && lot.fmv2018() != null && !lot.date().isAfter(cg.grandfatherDate())) {
            unitCost = unitCost.max(lot.fmv2018().min(holding.currentPrice()));
        }
        BigDecimal cost = units.multiply(unitCost);
        GainBucket bucket = bucket(holding.kind(), lot.date(), today);
        Integer daysToLongTerm = null;
        if (!bucket.longTerm()) {
            LocalDate longFrom = longTermFrom(holding.kind(), lot.date());
            if (longFrom != null) {
                daysToLongTerm = (int) ChronoUnit.DAYS.between(today, longFrom);
            }
        }
        BigDecimal gain = value.subtract(exitLoad).subtract(cost);
        return new LotSale(lot.date(), units, cost, value, exitLoad, gain, bucket, daysToLongTerm);
    }

    /** The bucket a sale today falls in. "More than 12 months" means from the day after the anniversary. */
    public GainBucket bucket(HoldingKind kind, LocalDate bought, LocalDate sold) {
        LocalDate longFrom = longTermFrom(kind, bought);
        boolean longTerm = longFrom != null && !sold.isBefore(longFrom);
        if (kind.equity()) {
            return longTerm ? GainBucket.EQUITY_LONG : GainBucket.EQUITY_SHORT;
        }
        return longTerm ? GainBucket.OTHER_LONG : GainBucket.SLAB;
    }

    /** First day a sale counts as long-term, or null if it never does (debt funds bought from April 2023). */
    public LocalDate longTermFrom(HoldingKind kind, LocalDate bought) {
        PlannerRules.CapitalGains cg = rules.capitalGains();
        return switch (kind) {
            case STOCK, EQUITY_FUND, EQUITY_ETF, GOLD_ETF -> bought.plusMonths(cg.listedLongTermAfterMonths()).plusDays(1);
            case DEBT_FUND -> bought.isBefore(cg.debtFundSlabFrom())
                    ? bought.plusMonths(cg.unlistedLongTermAfterMonths()).plusDays(1)
                    : null;
            case OTHER_FUND -> bought.plusMonths(cg.unlistedLongTermAfterMonths()).plusDays(1);
        };
    }

    /** STT, exchange and SEBI fees, brokerage with GST, and the depository charge for exchange sales. */
    public BigDecimal charges(HoldingKind kind, BigDecimal gross, Finances finances) {
        if (gross.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        PlannerRules.Charges c = rules.charges();
        BigDecimal stt = switch (kind) {
            case STOCK -> percent(gross, c.sttDeliverySellPercent());
            case EQUITY_ETF, EQUITY_FUND -> percent(gross, c.sttEquityFundSellPercent());
            default -> BigDecimal.ZERO;
        };
        if (!kind.exchangeTraded()) {
            return stt.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal brokerage = finances.brokeragePerOrder() != null ? finances.brokeragePerOrder() : c.brokeragePerOrder();
        BigDecimal dp = finances.dpChargePerScrip() != null ? finances.dpChargePerScrip() : c.dpChargePerScrip();
        BigDecimal fees = percent(gross, c.exchangeTransactionPercent()).add(percent(gross, c.sebiFeePercent())).add(brokerage);
        BigDecimal gst = percent(fees, c.gstPercent());
        return stt.add(fees).add(gst).add(dp).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal percent(BigDecimal value, BigDecimal percent) {
        return value.multiply(percent).divide(HUNDRED, 6, RoundingMode.HALF_UP);
    }

    /** {@code daysToLongTerm} is set for short-term lots that will turn long-term. */
    public record LotSale(LocalDate bought, BigDecimal units, BigDecimal cost, BigDecimal saleValue, BigDecimal exitLoad,
                          BigDecimal gain, GainBucket bucket, Integer daysToLongTerm) {
    }

    public record HoldingSale(String holdingId, String name, HoldingKind kind, BigDecimal units, BigDecimal gross,
                              BigDecimal exitLoad, BigDecimal charges, List<LotSale> lots) {

        static HoldingSale none(Holding holding) {
            return new HoldingSale(holding.id(), holding.name(), holding.kind(), BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO, List.of());
        }

        /** What reaches the bank account; tax is paid later, with the return or as advance tax. */
        public BigDecimal net() {
            return gross.subtract(exitLoad).subtract(charges);
        }

        public BigDecimal shortTermGain() {
            return lots.stream().filter(l -> !l.bucket().longTerm()).map(LotSale::gain).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public BigDecimal longTermGain() {
            return lots.stream().filter(l -> l.bucket().longTerm()).map(LotSale::gain).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }
}
