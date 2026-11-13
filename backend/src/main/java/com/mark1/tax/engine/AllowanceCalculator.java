package com.mark1.tax.engine;

import com.mark1.tax.rules.TaxRules;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Exempt part of each salary allowance and perquisite, per regime. The new regime keeps only tour and transfer,
 * daily allowance on tour, official conveyance and the disabled employee's transport allowance; the meal and gift
 * limits are perquisite valuation rules, so they apply in both regimes.
 */
public final class AllowanceCalculator {

    /** One working day's meal for every working day of a year: 22 days a month. */
    public static final int DEFAULT_MEALS = 264;

    private AllowanceCalculator() {
    }

    public record Line(String key, String label, String section, BigDecimal received, BigDecimal exemptOld,
                       BigDecimal exemptNew, String note) {
    }

    /**
     * @param oldRegime  old-regime exemption, leave travel excluded
     * @param leaveTravel leave travel exemption, old regime only
     */
    public record Result(List<Line> lines, BigDecimal oldRegime, BigDecimal leaveTravel, BigDecimal newRegime,
                         BigDecimal received) {

        public static Result none() {
            return new Result(List.of(), Money.ZERO, Money.ZERO, Money.ZERO, Money.ZERO);
        }
    }

    public static Result calculate(TaxProfile profile, TaxRules rules) {
        Allowances a = profile.allowances();
        if (a.isEmpty()) {
            return Result.none();
        }
        TaxRules.AllowanceLimits limits = rules.allowances();
        String special = rules.label("allowances");
        String perquisite = rules.label("perquisites");
        List<Line> lines = new ArrayList<>();

        children(lines, "childrenEducation", "Children education allowance", a.childrenEducation(), a.educationChildren(),
                limits.childEducationMonthly(), limits.maxChildren(), special);
        children(lines, "hostel", "Children hostel allowance", a.hostel(), a.hostelChildren(),
                limits.childHostelMonthly(), limits.maxChildren(), special);
        spent(lines, "uniform", "Uniform allowance", a.uniform(), false, special);
        spent(lines, "helper", "Helper allowance", a.helper(), false, special);
        spent(lines, "academic", "Academic, research or training allowance", a.academic(), false, special);
        spent(lines, "tourAndTransfer", "Travel on tour or transfer", a.tourAndTransfer(), true, special);
        spent(lines, "dailyOnTour", "Daily allowance on tour", a.dailyOnTour(), true, special);
        spent(lines, "conveyance", "Conveyance for official duty", a.conveyance(), true, special);

        if (a.disabledTransport().signum() > 0) {
            boolean metro = Boolean.TRUE.equals(profile.metro());
            BigDecimal monthly = metro ? limits.disabledTransportMonthlyMetro() : limits.disabledTransportMonthly();
            BigDecimal exempt = Money.min(a.disabledTransport(), yearly(monthly));
            lines.add(new Line("disabledTransport", "Transport allowance (disabled employee)", special,
                    a.disabledTransport(), exempt, exempt,
                    "Up to " + Money.format(monthly) + " a month" + (limits.disabledTransportMonthly()
                            .compareTo(limits.disabledTransportMonthlyMetro()) == 0 ? "" : metro ? " in a metro city" : " outside metro cities")
                            + ", for an employee who is blind, deaf and dumb, or orthopaedically disabled. Exempt in both regimes."));
        }
        if (a.transportSystem().signum() > 0) {
            BigDecimal share = Money.roundRupee(Money.percent(a.transportSystem(), limits.transportSystemPercent()));
            BigDecimal exempt = Money.min(share, yearly(limits.transportSystemMonthly()));
            lines.add(new Line("transportSystem", "Running allowance, transport staff", special, a.transportSystem(), exempt,
                    Money.ZERO, limits.transportSystemPercent() + "% of the allowance, up to "
                    + Money.format(limits.transportSystemMonthly()) + " a month, if you get no daily allowance. Old regime only."));
        }
        area(lines, a.area(), profile.income().basicPlusDa(), limits, special, rules);

        if (a.mealVouchers().signum() > 0) {
            int meals = a.meals() == null || a.meals() <= 0 ? DEFAULT_MEALS : a.meals();
            BigDecimal exempt = Money.min(a.mealVouchers(), limits.mealPerMeal().multiply(BigDecimal.valueOf(meals)));
            lines.add(new Line("mealVouchers", "Meal vouchers or free meals at work", perquisite, a.mealVouchers(), exempt, exempt,
                    "Tax-free up to " + Money.format(limits.mealPerMeal()) + " a meal during working hours"
                            + (a.meals() == null ? ", counted for " + meals + " meals (one each working day)" : ", for " + meals + " meals")
                            + ". Applies in both regimes."));
        }
        if (a.employerGifts().signum() > 0) {
            boolean nil = a.employerGifts().compareTo(limits.giftNilBelow()) < 0;
            BigDecimal exempt = nil ? a.employerGifts() : Money.ZERO;
            lines.add(new Line("employerGifts", "Gifts and vouchers from your employer", perquisite, a.employerGifts(), exempt, exempt,
                    nil ? "Tax-free because the year's total is below " + Money.format(limits.giftNilBelow()) + ". Applies in both regimes."
                            : "Fully taxable: the year's total is " + Money.format(limits.giftNilBelow()) + " or more."));
        }

        BigDecimal lta = Money.ZERO;
        if (!a.leaveTravel().empty()) {
            lta = a.leaveTravel().exempt();
            lines.add(new Line("leaveTravel", "Leave travel allowance", rules.label("leaveTravel"), a.leaveTravel().received(),
                    lta, Money.ZERO, a.leaveTravel().spent().signum() == 0
                    ? "Enter the fare you paid for travel within India; only that part is exempt."
                    : "Exempt up to the economy air, AC first-class rail or bus fare, for two journeys in a block of four calendar years (2022 to 2025, then 2026 to 2029). Old regime only."));
        }

        BigDecimal old = Money.ZERO;
        BigDecimal newRegime = Money.ZERO;
        BigDecimal received = Money.ZERO;
        for (Line line : lines) {
            received = received.add(line.received());
            newRegime = newRegime.add(line.exemptNew());
            if (!"leaveTravel".equals(line.key())) {
                old = old.add(line.exemptOld());
            }
        }
        return new Result(List.copyOf(lines), old, lta, newRegime, received);
    }

