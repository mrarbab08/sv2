package com.simplify.dto.attendance;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One daily campus attendance row from dbo.CampusDailyAttendance. */
public class CampusDailyAttendanceItemDto {

    private LocalDate attendanceDate;
    private BigDecimal campusAda;
    private Integer enrollment;
    private Integer absentCount;
    private BigDecimal estimatedMissed;
    private Integer absGoal;
    private Integer studentsAbsent;

    public LocalDate getAttendanceDate() {
        return attendanceDate;
    }

    public void setAttendanceDate(LocalDate attendanceDate) {
        this.attendanceDate = attendanceDate;
    }

    public BigDecimal getCampusAda() {
        return campusAda;
    }

    public void setCampusAda(BigDecimal campusAda) {
        this.campusAda = campusAda;
    }

    public Integer getEnrollment() {
        return enrollment;
    }

    public void setEnrollment(Integer enrollment) {
        this.enrollment = enrollment;
    }

    public Integer getAbsentCount() {
        return absentCount;
    }

    public void setAbsentCount(Integer absentCount) {
        this.absentCount = absentCount;
    }

    public BigDecimal getEstimatedMissed() {
        return estimatedMissed;
    }

    public void setEstimatedMissed(BigDecimal estimatedMissed) {
        this.estimatedMissed = estimatedMissed;
    }

    public Integer getAbsGoal() {
        return absGoal;
    }

    public void setAbsGoal(Integer absGoal) {
        this.absGoal = absGoal;
    }

    public Integer getStudentsAbsent() {
        return studentsAbsent;
    }

    public void setStudentsAbsent(Integer studentsAbsent) {
        this.studentsAbsent = studentsAbsent;
    }
}
