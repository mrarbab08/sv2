package com.simplify.dto.ccmr;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public class CCMRAcademyStatsRequest {

    @NotNull
    private Integer districtId;

    @NotNull
    private Integer academicYearId;

    /** Excel tab / month label (e.g. January). */
    @NotBlank
    private String calendarMonth;

    /** Credits &lt; this value → notLikely. */
    @NotNull
    private BigDecimal notLikelyCredits;

    @NotNull
    private BigDecimal onTrackCredits;

    @NotNull
    private BigDecimal likelyCreditsMin;

    @NotNull
    private BigDecimal likelyCreditsMax;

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

    public String getCalendarMonth() {
        return calendarMonth;
    }

    public void setCalendarMonth(String calendarMonth) {
        this.calendarMonth = calendarMonth;
    }

    public BigDecimal getNotLikelyCredits() {
        return notLikelyCredits;
    }

    public void setNotLikelyCredits(BigDecimal notLikelyCredits) {
        this.notLikelyCredits = notLikelyCredits;
    }

    public BigDecimal getOnTrackCredits() {
        return onTrackCredits;
    }

    public void setOnTrackCredits(BigDecimal onTrackCredits) {
        this.onTrackCredits = onTrackCredits;
    }

    public BigDecimal getLikelyCreditsMin() {
        return likelyCreditsMin;
    }

    public void setLikelyCreditsMin(BigDecimal likelyCreditsMin) {
        this.likelyCreditsMin = likelyCreditsMin;
    }

    public BigDecimal getLikelyCreditsMax() {
        return likelyCreditsMax;
    }

    public void setLikelyCreditsMax(BigDecimal likelyCreditsMax) {
        this.likelyCreditsMax = likelyCreditsMax;
    }
}
