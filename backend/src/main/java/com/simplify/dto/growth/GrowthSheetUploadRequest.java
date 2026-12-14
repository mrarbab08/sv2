package com.simplify.dto.growth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Metadata for a growth sheet upload (one quarter per campus/year).
 * File is sent as multipart; these are typically form params or JSON body.
 */
public class GrowthSheetUploadRequest {

    @NotNull(message = "District ID is required")
    private Integer districtId;

    @NotNull(message = "Academic year ID is required")
    private Integer academicYearId;

    @NotBlank(message = "Quarter code is required")
    private String quarterCode;

    private String uploadedBy;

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

    public String getQuarterCode() {
        return quarterCode;
    }

    public void setQuarterCode(String quarterCode) {
        this.quarterCode = quarterCode;
    }

    public String getUploadedBy() {
        return uploadedBy;
    }

    public void setUploadedBy(String uploadedBy) {
        this.uploadedBy = uploadedBy;
    }
}
