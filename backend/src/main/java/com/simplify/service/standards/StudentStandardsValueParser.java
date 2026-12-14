package com.simplify.service.standards;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class StudentStandardsValueParser {

    private StudentStandardsValueParser() {
    }

    static BigDecimal parseNumeric(String standardValue) {
        if (standardValue == null || standardValue.isBlank()) {
            return null;
        }
        String t = standardValue.trim().replace("%", "").trim();
        if (t.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(t).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
