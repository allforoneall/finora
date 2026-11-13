package com.mark1.tax.invoice;

import com.mark1.tax.engine.AgeGroup;
import com.mark1.tax.engine.Income;
import com.mark1.tax.engine.Money;
import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.TaxCalculator;
import com.mark1.tax.engine.TaxComparison;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.engine.TaxResult;
import com.mark1.tax.rules.TaxRules;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Plain-language account of what one bill does for the user's tax: section, limit, regime and rupees. */
final class BillExplainer {

    private static final BigDecimal LANDLORD_PAN_RENT = Money.rupees(100000);

    private BillExplainer() {
    }

    /** What changes when the bill is added: leave-one-out figures. */
    record Effect(BigDecimal deduction, BigDecimal oldSaving, BigDecimal newSaving, BigDecimal bestSaving,
                  boolean makesOldCheaper, TaxComparison with) {

        static Effect between(TaxComparison without, TaxComparison with) {
            BigDecimal deduction = beforeRounding(without.oldRegime()).subtract(beforeRounding(with.oldRegime()));
            BigDecimal oldSaving = without.oldRegime().totalTaxLiability().subtract(with.oldRegime().totalTaxLiability());
            BigDecimal newSaving = without.newRegime().totalTaxLiability().subtract(with.newRegime().totalTaxLiability());
            BigDecimal bestSaving = best(without).subtract(best(with));
            boolean flips = without.recommendedRegime() == Regime.NEW && with.recommendedRegime() == Regime.OLD;
            return new Effect(Money.max(Money.ZERO, deduction), Money.max(Money.ZERO, oldSaving),
                    Money.max(Money.ZERO, newSaving), Money.max(Money.ZERO, bestSaving), flips, with);
        }

        private static BigDecimal beforeRounding(TaxResult result) {
            return Money.max(Money.ZERO, result.grossTotalIncome().subtract(result.chapterViaDeductions()));
        }

        private static BigDecimal best(TaxComparison comparison) {
            return comparison.oldRegime().totalTaxLiability().min(comparison.newRegime().totalTaxLiability());
        }
    }

    /**
     * @param after  the profile with every counted bill applied, or null when the year has no profile
     * @param effect null when the bill is not counted or there is no profile
     */
    static SavingsReport.InvoiceOutcome outcome(Invoice invoice, String reason, Effect effect, TaxProfile after, TaxRules rules) {
        InvoiceCategory category = invoice.getCategory();
        boolean counted = reason == null;
        String section = category.deductible() ? rules.label(category.sectionKey()) : null;
        boolean senior = after != null && after.ageGroup() != AgeGroup.BELOW_60;
        boolean taxableOnly = category == InvoiceCategory.DEPOSIT_INTEREST && after != null && !senior;
        if (category == InvoiceCategory.RENT && after != null && !TaxCalculator.hasHra(after.income())) {
            section = rules.label("rentWithoutHra");
        }
        if (category.interest()) {
            section = taxableOnly ? null : rules.label(senior || category == InvoiceCategory.DEPOSIT_INTEREST
                    ? "depositInterestSenior" : "depositInterest");
        }
        if (category == InvoiceCategory.HOME_LOAN_INTEREST && !SavingsCalculator.repairLimited(invoice, rules)) {
            if (SavingsCalculator.within(invoice.getLoanSanctionedOn(), SavingsCalculator.FIRST_HOME_FROM, SavingsCalculator.FIRST_HOME_UNTIL)) {
                section = section + " + " + rules.label("firstHomeLoan");
            } else if (SavingsCalculator.within(invoice.getLoanSanctionedOn(), SavingsCalculator.AFFORDABLE_HOME_FROM, SavingsCalculator.AFFORDABLE_HOME_UNTIL)) {
                section = section + " + " + rules.label("affordableHomeLoan");
            }
        }
        List<Regime> regimes = category.deductible() && !taxableOnly ? List.of(Regime.OLD) : List.of();

        List<String> details = new ArrayList<>();
        if (category == InvoiceCategory.RENT) {
            details.addAll(rent(after, effect, rules));
        } else {
            details.add(about(category, rules));
            details.addAll(specifics(invoice, rules));
        }
        if (category.interest()) {
            details.add("The interest itself is taxable in both regimes. Report it under Income from other sources; the TDS your bank cut shows in Form 26AS.");
        }
        if (category.deductible() && !taxableOnly) {
            details.add(category == InvoiceCategory.HOME_LOAN_INTEREST
                    ? "Only the old regime allows this. The new regime, which is the default, allows home-loan interest only on a let-out house."
                    : "Only the old regime allows this. The new regime, which is the default, gives no deduction for it.");
        }
        if (!counted) {
            if (category.deductible()) {
                details.add(reason);
            }
        } else if (after == null) {
            details.add("Upload your Form 16 for " + rules.displayName() + " to see exactly how much this saves you.");
        } else if (effect != null) {
            details.addAll(verdict(effect));
        }

        return new SavingsReport.InvoiceOutcome(invoice.getId(), category, invoice.getSeller(), invoice.getAmount(),
                counted, !counted ? reason : taxableOnly ? "Counted as taxable interest income." : "Counted under section " + section + ".",
                section, regimes,
                effect == null ? null : effect.deduction(),
                effect == null ? null : effect.oldSaving(),
                effect == null ? null : effect.newSaving(),
                effect == null ? null : effect.bestSaving(),
                taxableOnly ? "Taxable interest · no deduction below 60" : headline(category, counted, section, effect, after),
                List.copyOf(details));
    }

