package com.simplify.dto.dashboard;

import java.math.BigDecimal;

/** District-wide headline percentages for dashboard KPIs (0–100, two decimal places). */
public class DistrictOverallPercentagesResponse {

    /** Share of CCMR students with CCMRMET = true for the selected month. */
    private BigDecimal ccmrRate;

    /** Share of CCMR students with credits >= notLikelyCredits for the selected month. */
    private BigDecimal graduationRate;

    /** District average T-TESS AverageScore for the academic year. */
    private BigDecimal teachers;

    /** CCMR month tab used for ccmrRate and graduationRate. */
    private String calendarMonth;

    public BigDecimal getCcmrRate() {
        return ccmrRate;
    }

    public void setCcmrRate(BigDecimal ccmrRate) {
        this.ccmrRate = ccmrRate;
    }

    public BigDecimal getGraduationRate() {
        return graduationRate;
    }

    public void setGraduationRate(BigDecimal graduationRate) {
        this.graduationRate = graduationRate;
    }

    public BigDecimal getTeachers() {
        return teachers;
    }

    public void setTeachers(BigDecimal teachers) {
        this.teachers = teachers;
    }

    public String getCalendarMonth() {
        return calendarMonth;
    }

    public void setCalendarMonth(String calendarMonth) {
        this.calendarMonth = calendarMonth;
    }
}
