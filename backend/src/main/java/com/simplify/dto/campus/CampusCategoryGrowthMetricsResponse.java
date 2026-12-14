package com.simplify.dto.campus;

import java.math.BigDecimal;

public class CampusCategoryGrowthMetricsResponse {

    private Integer campusCategoryId;
    private String campusCategoryName;
    private BigDecimal componentScore;
    private BigDecimal growth;

    public Integer getCampusCategoryId() {
        return campusCategoryId;
    }

    public void setCampusCategoryId(Integer campusCategoryId) {
        this.campusCategoryId = campusCategoryId;
    }

    public String getCampusCategoryName() {
        return campusCategoryName;
    }

    public void setCampusCategoryName(String campusCategoryName) {
        this.campusCategoryName = campusCategoryName;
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
