package com.simplify.service.user;

import java.util.Optional;

public final class ListRoleContext {

    private final String roleName;
    private final Integer districtId;
    private final Integer campusId;
    private final Integer userRoleAssignmentId;
    private final Optional<String> error;

    private ListRoleContext(
            String roleName,
            Integer districtId,
            Integer campusId,
            Integer userRoleAssignmentId,
            Optional<String> error) {
        this.roleName = roleName;
        this.districtId = districtId;
        this.campusId = campusId;
        this.userRoleAssignmentId = userRoleAssignmentId;
        this.error = error;
    }

    static ListRoleContext of(
            String roleName, Integer districtId, Integer campusId, Integer userRoleAssignmentId) {
        return new ListRoleContext(roleName, districtId, campusId, userRoleAssignmentId, Optional.empty());
    }

    static ListRoleContext failed(String message) {
        return new ListRoleContext(null, null, null, null, Optional.of(message));
    }

    String getRoleName() {
        return roleName;
    }

    Integer getDistrictId() {
        return districtId;
    }

    Integer getCampusId() {
        return campusId;
    }

    Integer getUserRoleAssignmentId() {
        return userRoleAssignmentId;
    }

    Optional<String> getError() {
        return error;
    }
}
