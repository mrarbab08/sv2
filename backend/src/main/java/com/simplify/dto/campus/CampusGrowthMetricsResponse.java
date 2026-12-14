package com.simplify.dto.campus;

import java.math.BigDecimal;

public class CampusGrowthMetricsResponse {

    private Integer campusId;
    private String campusCode;
    private String campusName;
    private BigDecimal componentScore;
    private BigDecimal growth;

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
