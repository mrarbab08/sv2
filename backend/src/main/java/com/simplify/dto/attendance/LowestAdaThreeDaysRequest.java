package com.simplify.dto.attendance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class LowestAdaThreeDaysRequest {

    @NotNull
    private Integer districtId;

    @NotNull
    private Integer academicYearId;

    /** Calendar month name, e.g. {@code january} or {@code January}. */
    @NotBlank
    private String month;

    /** Optional. When set, only this campus (case-insensitive code) is considered. */
    private String campusCode;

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

    public String getMonth() {
        return month;
    }

    public void setMonth(String month) {
        this.month = month;
    }

    public String getCampusCode() {
        return campusCode;
    }

    public void setCampusCode(String campusCode) {
        this.campusCode = campusCode;
    }
}
