package com.simplify.dto.subject;

import java.util.ArrayList;
import java.util.List;

public class DistrictSubjectSyncResultDto {

    private Integer districtId;
    private int linkedCount;
    private List<Integer> added = new ArrayList<>();
    private List<Integer> removed = new ArrayList<>();
    private List<Integer> reactivated = new ArrayList<>();
    private List<DistrictSubjectItemDto> subjects = new ArrayList<>();

    public Integer getDistrictId() {
        return districtId;
    }

    public void setDistrictId(Integer districtId) {
        this.districtId = districtId;
    }

    public int getLinkedCount() {
        return linkedCount;
    }

    public void setLinkedCount(int linkedCount) {
        this.linkedCount = linkedCount;
    }

    public List<Integer> getAdded() {
        return added;
    }

    public void setAdded(List<Integer> added) {
        this.added = added;
    }

    public List<Integer> getRemoved() {
        return removed;
    }

    public void setRemoved(List<Integer> removed) {
        this.removed = removed;
    }

    public List<Integer> getReactivated() {
        return reactivated;
    }

    public void setReactivated(List<Integer> reactivated) {
        this.reactivated = reactivated;
    }

    public List<DistrictSubjectItemDto> getSubjects() {
        return subjects;
    }

    public void setSubjects(List<DistrictSubjectItemDto> subjects) {
        this.subjects = subjects;
    }
}
