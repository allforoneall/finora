package com.mark1.tax.invoice;

public enum InvoiceCategory {
    LIFE_INSURANCE("investments", "Life insurance premium"),
    TUITION_FEES("investments", "Children's tuition fees"),
    INVESTMENT_80C("investments", "PPF, ELSS, tax-saver FD, or similar"),
    HOME_LOAN_PRINCIPAL("investments", "Home-loan principal"),
    HEALTH_INSURANCE_SELF("healthInsurance", "Health insurance for self, spouse, or children"),
    HEALTH_INSURANCE_PARENTS("healthInsurance", "Health insurance for parents"),
    PREVENTIVE_CHECKUP("healthInsurance", "Preventive health check-up"),
    SENIOR_MEDICAL_SELF("healthInsurance", "Medical bills of a senior citizen (self or spouse) with no health insurance"),
    SENIOR_MEDICAL_PARENTS("healthInsurance", "Medical bills of senior-citizen parents with no health insurance"),
    MEDICAL_TREATMENT("specifiedDisease", "Treatment of a specified disease"),
    DISABLED_DEPENDENT("disabledDependent", "Care of a dependant with a disability"),
    NPS("nps", "NPS Tier I contribution"),
    EDUCATION_LOAN_INTEREST("educationLoan", "Education-loan interest"),
    HOME_LOAN_INTEREST("housePropertyInterest", "Home-loan interest, self-occupied"),
    EV_LOAN_INTEREST("evLoan", "Electric-vehicle loan interest"),
    RENT("hra", "Rent receipt"),
    DONATION("donations", "Donation"),
    POLITICAL_DONATION("politicalDonation", "Contribution to a political party"),
    RESEARCH_DONATION("researchDonation", "Donation for scientific research or rural development"),
    SAVINGS_INTEREST("depositInterest", "Savings-account interest"),
    DEPOSIT_INTEREST("depositInterest", "Fixed or recurring deposit interest"),
    UTILITY(null, "Electricity, water or gas bill"),
    PHONE_INTERNET(null, "Phone or internet bill"),
    OTHER(null, "Other purchase");

    private final String sectionKey;
    private final String title;

    InvoiceCategory(String sectionKey, String title) {
        this.sectionKey = sectionKey;
        this.title = title;
    }

    public String sectionKey() {
        return sectionKey;
    }

    public String title() {
        return title;
    }

    public boolean deductible() {
        return sectionKey != null;
    }

    /** Interest earned: taxable income, with part of it deductible. */
    public boolean interest() {
        return this == SAVINGS_INTEREST || this == DEPOSIT_INTEREST;
    }
}
