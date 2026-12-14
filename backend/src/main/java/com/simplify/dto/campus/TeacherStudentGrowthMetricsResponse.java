package com.simplify.dto.campus;

import java.math.BigDecimal;

public class TeacherStudentGrowthMetricsResponse {

    private String campusName;
    private String studentName;
    private String grade;
    private String subjectCode;
    private BigDecimal growth;
    private BigDecimal componentScore;

    public String getCampusName() {
        return campusName;
    }

    public void setCampusName(String campusName) {
        this.campusName = campusName;
    }

    public String getStudentName() {
        return studentName;
    }

    public void setStudentName(String studentName) {
        this.studentName = studentName;
    }

    public String getGrade() {
        return grade;
    }

    public void setGrade(String grade) {
        this.grade = grade;
    }

    public String getSubjectCode() {
        return subjectCode;
    }

    public void setSubjectCode(String subjectCode) {
        this.subjectCode = subjectCode;
    }

    public BigDecimal getGrowth() {
        return growth;
    }

    public void setGrowth(BigDecimal growth) {
        this.growth = growth;
    }

    public BigDecimal getComponentScore() {
        return componentScore;
    }

    public void setComponentScore(BigDecimal componentScore) {
        this.componentScore = componentScore;
    }
}
