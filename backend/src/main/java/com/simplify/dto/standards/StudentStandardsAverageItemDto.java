package com.simplify.dto.standards;

import java.math.BigDecimal;

public class StudentStandardsAverageItemDto {

    private String standardCode;
    private BigDecimal average;

    public String getStandardCode() {
        return standardCode;
    }

    public void setStandardCode(String standardCode) {
        this.standardCode = standardCode;
    }

    public BigDecimal getAverage() {
        return average;
    }

    public void setAverage(BigDecimal average) {
        this.average = average;
    }
}
