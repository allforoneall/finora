package com.mark1.tax.engine;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TaxProfile(
        @NotBlank String year,
        AgeGroup ageGroup,
        Boolean resident,
        Boolean metro,
        Regime selectedRegime,
        Income income,
        Deductions deductions,
        BigDecimal tds,
        BigDecimal formDeclaredTax,
        /** Central or state government employer: 14% employer-NPS limit in both regimes. */
        Boolean governmentEmployer,
        /** The taxpayer's own certified disability (section 80U). */
        Disability disability,
        ReturnFacts returnFacts,
        /** Salary allowances and perquisites, itemised, for their exempt parts. */
        Allowances allowances
) {

    @JsonCreator
    public TaxProfile {
        if (ageGroup == null) {
            ageGroup = AgeGroup.BELOW_60;
        }
        if (income == null) {
            income = Income.none();
        }
        if (deductions == null) {
            deductions = Deductions.none();
        }
        tds = Money.nz(tds);
        formDeclaredTax = formDeclaredTax == null ? null : Money.roundRupee(formDeclaredTax);
        if (disability == null) {
            disability = Disability.NONE;
        }
        if (returnFacts == null) {
            returnFacts = ReturnFacts.none();
        }
        if (allowances == null) {
            allowances = Allowances.none();
        }
    }

    public TaxProfile(String year, AgeGroup ageGroup, Boolean resident, Boolean metro, Regime selectedRegime,
                      Income income, Deductions deductions, BigDecimal tds, BigDecimal formDeclaredTax) {
        this(year, ageGroup, resident, metro, selectedRegime, income, deductions, tds, formDeclaredTax, null, null, null, null);
    }

    public TaxProfile(String year, AgeGroup ageGroup, Boolean resident, Boolean metro, Regime selectedRegime,
                      Income income, Deductions deductions, BigDecimal tds, BigDecimal formDeclaredTax,
                      Boolean governmentEmployer, Disability disability, ReturnFacts returnFacts) {
        this(year, ageGroup, resident, metro, selectedRegime, income, deductions, tds, formDeclaredTax,
                governmentEmployer, disability, returnFacts, null);
    }

    public boolean residentTaxpayer() {
        return resident == null || resident;
    }

    public boolean government() {
        return Boolean.TRUE.equals(governmentEmployer);
    }

    public TaxProfile withDeductions(Deductions updated) {
        return new TaxProfile(year, ageGroup, resident, metro, selectedRegime, income, updated, tds, formDeclaredTax,
                governmentEmployer, disability, returnFacts, allowances);
    }

    public TaxProfile withMetro(Boolean updated) {
        return new TaxProfile(year, ageGroup, resident, updated, selectedRegime, income, deductions, tds, formDeclaredTax,
                governmentEmployer, disability, returnFacts, allowances);
    }

    public TaxProfile withIncome(Income updated) {
        return new TaxProfile(year, ageGroup, resident, metro, selectedRegime, updated, deductions, tds, formDeclaredTax,
                governmentEmployer, disability, returnFacts, allowances);
    }

    public TaxProfile withGovernmentEmployer(Boolean updated) {
        return new TaxProfile(year, ageGroup, resident, metro, selectedRegime, income, deductions, tds, formDeclaredTax,
                updated, disability, returnFacts, allowances);
    }

    public TaxProfile withReturnFacts(ReturnFacts updated) {
        return new TaxProfile(year, ageGroup, resident, metro, selectedRegime, income, deductions, tds, formDeclaredTax,
                governmentEmployer, disability, updated, allowances);
    }

    public TaxProfile withAllowances(Allowances updated) {
        return new TaxProfile(year, ageGroup, resident, metro, selectedRegime, income, deductions, tds, formDeclaredTax,
                governmentEmployer, disability, returnFacts, updated);
    }
}