    /** Lines that depend on what this particular bill says, not just its category. */
    private static List<String> specifics(Invoice invoice, TaxRules rules) {
        TaxRules.Limits l = rules.limits();
        List<String> lines = new ArrayList<>();
        switch (invoice.getCategory()) {
            case HOME_LOAN_INTEREST -> {
                LocalDate sanctioned = invoice.getLoanSanctionedOn();
                if (invoice.isRepairLoan()) {
                    lines.add("This loan is for repairs or renovation, so the limit is " + Money.format(l.repairLoanInterest())
                            + " a year instead of " + Money.format(l.selfOccupiedInterest()) + ".");
                } else if (SavingsCalculator.repairLimited(invoice, rules)) {
                    lines.add("This loan was taken before 1 April 1999, so the limit is " + Money.format(l.repairLoanInterest()) + " a year.");
                } else if (SavingsCalculator.within(sanctioned, SavingsCalculator.FIRST_HOME_FROM, SavingsCalculator.FIRST_HOME_UNTIL)) {
                    lines.add("Sanctioned in 2016-17, so interest above the " + Money.format(l.selfOccupiedInterest())
                            + " limit can be claimed under section " + rules.label("firstHomeLoan") + ", up to " + Money.format(l.firstHomeLoanInterest())
                            + ", if it is your first house, the loan was up to ₹35,00,000 and the house cost up to ₹50,00,000.");
                } else if (SavingsCalculator.within(sanctioned, SavingsCalculator.AFFORDABLE_HOME_FROM, SavingsCalculator.AFFORDABLE_HOME_UNTIL)) {
                    lines.add("Sanctioned between April 2019 and March 2022, so interest above the " + Money.format(l.selfOccupiedInterest())
                            + " limit can be claimed under section " + rules.label("affordableHomeLoan") + ", up to " + Money.format(l.affordableHomeLoanInterest())
                            + ", if it is your first house and its stamp-duty value is up to ₹45,00,000.");
                } else if (sanctioned == null) {
                    lines.add("Add the loan's sanction date: loans sanctioned in 2016-17 or between April 2019 and March 2022 can claim more interest under section "
                            + rules.label("firstHomeLoan") + " or " + rules.label("affordableHomeLoan") + ".");
                }
            }
            case DISABLED_DEPENDENT -> lines.add(invoice.isSevereDisability()
                    ? "You marked the disability as 80% or more, so the deduction is " + Money.format(l.severeDisability()) + "."
                    : "You marked the disability as 40% or more, so the deduction is " + Money.format(l.disability())
                    + ". It is " + Money.format(l.severeDisability()) + " if the certificate says 80% or more.");
            default -> {
            }
        }
        return lines;
    }

