package com.simplify.dto.auth;

import jakarta.validation.constraints.NotNull;

/**
 * Request body for switching the active role assignment.
 */
public class SwitchRoleRequest {

    @NotNull(message = "userRoleAssignmentId is required")
    private Integer userRoleAssignmentId;

    public Integer getUserRoleAssignmentId() {
        return userRoleAssignmentId;
    }

    public void setUserRoleAssignmentId(Integer userRoleAssignmentId) {
        this.userRoleAssignmentId = userRoleAssignmentId;
    }
}
