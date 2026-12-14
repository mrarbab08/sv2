package com.simplify.dto.attendance;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class MonthlyAttendanceStatDto {

    private String month;
    private BigDecimal estimatedMissedFinance;
    private BigDecimal averageAdaPct;

    public MonthlyAttendanceStatDto() {
    }

    public MonthlyAttendanceStatDto(String month, BigDecimal estimatedMissedFinance, BigDecimal averageAdaPct) {
        this.month = month;
        this.estimatedMissedFinance = estimatedMissedFinance;
        this.averageAdaPct = averageAdaPct;
    }

    public String getMonth() {
        return month;
    }

    public void setMonth(String month) {
        this.month = month;
    }

    public BigDecimal getEstimatedMissedFinance() {
        return estimatedMissedFinance;
    }

    public void setEstimatedMissedFinance(BigDecimal estimatedMissedFinance) {
        this.estimatedMissedFinance = estimatedMissedFinance;
    }

    public BigDecimal getAverageAdaPct() {
        return averageAdaPct;
    }

    public void setAverageAdaPct(BigDecimal averageAdaPct) {
        this.averageAdaPct = averageAdaPct;
    }
}
