package com.simplify.dto.campus;

import java.math.BigDecimal;

/**
 * Per-campus-category CS/growth and A–F grades for district-wide overall-metrics
 * (when neither campusCode nor campusCategoryId is set).
 */
public class CategoryAccountabilityGradeDto {

    private Integer campusCategoryId;
    private String categoryCode;
    private String categoryName;
    private BigDecimal cs;
    private BigDecimal growth;
    private String csGrade;
    private String growthGrade;

    public Integer getCampusCategoryId() {
        return campusCategoryId;
    }

    public void setCampusCategoryId(Integer campusCategoryId) {
        this.campusCategoryId = campusCategoryId;
    }

    public String getCategoryCode() {
        return categoryCode;
    }

    public void setCategoryCode(String categoryCode) {
        this.categoryCode = categoryCode;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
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
}
