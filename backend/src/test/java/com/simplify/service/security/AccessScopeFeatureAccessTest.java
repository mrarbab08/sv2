package com.simplify.service.security;

import com.simplify.config.JwtAuthenticationDetails;
import com.simplify.entity.Role;
import com.simplify.entity.User;
import com.simplify.entity.UserRoleAssignment;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.TeacherRepository;
import com.simplify.service.user.CurrentUserService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccessScopeFeatureAccessTest {

    private final CurrentUserService currentUserService = mock(CurrentUserService.class);

    private AccessScopeService serviceWith(UserRoleAssignment... assignments) {
        User user = new User();
        user.setUserId(1);
        user.setEmail("user@example.com");
        when(currentUserService.getCurrentUser()).thenReturn(Optional.of(user));
        when(currentUserService.getCurrentJwtDetails()).thenReturn(Optional.of(
                new JwtAuthenticationDetails("DistrictAdmin", null, null, null, 1, null, null)));
        when(currentUserService.getCurrentUserActiveAssignments()).thenReturn(List.of(assignments));
        return new AccessScopeService(
                currentUserService, mock(TeacherRepository.class), mock(CampusRepository.class));
    }

    private static UserRoleAssignment assignment(
            String roleName, Boolean ttess, Boolean classroomObservation, Boolean users) {
        Role role = new Role();
        role.setRoleId(1);
        role.setRoleName(roleName);
        UserRoleAssignment assignment = new UserRoleAssignment();
        assignment.setRole(role);
        assignment.setTtessAccess(ttess);
        assignment.setClassroomObservationAccess(classroomObservation);
        assignment.setUsersAccess(users);
        return assignment;
    }

    @Test
    void usersAllowedWhenAnyDistrictAdminAssignmentHasIt() {
        AccessScopeService service = serviceWith(
                assignment("DistrictAdmin", true, true, false),
                assignment("DistrictAdmin", true, true, true));
        assertTrue(service.hasFeatureAccess(AccessScopeService.Feature.USERS));
    }

    @Test
    void usersDeniedWhenEveryDistrictAdminAssignmentLacksIt() {
        AccessScopeService service = serviceWith(
                assignment("DistrictAdmin", true, true, false));
        assertFalse(service.hasFeatureAccess(AccessScopeService.Feature.USERS));
    }

    @Test
    void usersNotGrantedByNonAdminRoles() {
        AccessScopeService service = serviceWith(
                assignment("Principal", true, true, true),
                assignment("Teacher", true, true, true));
        assertFalse(service.hasFeatureAccess(AccessScopeService.Feature.USERS));
    }

    @Test
    void ttessIsTheUnionAcrossPrincipalAndTeacher() {
        AccessScopeService service = serviceWith(
                assignment("Principal", false, false, false),
                assignment("Teacher", true, false, false));
        assertTrue(service.hasFeatureAccess(AccessScopeService.Feature.TTESS));
    }

    @Test
    void ttessDeniedOnlyWhenAllAssignmentsUnchecked() {
        AccessScopeService service = serviceWith(
                assignment("Principal", false, true, false),
                assignment("Teacher", false, true, false));
        assertFalse(service.hasFeatureAccess(AccessScopeService.Feature.TTESS));
    }

    @Test
    void classroomObservationIsTheUnionAcrossAssignments() {
        AccessScopeService service = serviceWith(
                assignment("DistrictAdmin", true, false, true),
                assignment("Principal", true, true, false));
        assertTrue(service.hasFeatureAccess(AccessScopeService.Feature.CLASSROOM_OBSERVATION));
    }

    @Test
    void superAdminKeepsUnrestrictedAccess() {
        AccessScopeService service = serviceWith(
                assignment("SuperAdmin", false, false, false));
        assertTrue(service.hasFeatureAccess(AccessScopeService.Feature.TTESS));
        assertTrue(service.hasFeatureAccess(AccessScopeService.Feature.CLASSROOM_OBSERVATION));
        assertTrue(service.hasFeatureAccess(AccessScopeService.Feature.USERS));
    }

    @Test
    void requireFeatureThrowsWhenDenied() {
        AccessScopeService service = serviceWith(
                assignment("DistrictAdmin", true, true, false));
        assertThrows(AccessDeniedException.class,
                () -> service.requireFeature(AccessScopeService.Feature.USERS));
        assertDoesNotThrow(
                () -> service.requireFeature(AccessScopeService.Feature.TTESS));
    }
}