    private static void children(List<Line> lines, String key, String label, BigDecimal received, Integer children,
                                 BigDecimal monthly, int maxChildren, String section) {
        if (received.signum() == 0) {
            return;
        }
        int counted = Math.min(children == null || children < 1 ? 1 : children, maxChildren);
        BigDecimal exempt = Money.min(received, yearly(monthly).multiply(BigDecimal.valueOf(counted)));
        String note = "Up to " + Money.format(monthly) + " a month per child, for up to " + maxChildren + " children";
        if (children == null) {
            note += "; counted for 1 child";
        } else if (children > maxChildren) {
            note += "; only " + maxChildren + " of your " + children + " children count";
        }
        lines.add(new Line(key, label, section, received, exempt, Money.ZERO, note + ". Old regime only."));
    }

    private static void spent(List<Line> lines, String key, String label, Allowances.Spent value, boolean bothRegimes,
                              String section) {
        if (value.empty()) {
            return;
        }
        BigDecimal exempt = value.exempt();
        String note = value.spent().signum() == 0
                ? "Only what you actually spent on it is exempt; enter that amount."
                : "Exempt up to what you actually spent" + (bothRegimes ? ", in both regimes." : ". Old regime only.");
        lines.add(new Line(key, label, section, value.received(), exempt, bothRegimes ? exempt : Money.ZERO, note));
    }

    private static void area(List<Line> lines, List<Allowances.AreaAllowance> entries, BigDecimal basic,
                             TaxRules.AllowanceLimits limits, String section, TaxRules rules) {
        boolean excludesRemote = entries.stream().anyMatch(e -> e.kind().excludesRemoteLocality());
        for (Allowances.AreaAllowance entry : entries) {
            if (entry.amount().signum() == 0) {
                continue;
            }
            Allowances.AreaKind kind = entry.kind();
            BigDecimal monthly = limits.areaMonthly().get(kind);
            Integer percent = limits.areaPercentOfBasic().get(kind);
            BigDecimal cap;
            String note;
            if (kind.remoteLocality() && excludesRemote) {
                cap = Money.ZERO;
                note = "Can't be claimed together with a field area, modified field area or counter-insurgency allowance.";
            } else if (monthly != null) {
                cap = monthly.multiply(BigDecimal.valueOf(entry.months()));
                note = "Up to " + Money.format(monthly) + " a month for " + entry.months() + " months. Old regime only.";
            } else if (percent != null) {
                cap = Money.roundRupee(Money.percent(basic, percent)
                        .multiply(BigDecimal.valueOf(entry.months())).divide(BigDecimal.valueOf(12), 2, java.math.RoundingMode.HALF_UP));
                note = "Up to " + percent + "% of basic pay for " + entry.months() + " months, worked out on your basic + DA. Old regime only.";
            } else {
                cap = Money.ZERO;
                note = "Not a listed allowance for " + rules.displayName() + ", so it is taxable.";
            }
            BigDecimal exempt = Money.min(entry.amount(), cap);
            lines.add(new Line("area:" + kind.name(), kind.label(), section, entry.amount(), exempt, Money.ZERO, note));
        }
    }

    private static BigDecimal yearly(BigDecimal monthly) {
        return monthly.multiply(BigDecimal.valueOf(12));
    }
}
