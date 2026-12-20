package com.simplify.dto.dashboard;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public class DistrictOverallPercentagesRequest {

    @NotNull
    private Integer districtId;

    @NotNull
    private Integer academicYearId;

    /** Credits below this value count as not on track for graduation rate. */
    @NotNull
    private BigDecimal notLikelyCredits;

    /** Optional CCMR month tab (e.g. February). When omitted, the latest month with CCMR data is used. */
    private String calendarMonth;

    /** Optional campus code; set by the controller for a Principal so aggregates stay on their campus. */
    private String campusCode;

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

    public String getCampusCode() {
        return campusCode;
    }

    public void setCampusCode(String campusCode) {
        this.campusCode = campusCode;
    }
}
