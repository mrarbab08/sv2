package com.simplify.dto.attendance;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;

/**
 * One {@code CampusDailyAttendance} row among the lowest {@code CampusADA} values in the requested month.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LowestAdaCampusSnapshotDto {

    private String campusCode;
    private Integer enrollment;
    private BigDecimal campusAdaPct;
    private Integer noOfStudentAbsent;
    private String lowestAdaDayWeekday;

    public String getCampusCode() {
        return campusCode;
    }

    public void setCampusCode(String campusCode) {
        this.campusCode = campusCode;
    }

    public Integer getEnrollment() {
        return enrollment;
    }

    public void setEnrollment(Integer enrollment) {
        this.enrollment = enrollment;
    }

    public BigDecimal getCampusAdaPct() {
        return campusAdaPct;
    }

    public void setCampusAdaPct(BigDecimal campusAdaPct) {
        this.campusAdaPct = campusAdaPct;
    }

    public Integer getNoOfStudentAbsent() {
        return noOfStudentAbsent;
    }

    public void setNoOfStudentAbsent(Integer noOfStudentAbsent) {
        this.noOfStudentAbsent = noOfStudentAbsent;
    }

    public String getLowestAdaDayWeekday() {
        return lowestAdaDayWeekday;
    }

    public void setLowestAdaDayWeekday(String lowestAdaDayWeekday) {
        this.lowestAdaDayWeekday = lowestAdaDayWeekday;
    }
}
