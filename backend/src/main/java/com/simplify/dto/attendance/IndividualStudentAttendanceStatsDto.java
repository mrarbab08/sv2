package com.simplify.dto.attendance;

import java.math.BigDecimal;

/**
 * Share of students in each Total PIA band (by average PIA per student for the district and year).
 * Red: average PIA &lt; 90%. Yellow: 90–95% inclusive. Green: &gt; 95%.
 * Values are percentages of {@link #totalNumberOfStudents} (0–100, two decimal places).
 */
public class IndividualStudentAttendanceStatsDto {

    private long totalNumberOfStudents;
    private BigDecimal studentsScoreRed;
    private BigDecimal studentsScoreYellow;
    private BigDecimal studentsScoreGreen;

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
