package com.simplify.dto.campus;

import java.math.BigDecimal;

public class TeacherGrowthMetricsResponse {

    private Integer teacherId;
    private String teacherIdExternal;
    private String firstName;
    private String lastName;
    private String grade;
    private BigDecimal componentScore;
    private BigDecimal growth;

    public Integer getTeacherId() {
        return teacherId;
    }

    public void setTeacherId(Integer teacherId) {
        this.teacherId = teacherId;
    }

    public String getTeacherIdExternal() {
        return teacherIdExternal;
    }

    public void setTeacherIdExternal(String teacherIdExternal) {
        this.teacherIdExternal = teacherIdExternal;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getGrade() {
        return grade;
    }

    public void setGrade(String grade) {
        this.grade = grade;
    }

    public BigDecimal getComponentScore() {
        return componentScore;
    }

    public void setComponentScore(BigDecimal componentScore) {
        this.componentScore = componentScore;
    }

    public BigDecimal getGrowth() {
        return growth;
    }

    public void setGrowth(BigDecimal growth) {
        this.growth = growth;
    }
}
