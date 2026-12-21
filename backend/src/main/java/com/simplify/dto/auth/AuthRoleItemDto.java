package com.simplify.dto.auth;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class AuthRoleItemDto {

    private Integer userRoleAssignmentId;
    private Integer roleId;
    private String roleName;
    private String roleDescription;
    private Integer stateId;
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private Integer districtId;
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private Integer campusId;
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private Integer teacherId;
    private Boolean ttessAccess;
    private Boolean classroomObservationAccess;
    private Boolean usersAccess;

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
}
