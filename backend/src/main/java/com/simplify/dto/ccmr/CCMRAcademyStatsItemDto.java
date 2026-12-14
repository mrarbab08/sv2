package com.simplify.dto.ccmr;

import java.math.BigDecimal;

/**
 * CCMR rollup for one career academy (school) for a district, year, and month tab.
 * Percent fields (gradRate, onTrack, likely, notLikely) are share of {@link #totalStudent} (0–100, two decimal places).
 * {@link #ccmr} is the count of students with CCMRMET = true.
 */
public class CCMRAcademyStatsItemDto {

    /** Academy code (e.g. ECH, ACE). */
    private String school;
    private BigDecimal totalStudent;
    private BigDecimal gradRate;
    private BigDecimal ccmr;
    private BigDecimal onTrack;
    private BigDecimal likely;
    private BigDecimal notLikely;

    public String getSchool() {
        return school;
    }

    public void setSchool(String school) {
        this.school = school;
    }

    public BigDecimal getTotalStudent() {
        return totalStudent;
    }

    public void setTotalStudent(BigDecimal totalStudent) {
        this.totalStudent = totalStudent;
    }

    public BigDecimal getGradRate() {
        return gradRate;
    }

    public void setGradRate(BigDecimal gradRate) {
        this.gradRate = gradRate;
    }

    public BigDecimal getCcmr() {
        return ccmr;
    }

    public void setCcmr(BigDecimal ccmr) {
        this.ccmr = ccmr;
    }

    public BigDecimal getOnTrack() {
        return onTrack;
    }

    public void setOnTrack(BigDecimal onTrack) {
        this.onTrack = onTrack;
    }

    public BigDecimal getLikely() {
        return likely;
    }

    public void setLikely(BigDecimal likely) {
        this.likely = likely;
    }

    public BigDecimal getNotLikely() {
        return notLikely;
    }

    public void setNotLikely(BigDecimal notLikely) {
        this.notLikely = notLikely;
    }
}
