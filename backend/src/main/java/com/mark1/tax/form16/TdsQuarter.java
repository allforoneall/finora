package com.mark1.tax.form16;

import java.math.BigDecimal;

public record TdsQuarter(String quarter, BigDecimal amountPaid, BigDecimal taxDeducted, BigDecimal taxDeposited) {
}