    private static String headline(InvoiceCategory category, boolean counted, String section, Effect effect, TaxProfile after) {
        if (!category.deductible()) {
            return "No income-tax benefit";
        }
        if (!counted) {
            return "Not counted";
        }
        if (after == null || effect == null) {
            return "Section " + section + " · old regime only";
        }
        if (effect.bestSaving().signum() > 0) {
            return "Lowers your tax by " + Money.format(effect.bestSaving());
        }
        if (effect.oldSaving().signum() > 0) {
            return "Saves " + Money.format(effect.oldSaving()) + " in the old regime";
        }
        if (effect.deduction().signum() > 0) {
            return "Deduction of " + Money.format(effect.deduction()) + " in the old regime";
        }
        return "Section " + section + " limit already used";
    }

    private static List<String> verdict(Effect effect) {
        List<String> lines = new ArrayList<>();
        if (effect.deduction().signum() <= 0) {
            lines.add("Right now this bill adds nothing: the section limit is already used up by your Form 16 and your other bills.");
            return lines;
        }
        lines.add("In the old regime it lowers your taxable income by " + Money.format(effect.deduction())
                + (effect.oldSaving().signum() > 0
                        ? ", which saves " + Money.format(effect.oldSaving()) + " in tax."
                        : ". Your old-regime tax is already nil, so there is nothing more to save."));
        TaxComparison with = effect.with();
        if (effect.bestSaving().signum() > 0) {
            lines.add(effect.makesOldCheaper()
                    ? "With this bill the old regime becomes cheaper than the new one. Choose the old regime when you file; your tax goes down by " + Money.format(effect.bestSaving()) + "."
                    : "The old regime is your cheaper choice, so this bill lowers the tax you pay by " + Money.format(effect.bestSaving()) + ".");
        } else if (with.recommendedRegime() == Regime.NEW) {
            BigDecimal gap = with.oldRegime().totalTaxLiability().subtract(with.newRegime().totalTaxLiability());
            lines.add("The new regime is still cheaper for you by " + Money.format(gap)
                    + ", so this does not lower the tax you pay unless more deductions make the old regime cheaper. Keep the bill in case they do.");
        }
        return lines;
    }

