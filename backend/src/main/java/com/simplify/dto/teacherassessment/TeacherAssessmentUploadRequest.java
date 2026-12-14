package com.simplify.dto.teacherassessment;

import java.math.BigDecimal;

public class TeacherAssessmentUploadRequest {

    private Integer districtId;
    private Integer academicYearId;
    private String uploadedBy;
    /** Multiplier applied to walkthrough/observation/summative scores before average calculation (default 20). */
    private BigDecimal scoreMultiplier;

    public Integer getDistrictId() {
        return districtId;
    }

    public void setDistrictId(Integer districtId) {
        this.districtId = districtId;
    }

    public Integer getAcademicYearId() {
        return academicYearId;
    }

    public void setAcademicYearId(Integer academicYearId) {
        this.academicYearId = academicYearId;
    }

    public String getUploadedBy() {
        return uploadedBy;
    }

    public void setUploadedBy(String uploadedBy) {
        this.uploadedBy = uploadedBy;
    }

    public BigDecimal getScoreMultiplier() {
        return scoreMultiplier;
    }

    public void setScoreMultiplier(BigDecimal scoreMultiplier) {
        this.scoreMultiplier = scoreMultiplier;
    }
}
