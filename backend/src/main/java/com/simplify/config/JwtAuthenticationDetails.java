package com.simplify.config;

/**
 * JWT claims stored on {@link org.springframework.security.core.Authentication#getDetails()}.
 */
public record JwtAuthenticationDetails(
        String roleName,
        Integer userRoleAssignmentId,
        Integer roleId,
        Integer stateId,
        Integer districtId,
        Integer campusId,
        Integer teacherId) {
}
