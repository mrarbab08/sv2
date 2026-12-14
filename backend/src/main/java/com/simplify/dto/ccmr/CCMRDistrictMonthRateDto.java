package com.simplify.dto.ccmr;

import java.math.BigDecimal;

public class CCMRDistrictMonthRateDto {

    private BigDecimal gradeRate;
    private String month;
    private BigDecimal ccmrRate;

    public BigDecimal getGradeRate() {
        return gradeRate;
    }

    public void setGradeRate(BigDecimal gradeRate) {
        this.gradeRate = gradeRate;
    }

    public String getMonth() {
        return month;
    }

    public void setMonth(String month) {
        this.month = month;
    }

    public BigDecimal getCcmrRate() {
        return ccmrRate;
    }

    public void setCcmrRate(BigDecimal ccmrRate) {
        this.ccmrRate = ccmrRate;
    }
}
