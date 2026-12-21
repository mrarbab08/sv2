package com.simplify.dto.user;

import java.time.Instant;

public class UserRoleAssignmentItemDto {

    private Integer userRoleAssignmentId;
    private Integer roleId;
    private String roleName;
    private String roleDescription;
    private Integer stateId;
    private Integer districtId;
    private Integer campusId;
    private Integer teacherId;
    private Boolean isActive;
    private Boolean ttessAccess;
    private Boolean classroomObservationAccess;
    private Boolean usersAccess;
    private Instant createdAt;
    private Instant updatedAt;

    public Integer getUserRoleAssignmentId() {
        return userRoleAssignmentId;
    }

    public void setUserRoleAssignmentId(Integer userRoleAssignmentId) {
        this.userRoleAssignmentId = userRoleAssignmentId;
    }

    public Integer getRoleId() {
        return roleId;
    }

    public void setRoleId(Integer roleId) {
        this.roleId = roleId;
    }

    public String getRoleName() {
        return roleName;
    }

    public void setRoleName(String roleName) {
        this.roleName = roleName;
    }

    public String getRoleDescription() {
        return roleDescription;
    }

    public void setRoleDescription(String roleDescription) {
        this.roleDescription = roleDescription;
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

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
