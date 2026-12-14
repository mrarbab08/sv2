package com.simplify.dto.standards;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Sheet-like row: studentName, score (avg of numeric standards), plus dynamic standardCode properties as decimals.
 */
public class StudentStandardsStudentScoreDto {

    private String studentName;
    private BigDecimal score;

    @JsonIgnore
    private final LinkedHashMap<String, BigDecimal> standards = new LinkedHashMap<>();

    public String getStudentName() {
        return studentName;
    }

    public void setStudentName(String studentName) {
        this.studentName = studentName;
    }

    public BigDecimal getScore() {
        return score;
    }

    public void setScore(BigDecimal score) {
        this.score = score;
    }

    @JsonIgnore
    public LinkedHashMap<String, BigDecimal> getStandards() {
        return standards;
    }

    @JsonAnyGetter
    public Map<String, BigDecimal> getStandardProperties() {
        return standards;
    }
}
