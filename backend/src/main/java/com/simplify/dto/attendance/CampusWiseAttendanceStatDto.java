package com.simplify.dto.attendance;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class CampusWiseAttendanceStatDto {

    /** Sum of {@code AbsentCount} for all daily rows of this campus in the academic year window. */
    private Long numberStudentAbsent;
    /** Campus code from the sheet / {@code Campuses.CampusCode} (e.g. 9K, NMS). */
    private String campusName;
    private BigDecimal estimatedMissedFinance;
    private BigDecimal averageAdaPct;

    public Long getNumberStudentAbsent() {
        return numberStudentAbsent;
    }

    public void setNumberStudentAbsent(Long numberStudentAbsent) {
        this.numberStudentAbsent = numberStudentAbsent;
    }

    public String getCampusName() {
        return campusName;
    }

    public void setCampusName(String campusName) {
        this.campusName = campusName;
    }

    public BigDecimal getEstimatedMissedFinance() {
        return estimatedMissedFinance;
    }

    public void setEstimatedMissedFinance(BigDecimal estimatedMissedFinance) {
        this.estimatedMissedFinance = estimatedMissedFinance;
    }

    public BigDecimal getAverageAdaPct() {
        return averageAdaPct;
    }

    public void setAverageAdaPct(BigDecimal averageAdaPct) {
        this.averageAdaPct = averageAdaPct;
    }
}