    private static String about(InvoiceCategory category, TaxRules rules) {
        TaxRules.Limits l = rules.limits();
        String s = category.deductible() ? rules.label(category.sectionKey()) : "";
        return switch (category) {
            case LIFE_INSURANCE, TUITION_FEES, INVESTMENT_80C, HOME_LOAN_PRINCIPAL ->
                    "Section " + s + " allows up to " + Money.format(l.section80cCombined())
                            + " a year in total for life insurance, PF, PPF, ELSS, tax-saver FDs, children's tuition fees and home-loan principal."
                            + " The return asks for the policy or document number.";
            case HEALTH_INSURANCE_SELF, HEALTH_INSURANCE_PARENTS, PREVENTIVE_CHECKUP ->
                    "Section " + s + " allows up to " + Money.format(l.section80dSelf()) + " for you, your spouse and children ("
                            + Money.format(l.section80dSelfSenior()) + " if you are 60 or older) and another "
                            + Money.format(l.section80dParents()) + " for parents (" + Money.format(l.section80dParentsSenior())
                            + " if they are 60 or older). Check-ups up to " + Money.format(l.preventiveCheckup())
                            + " count within these. Premiums paid in cash don't count. The return asks for the insurer and policy number.";
            case MEDICAL_TREATMENT ->
                    "Section " + s + " allows up to " + Money.format(l.specifiedDisease()) + " a year ("
                            + Money.format(l.specifiedDiseaseSenior()) + " if the patient is 60 or older) for diseases listed in the rules,"
                            + " such as cancer, chronic kidney failure or serious neurological illness, for you or a dependant."
                            + " You need a specialist's prescription, and any insurance payout is subtracted.";
            case NPS ->
                    "Section " + s + "(1B) allows up to " + Money.format(l.section80ccd1b()) + " of your own NPS Tier I contributions, on top of the "
                            + Money.format(l.section80cCombined()) + " Section " + rules.label("investments") + " limit."
                            + " The return asks for your PRAN.";
            case EDUCATION_LOAN_INTEREST ->
                    "Section " + s + " allows all the interest, with no upper limit, for up to 8 years from the year repayment starts."
                            + " The loan must be from a bank or approved institution, for higher education for you, your spouse or your children.";
            case HOME_LOAN_INTEREST ->
                    "Section " + s + " allows up to " + Money.format(l.selfOccupiedInterest()) + " of interest a year on a house you live in"
                            + " (" + Money.format(l.repairLoanInterest()) + " for repair loans), if it was bought or built within 5 years."
                            + " The return asks for the lender, loan account number, sanction date and the amount outstanding.";
            case SENIOR_MEDICAL_SELF, SENIOR_MEDICAL_PARENTS ->
                    "Section " + s + " allows medical bills of a senior citizen (60 or older) who has no health insurance, up to "
                            + Money.format(l.section80dSelfSenior()) + " a year for you and your spouse and another "
                            + Money.format(l.section80dParentsSenior()) + " for parents. Check-ups count within the same limit."
                            + " Pay by card, UPI or bank transfer; cash bills don't count.";
            case DISABLED_DEPENDENT ->
                    "Section " + s + " gives a flat " + Money.format(l.disability()) + " (" + Money.format(l.severeDisability())
                            + " for 80% or more disability), whatever you spend, for treatment, training or rehabilitation of a dependant with a disability,"
                            + " or for an approved insurance scheme for them. The return asks for the dependant's PAN, Aadhaar and disability details.";
            case RESEARCH_DONATION ->
                    "Section " + s + " allows 100% of donations to approved research associations, universities or institutions for scientific,"
                            + " social-science or statistical research, rural development, conservation or afforestation."
                            + " Cash above " + Money.format(l.donationCashLimit()) + " doesn't count, and it isn't allowed if you have business income.";
            case SAVINGS_INTEREST ->
                    "Savings-account interest is taxable income. Below 60, section " + rules.label("depositInterest") + " makes up to "
                            + Money.format(l.section80tta()) + " of it tax-free; at 60 or older, section " + rules.label("depositInterestSenior")
                            + " covers up to " + Money.format(l.section80ttb()) + " of interest on all your deposits.";
            case DEPOSIT_INTEREST ->
                    "Fixed and recurring deposit interest is taxable income. At 60 or older, section " + rules.label("depositInterestSenior")
                            + " makes up to " + Money.format(l.section80ttb()) + " of deposit interest tax-free. Below 60 there is no deduction;"
                            + " if your income is below the taxable limit, give the bank Form 15G (Form 15H at 60 or older) so it doesn't cut TDS.";
            case EV_LOAN_INTEREST ->
                    "Section " + s + " allows up to " + Money.format(l.evLoanInterest()) + " of interest a year, but only on a loan sanctioned"
                            + " between 1 April 2019 and 31 March 2023. The return asks for the vehicle's registration number.";
            case DONATION ->
                    "Section " + s + " allows 50% or 100% of a donation, depending on the fund, and many funds are also capped at 10% of your income."
                            + " Cash donations above " + Money.format(l.donationCashLimit()) + " don't count. Keep the receipt with the trust's PAN and registration number.";
            case POLITICAL_DONATION ->
                    "Section " + s + " allows the full amount given to a registered political party or electoral trust, if paid by bank transfer, UPI or cheque."
                            + " Nothing paid in cash counts.";
            case UTILITY ->
                    "Electricity, water and gas bills don't reduce income tax under either regime."
                            + " If the bill is for a home you rent, keep it: it is useful proof of address for your rent claim.";
            case PHONE_INTERNET ->
                    "Your own phone or internet bill isn't deductible under either regime."
                            + " If your employer reimburses it, the reimbursement is tax-free in both regimes, so ask HR whether your salary can include it.";
            case OTHER ->
                    "GST on ordinary purchases such as phones, clothes or groceries doesn't reduce income tax.";
            case RENT -> throw new IllegalArgumentException("Rent is explained by rent().");
        };
    }

