package com.simplify.dto.campus;

import java.util.ArrayList;
import java.util.List;

public class CampusGradeSyncResultDto {

    private Integer districtId;
    private Integer campusId;
    private int linkedCount;
    private List<Integer> added = new ArrayList<>();
    private List<Integer> removed = new ArrayList<>();
    private List<Integer> reactivated = new ArrayList<>();
    private List<CampusGradeItemDto> grades = new ArrayList<>();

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

    public List<CampusGradeItemDto> getGrades() {
        return grades;
    }

    public void setGrades(List<CampusGradeItemDto> grades) {
        this.grades = grades;
    }
}
