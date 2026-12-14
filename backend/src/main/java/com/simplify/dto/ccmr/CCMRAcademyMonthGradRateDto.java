package com.simplify.dto.ccmr;

import java.math.BigDecimal;

public class CCMRAcademyMonthGradRateDto {

    private String calendarMonth;
    private BigDecimal gradRate;
    private BigDecimal ccmrRate;

    public String getCalendarMonth() {
        return calendarMonth;
    }

    public void setCalendarMonth(String calendarMonth) {
        this.calendarMonth = calendarMonth;
    }

    public BigDecimal getGradRate() {
        return gradRate;
    }

    public void setGradRate(BigDecimal gradRate) {
        this.gradRate = gradRate;
    }

    public BigDecimal getCcmrRate() {
        return ccmrRate;
    }

    public void setCcmrRate(BigDecimal ccmrRate) {
        this.ccmrRate = ccmrRate;
    }
}
