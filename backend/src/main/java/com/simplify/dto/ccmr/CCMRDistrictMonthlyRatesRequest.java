package com.simplify.dto.ccmr;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public class CCMRDistrictMonthlyRatesRequest {

    @NotNull
    private Integer districtId;

    @NotNull
    private Integer academicYearId;

    @NotNull
    private BigDecimal notLikelyCredits;

    /** Optional; when set, only that month is returned (e.g. February). */
    private String calendarMonth;

    public Integer getDistrictId() {
        return districtId;
    }

    public void setDistrictId(Integer districtId) {
        this.districtId = districtId;
    }

    public Integer getAcademicYearId() {
        return academicYearId;
    }

    public void setAcademicYearId(Integer academicYearId) {
        this.academicYearId = academicYearId;
    }

    public BigDecimal getNotLikelyCredits() {
        return notLikelyCredits;
    }

    public void setNotLikelyCredits(BigDecimal notLikelyCredits) {
        this.notLikelyCredits = notLikelyCredits;
    }

    public String getCalendarMonth() {
        return calendarMonth;
    }

    public void setCalendarMonth(String calendarMonth) {
        this.calendarMonth = calendarMonth;
    }
}