    private static List<String> rent(TaxProfile after, Effect effect, TaxRules rules) {
        List<String> lines = new ArrayList<>();
        String cities = rules.metroCityList();
        if (after == null) {
            lines.add("Rent lowers tax only in the old regime: through the HRA exemption (section " + rules.label("hra")
                    + ") if your salary includes HRA, or under section " + rules.label("rentWithoutHra")
                    + " (up to " + Money.format(yearlyCap(rules)) + " a year) if it doesn't. The HRA limit is 50% of basic pay in "
                    + cities + ", and 40% elsewhere.");
            return lines;
        }
        Income i = after.income();
        lines.add("Rent paid this year across your rent bills: " + Money.format(i.rentPaid()) + ".");
        if (TaxCalculator.hasHra(i)) {
            lines.add("Your salary includes HRA, so rent counts through the HRA exemption, section " + rules.label("hra") + ".");
            if (i.hraReceived().signum() == 0) {
                lines.add("Your Form 16 already shows an HRA exemption of " + Money.format(i.hraExemption())
                        + ". Add the HRA you receive on the Income screen to have Finora recalculate it with these rent bills.");
            } else if (i.basicPlusDa().signum() == 0) {
                lines.add("Add your basic pay (and DA) on the Income screen to work out the exemption.");
            } else {
                boolean metro = Boolean.TRUE.equals(after.metro());
                int percent = metro ? 50 : 40;
                BigDecimal rentOverTen = Money.max(Money.ZERO, i.rentPaid().subtract(Money.percent(i.basicPlusDa(), 10)));
                BigDecimal cityLimit = Money.percent(i.basicPlusDa(), percent);
                BigDecimal exempt = Money.roundRupee(i.hraReceived().min(rentOverTen).min(cityLimit));
                lines.add("The tax-free part is the smallest of: HRA received, " + Money.format(i.hraReceived())
                        + "; rent minus 10% of basic pay, " + Money.format(rentOverTen)
                        + "; and " + percent + "% of basic pay, " + Money.format(cityLimit)
                        + ". That makes " + Money.format(exempt) + " of your HRA tax-free.");
            }
            if (after.metro() == null) {
                lines.add("Your city isn't set, so the 40% limit is used. It is 50% if you live in " + cities + ".");
            } else if (after.metro()) {
                lines.add("Your home is in one of " + cities.replace(" or ", ", ") + ", so the 50% limit applies.");
            } else {
                lines.add("Your home is outside " + cities + ", so the 40% limit applies.");
            }
            if (i.rentPaid().compareTo(LANDLORD_PAN_RENT) > 0) {
                lines.add("Rent is above " + Money.format(LANDLORD_PAN_RENT) + " a year, so give your employer the landlord's PAN.");
            }
        } else {
            lines.add("Your salary has no HRA, so rent is claimed under section " + rules.label("rentWithoutHra") + " instead.");
            if (effect != null) {
                TaxResult old = effect.with().oldRegime();
                BigDecimal before = Money.max(Money.ZERO,
                        old.grossTotalIncome().subtract(old.chapterViaDeductions().subtract(old.rentWithoutHra())));
                BigDecimal rentOverTen = Money.max(Money.ZERO, i.rentPaid().subtract(Money.percent(before, 10)));
                lines.add("The deduction is the smallest of: rent minus 10% of total income, " + Money.format(rentOverTen)
                        + "; " + Money.format(rules.limits().rentWithoutHraMonthly()) + " a month, " + Money.format(yearlyCap(rules))
                        + " a year; and 25% of total income, " + Money.format(Money.percent(before, 25))
                        + ". That makes " + Money.format(old.rentWithoutHra()) + ".");
            }
            lines.add("You can't claim it if you, your spouse or a minor child own a house in the city where you live or work."
                    + " File Form 10BA on the e-filing portal before your return.");
        }
        return lines;
    }

    private static BigDecimal yearlyCap(TaxRules rules) {
        return rules.limits().rentWithoutHraMonthly().multiply(BigDecimal.valueOf(12));
    }
}
