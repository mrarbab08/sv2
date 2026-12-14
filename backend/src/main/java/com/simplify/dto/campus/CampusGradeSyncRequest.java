package com.simplify.dto.campus;

import jakarta.validation.constraints.NotNull;

import java.util.ArrayList;
import java.util.List;

public class CampusGradeSyncRequest {

    @NotNull
    private Integer districtId;

    @NotNull
    private Integer campusId;

    /** Desired grade IDs for the campus. Empty list removes all links. */
    @NotNull
    private List<Integer> gradeIds = new ArrayList<>();

    private String updatedBy;

    public Integer getDistrictId() {
        return districtId;
    }

    public void setDistrictId(Integer districtId) {
        this.districtId = districtId;
    }

    public Integer getCampusId() {
        return campusId;
    }

    public void setCampusId(Integer campusId) {
        this.campusId = campusId;
    }

    public List<Integer> getGradeIds() {
        return gradeIds;
    }

    public void setGradeIds(List<Integer> gradeIds) {
        this.gradeIds = gradeIds;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }
}
