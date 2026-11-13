package com.mark1.tax.engine;

import java.math.BigDecimal;

public record Income(
        BigDecimal salarySection17_1,
        BigDecimal perquisites,
        BigDecimal profitsInLieu,
        BigDecimal salaryFromOtherEmployers,
        BigDecimal basicPlusDa,
        BigDecimal hraReceived,
        BigDecimal rentPaid,
        BigDecimal hraExemption,
        BigDecimal ltaExemption,
        BigDecimal otherExemptions,
        BigDecimal professionalTax,
        BigDecimal houseProperty,
        boolean housePropertyLetOut,
        BigDecimal otherIncome
) {

    public Income {
        salarySection17_1 = Money.nz(salarySection17_1);
        perquisites = Money.nz(perquisites);
        profitsInLieu = Money.nz(profitsInLieu);
        salaryFromOtherEmployers = Money.nz(salaryFromOtherEmployers);
        basicPlusDa = Money.nz(basicPlusDa);
        hraReceived = Money.nz(hraReceived);
        rentPaid = Money.nz(rentPaid);
        hraExemption = Money.nz(hraExemption);
        ltaExemption = Money.nz(ltaExemption);
        otherExemptions = Money.nz(otherExemptions);
        professionalTax = Money.nz(professionalTax);
        houseProperty = Money.nz(houseProperty);
        otherIncome = Money.nz(otherIncome);
    }

    public static Income none() {
        return new Income(null, null, null, null, null, null, null, null, null, null, null, null, false, null);
    }

    public BigDecimal grossSalary() {
        return salarySection17_1.add(perquisites).add(profitsInLieu).add(salaryFromOtherEmployers);
    }
}
