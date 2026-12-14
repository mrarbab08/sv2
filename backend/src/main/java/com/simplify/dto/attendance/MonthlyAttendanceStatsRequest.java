package com.simplify.dto.attendance;

import jakarta.validation.constraints.NotNull;

public class MonthlyAttendanceStatsRequest {

    @NotNull
    private Integer districtId;

    @NotNull
    private Integer academicYearId;

    /** When set, stats are limited to this campus within the district. */
    private Integer campusId;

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

    public Integer getCampusId() {
        return campusId;
    }

    public void setCampusId(Integer campusId) {
        this.campusId = campusId;
    }
}
