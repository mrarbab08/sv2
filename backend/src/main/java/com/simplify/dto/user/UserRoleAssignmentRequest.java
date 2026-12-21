package com.simplify.dto.user;

import jakarta.validation.constraints.NotNull;

public class UserRoleAssignmentRequest {

    @NotNull
    private Integer roleId;

    private Integer stateId;

    private Integer districtId;
    private Integer campusId;
    private Integer teacherId;
    private Boolean isActive = true;
    private Boolean ttessAccess = true;
    private Boolean classroomObservationAccess = true;
    private Boolean usersAccess = true;
    private String roleDescription;

    public Integer getRoleId() {
        return roleId;
    }

    public void setRoleId(Integer roleId) {
        this.roleId = roleId;
    }

    public Integer getStateId() {
        return stateId;
    }

    public void setStateId(Integer stateId) {
        this.stateId = stateId;
    }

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

    public Integer getTeacherId() {
        return teacherId;
    }

    public void setTeacherId(Integer teacherId) {
        this.teacherId = teacherId;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

    public Boolean getTtessAccess() {
        return ttessAccess;
    }

    public void setTtessAccess(Boolean ttessAccess) {
        this.ttessAccess = ttessAccess;
    }

    public Boolean getClassroomObservationAccess() {
        return classroomObservationAccess;
    }

    public void setClassroomObservationAccess(Boolean classroomObservationAccess) {
        this.classroomObservationAccess = classroomObservationAccess;
    }

    public Boolean getUsersAccess() {
        return usersAccess;
    }

    public void setUsersAccess(Boolean usersAccess) {
        this.usersAccess = usersAccess;
    }

    public String getRoleDescription() {
        return roleDescription;
    }

    public void setRoleDescription(String roleDescription) {
        this.roleDescription = roleDescription;
    }
}
