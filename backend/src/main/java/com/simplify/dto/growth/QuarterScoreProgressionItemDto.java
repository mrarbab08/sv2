package com.simplify.dto.growth;

import java.math.BigDecimal;

/**
 * Consecutive quarter pair for a student subject line: laterQuarterScore − earlierQuarterScore
 * (client may compute; delta is not returned).
 */
public class QuarterScoreProgressionItemDto {

    private String earlierQuarterCode;
    private String laterQuarterCode;
    private BigDecimal earlierQuarterScore;
    private BigDecimal laterQuarterScore;

    public String getEarlierQuarterCode() {
        return earlierQuarterCode;
    }

    public void setEarlierQuarterCode(String earlierQuarterCode) {
        this.earlierQuarterCode = earlierQuarterCode;
    }

    public String getLaterQuarterCode() {
        return laterQuarterCode;
    }

    public void setLaterQuarterCode(String laterQuarterCode) {
        this.laterQuarterCode = laterQuarterCode;
    }

    public BigDecimal getEarlierQuarterScore() {
        return earlierQuarterScore;
    }

    public void setEarlierQuarterScore(BigDecimal earlierQuarterScore) {
        this.earlierQuarterScore = earlierQuarterScore;
    }

    public BigDecimal getLaterQuarterScore() {
        return laterQuarterScore;
    }

    public void setLaterQuarterScore(BigDecimal laterQuarterScore) {
        this.laterQuarterScore = laterQuarterScore;
    }
}
