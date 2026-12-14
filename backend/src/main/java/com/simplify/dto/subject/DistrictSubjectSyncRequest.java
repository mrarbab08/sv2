package com.simplify.dto.subject;

import jakarta.validation.constraints.NotNull;

import java.util.ArrayList;
import java.util.List;

public class DistrictSubjectSyncRequest {

    @NotNull
    private Integer districtId;

    /** Desired subject IDs for the district. Empty list removes all links. */
    @NotNull
    private List<Integer> subjectIds = new ArrayList<>();

    private String updatedBy;

    public Integer getDistrictId() {
        return districtId;
    }

    public void setDistrictId(Integer districtId) {
        this.districtId = districtId;
    }

    public List<Integer> getSubjectIds() {
        return subjectIds;
    }

    public void setSubjectIds(List<Integer> subjectIds) {
        this.subjectIds = subjectIds;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }
}
