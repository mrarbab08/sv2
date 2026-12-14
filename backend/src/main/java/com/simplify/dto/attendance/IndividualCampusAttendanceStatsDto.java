package com.simplify.dto.attendance;

import java.math.BigDecimal;

/**
 * Same red/yellow/green Total PIA bands as {@link IndividualStudentAttendanceStatsDto}, scoped to one campus
 * (students classified by {@link com.simplify.entity.Students#campusId}).
 */
public class IndividualCampusAttendanceStatsDto {

    private Integer campusId;
    private String campusCode;
    private String campusName;
    private long totalNumberOfStudents;
    private BigDecimal studentsScoreRed;
    private BigDecimal studentsScoreYellow;
    private BigDecimal studentsScoreGreen;

    public Integer getCampusId() {
        return campusId;
    }

    public void setCampusId(Integer campusId) {
        this.campusId = campusId;
    }

    public String getCampusCode() {
        return campusCode;
    }

    public void setCampusCode(String campusCode) {
        this.campusCode = campusCode;
    }

    public String getCampusName() {
        return campusName;
    }

    public void setCampusName(String campusName) {
        this.campusName = campusName;
    }

    public long getTotalNumberOfStudents() {
        return totalNumberOfStudents;
    }

    public void setTotalNumberOfStudents(long totalNumberOfStudents) {
        this.totalNumberOfStudents = totalNumberOfStudents;
    }

    public BigDecimal getStudentsScoreRed() {
        return studentsScoreRed;
    }

    public void setStudentsScoreRed(BigDecimal studentsScoreRed) {
        this.studentsScoreRed = studentsScoreRed;
    }

    public BigDecimal getStudentsScoreYellow() {
        return studentsScoreYellow;
    }

    public void setStudentsScoreYellow(BigDecimal studentsScoreYellow) {
        this.studentsScoreYellow = studentsScoreYellow;
    }

    public BigDecimal getStudentsScoreGreen() {
        return studentsScoreGreen;
    }

    public void setStudentsScoreGreen(BigDecimal studentsScoreGreen) {
        this.studentsScoreGreen = studentsScoreGreen;
    }
}
