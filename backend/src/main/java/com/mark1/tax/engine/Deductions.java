package com.mark1.tax.engine;

import java.math.BigDecimal;

public record Deductions(
        BigDecimal section80C,
        BigDecimal section80CCC,
        BigDecimal section80CCD1,
        BigDecimal section80CCD1B,
        BigDecimal section80CCD2,
        /** Agniveer Corpus Fund contributions; allowed in full under both regimes. */
        BigDecimal section80CCH,
        BigDecimal section80D,
        BigDecimal section80E,
        BigDecimal section80G,
        BigDecimal section80TTA,
        BigDecimal familyPension,
        BigDecimal other,
        boolean selfSenior,
        boolean parentsCovered,
        boolean parentsSenior
) {

    public Deductions {
        section80C = Money.nz(section80C);
        section80CCC = Money.nz(section80CCC);
        section80CCD1 = Money.nz(section80CCD1);
        section80CCD1B = Money.nz(section80CCD1B);
        section80CCD2 = Money.nz(section80CCD2);
        section80CCH = Money.nz(section80CCH);
        section80D = Money.nz(section80D);
        section80E = Money.nz(section80E);
        section80G = Money.nz(section80G);
        section80TTA = Money.nz(section80TTA);
        familyPension = Money.nz(familyPension);
        other = Money.nz(other);
    }

    public static Deductions none() {
        return new Deductions(null, null, null, null, null, null, null, null, null, null, null, null, false, false, false);
    }

    public Deductions withSection80C(BigDecimal value) {
        return new Deductions(value, section80CCC, section80CCD1, section80CCD1B, section80CCD2, section80CCH, section80D, section80E, section80G, section80TTA, familyPension, other, selfSenior, parentsCovered, parentsSenior);
    }

    public Deductions withSection80CCD1B(BigDecimal value) {
        return new Deductions(section80C, section80CCC, section80CCD1, value, section80CCD2, section80CCH, section80D, section80E, section80G, section80TTA, familyPension, other, selfSenior, parentsCovered, parentsSenior);
    }

    public Deductions withSection80CCD2(BigDecimal value) {
        return new Deductions(section80C, section80CCC, section80CCD1, section80CCD1B, value, section80CCH, section80D, section80E, section80G, section80TTA, familyPension, other, selfSenior, parentsCovered, parentsSenior);
    }

    public Deductions withSection80D(BigDecimal value) {
        return new Deductions(section80C, section80CCC, section80CCD1, section80CCD1B, section80CCD2, section80CCH, value, section80E, section80G, section80TTA, familyPension, other, selfSenior, parentsCovered, parentsSenior);
    }
}
