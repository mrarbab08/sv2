package com.simplify.dto.ccmr;

import jakarta.validation.constraints.NotNull;

public class CCMRSheetUploadRequest {

    @NotNull(message = "District ID is required")
    private Integer districtId;

    @NotNull(message = "Academic year ID is required")
    private Integer academicYearId;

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

    public String getUploadedBy() {
        return uploadedBy;
    }

    public void setUploadedBy(String uploadedBy) {
        this.uploadedBy = uploadedBy;
    }
}
