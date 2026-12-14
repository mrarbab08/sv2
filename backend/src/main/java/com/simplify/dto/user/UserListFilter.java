package com.simplify.dto.user;

import java.util.Set;

/**
 * Visibility rules for listing users. {@code visibleRoleNames} null means all roles (SuperAdmin).
 * When non-null and empty, only {@code includeUserId} is listed (e.g. Teacher viewing self).
 */
public record UserListFilter(
        Integer districtId,
        Set<String> visibleRoleNames,
        Integer principalCampusId,
        Integer includeUserId,
        Integer activeUserRoleAssignmentId
) {
}
