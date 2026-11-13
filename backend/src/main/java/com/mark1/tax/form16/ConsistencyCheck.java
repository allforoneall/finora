package com.mark1.tax.form16;

import java.math.BigDecimal;

public record ConsistencyCheck(String name, boolean passed, BigDecimal printed, BigDecimal computed) {
}
