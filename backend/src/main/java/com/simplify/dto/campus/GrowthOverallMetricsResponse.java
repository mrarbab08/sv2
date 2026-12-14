package com.simplify.dto.campus;

import java.math.BigDecimal;
import java.util.List;

public class GrowthOverallMetricsResponse {

    private BigDecimal app;
    private BigDecimal meet;
    private BigDecimal master;
    private BigDecimal cs;
    private BigDecimal growth;
    /** A–F from STAAR Performance cut points (CS). Set when campus or category scope is resolved. */
    private String csGrade;
    /** A–F from Academic Growth cut points. Set when campus or category scope is resolved. */
    private String growthGrade;
    /**
     * When neither campusCode nor campusCategoryId is set: CS/growth and A–F per campus category.
     * Null when the request is already campus- or category-scoped.
     */
    private List<CategoryAccountabilityGradeDto> gradesByCategory;

    public BigDecimal getApp() {
        return app;
    }

    public void setApp(BigDecimal app) {
        this.app = app;
    }

    public BigDecimal getMeet() {
        return meet;
    }

    public void setMeet(BigDecimal meet) {
        this.meet = meet;
    }

    public BigDecimal getMaster() {
        return master;
    }

    public void setMaster(BigDecimal master) {
        this.master = master;
    }

    public BigDecimal getCs() {
        return cs;
    }

    public void setCs(BigDecimal cs) {
        this.cs = cs;
    }

    public BigDecimal getGrowth() {
        return growth;
    }

    public void setGrowth(BigDecimal growth) {
        this.growth = growth;
    }

    public String getCsGrade() {
        return csGrade;
    }

    public void setCsGrade(String csGrade) {
        this.csGrade = csGrade;
    }

    public String getGrowthGrade() {
        return growthGrade;
    }

    public void setGrowthGrade(String growthGrade) {
        this.growthGrade = growthGrade;
    }

    public List<CategoryAccountabilityGradeDto> getGradesByCategory() {
        return gradesByCategory;
    }

    public void setGradesByCategory(List<CategoryAccountabilityGradeDto> gradesByCategory) {
        this.gradesByCategory = gradesByCategory;
    }
}
