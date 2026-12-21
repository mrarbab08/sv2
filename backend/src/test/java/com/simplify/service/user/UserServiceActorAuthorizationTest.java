package com.simplify.service.user;

import com.simplify.config.JwtAuthenticationDetails;
import com.simplify.dto.user.UserRequest;
import com.simplify.dto.user.UserRoleAssignmentRequest;
import com.simplify.entity.Role;
import com.simplify.entity.User;
import com.simplify.entity.UserRoleAssignment;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.RoleRepository;
import com.simplify.repository.StateRepository;
import com.simplify.repository.TeacherRepository;
import com.simplify.repository.UserRepository;
import com.simplify.repository.UserRoleAssignmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Actor authorization for user management: a District Admin may only manage
 * subordinate roles inside their own district; SuperAdmin is unrestricted.
 */
@ExtendWith(MockitoExtension.class)
class UserServiceActorAuthorizationTest {

    private static final int SUPER_ADMIN_ROLE_ID = 1;
    private static final int DISTRICT_ADMIN_ROLE_ID = 2;
    private static final int PRINCIPAL_ROLE_ID = 3;
    private static final int TEACHER_ROLE_ID = 4;

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private DistrictRepository districtRepository;
    @Mock private CampusRepository campusRepository;
    @Mock private TeacherRepository teacherRepository;
    @Mock private StateRepository stateRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CurrentUserService currentUserService;
    @Mock private UserRoleAssignmentRepository userRoleAssignmentRepository;

    @InjectMocks private UserService userService;

    private final Role superAdminRole = role(SUPER_ADMIN_ROLE_ID, "SuperAdmin");
    private final Role districtAdminRole = role(DISTRICT_ADMIN_ROLE_ID, "DistrictAdmin");
    private final Role principalRole = role(PRINCIPAL_ROLE_ID, "Principal");
    private final Role teacherRole = role(TEACHER_ROLE_ID, "Teacher");
    private final AtomicReference<User> lastSaved = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        lenient().when(roleRepository.findById(anyInt())).thenAnswer(invocation -> {
            int id = invocation.getArgument(0);
            return switch (id) {
                case SUPER_ADMIN_ROLE_ID -> Optional.of(superAdminRole);
                case DISTRICT_ADMIN_ROLE_ID -> Optional.of(districtAdminRole);
                case PRINCIPAL_ROLE_ID -> Optional.of(principalRole);
                case TEACHER_ROLE_ID -> Optional.of(teacherRole);
                default -> Optional.empty();
            };
        });
        lenient().when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        lenient().when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setUserId(50);
            lastSaved.set(user);
            return user;
        });
        lenient().when(userRepository.findByIdWithRoleAssignments(50))
                .thenAnswer(invocation -> Optional.ofNullable(lastSaved.get()));
    }

    private void asDistrictAdmin() {
        lenient().when(currentUserService.getCurrentActiveRoleName()).thenReturn(Optional.of("DistrictAdmin"));
        lenient().when(currentUserService.getCurrentJwtDetails()).thenReturn(Optional.of(
                new JwtAuthenticationDetails("DistrictAdmin", null, null, 1, 1, null, null)));
    }

    private void asSuperAdmin() {
        when(currentUserService.getCurrentActiveRoleName()).thenReturn(Optional.of("SuperAdmin"));
    }

    @Test
    void districtAdminCannotCreateSuperAdmin() {
        asDistrictAdmin();
        UserRequest request = request("new@example.com", assignment(SUPER_ADMIN_ROLE_ID, null));
        assertThrows(AccessDeniedException.class, () -> userService.createUser(request));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void districtAdminCannotEditOrResetSuperAdminPassword() {
        asDistrictAdmin();
        User target = targetUser(savedAssignment(superAdminRole, null));
        when(userRepository.findByIdWithRoleAssignments(10)).thenReturn(Optional.of(target));

        UserRequest request = request("sa@example.com", assignment(SUPER_ADMIN_ROLE_ID, null));
        request.setPassword("NewStrongPassword123");
        assertThrows(AccessDeniedException.class, () -> userService.updateUser(10, request));
    }

    @Test
    void districtAdminCannotCreateUserInAnotherDistrict() {
        asDistrictAdmin();
        UserRequest request = request("other@example.com", assignment(PRINCIPAL_ROLE_ID, 2));
        assertThrows(AccessDeniedException.class, () -> userService.createUser(request));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void districtAdminCannotCreateAnotherDistrictAdmin() {
        asDistrictAdmin();
        UserRequest request = request("newda@example.com", assignment(DISTRICT_ADMIN_ROLE_ID, 1));
        assertThrows(AccessDeniedException.class, () -> userService.createUser(request));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void districtAdminCannotEditDistrictAdmin() {
        asDistrictAdmin();
        User target = targetUser(savedAssignment(districtAdminRole, 1));
        when(userRepository.findByIdWithRoleAssignments(10)).thenReturn(Optional.of(target));

        UserRequest request = request("da@example.com", assignment(DISTRICT_ADMIN_ROLE_ID, 1));
        assertThrows(AccessDeniedException.class, () -> userService.updateUser(10, request));
    }

    @Test
    void districtAdminCannotViewDistrictAdmin() {
        asDistrictAdmin();
        User target = targetUser(savedAssignment(districtAdminRole, 1));
        when(userRepository.findByIdWithRoleAssignments(10)).thenReturn(Optional.of(target));

        assertThrows(AccessDeniedException.class, () -> userService.getUserById(10));
    }

    @Test
    void districtAdminCannotMoveUserToAnotherDistrict() {
        asDistrictAdmin();
        User target = targetUser(savedAssignment(principalRole, 1));
        when(userRepository.findByIdWithRoleAssignments(10)).thenReturn(Optional.of(target));

        UserRequest request = request("moved@example.com", assignment(PRINCIPAL_ROLE_ID, 2));
        assertThrows(AccessDeniedException.class, () -> userService.updateUser(10, request));
    }

    @Test
    void districtAdminCannotViewUserInAnotherDistrict() {
        asDistrictAdmin();
        User target = targetUser(savedAssignment(principalRole, 2));
        when(userRepository.findByIdWithRoleAssignments(10)).thenReturn(Optional.of(target));

        assertThrows(AccessDeniedException.class, () -> userService.getUserById(10));
    }

    @Test
    void districtAdminCanManageOwnDistrictPrincipalAndTeacher() {
        asDistrictAdmin();
        assertDoesNotThrow(() -> userService.createUser(
                request("principal@example.com", assignment(PRINCIPAL_ROLE_ID, 1))));
        assertDoesNotThrow(() -> userService.createUser(
                request("teacher@example.com", assignment(TEACHER_ROLE_ID, 1))));
    }

    @Test
    void districtAdminCanViewOwnDistrictUser() {
        asDistrictAdmin();
        User target = targetUser(savedAssignment(principalRole, 1));
        when(userRepository.findByIdWithRoleAssignments(10)).thenReturn(Optional.of(target));

        assertDoesNotThrow(() -> userService.getUserById(10));
    }

    @Test
    void superAdminCanCreateSuperAdminAndCrossDistrictUser() {
        asSuperAdmin();
        assertDoesNotThrow(() -> userService.createUser(
                request("sa2@example.com", assignment(SUPER_ADMIN_ROLE_ID, null))));
        assertDoesNotThrow(() -> userService.createUser(
                request("other@example.com", assignment(PRINCIPAL_ROLE_ID, 2))));
    }

    @Test
    void superAdminCanEditSuperAdmin() {
        asSuperAdmin();
        User target = targetUser(savedAssignment(superAdminRole, null));
        when(userRepository.findByIdWithRoleAssignments(10)).thenReturn(Optional.of(target));

        UserRequest request = request("sa@example.com", assignment(SUPER_ADMIN_ROLE_ID, null));
        request.setPassword("NewStrongPassword123");
        assertDoesNotThrow(() -> userService.updateUser(10, request));
    }

    @Test
    void districtAdminCannotDeleteSuperAdminMultiRoleUser() {
        asDistrictAdmin();
        when(currentUserService.getCurrentUser()).thenReturn(Optional.of(actorUser()));
        User target = targetUser(savedAssignment(superAdminRole, null), savedAssignment(principalRole, 1));
        when(userRepository.findById(10)).thenReturn(Optional.of(target));
        when(userRepository.findByIdWithRoleAssignments(10)).thenReturn(Optional.of(target));

        assertThrows(AccessDeniedException.class, () -> userService.validateDeleteAccess(10));
    }

    @Test
    void districtAdminCannotDeleteDistrictAdminMultiRoleUser() {
        asDistrictAdmin();
        when(currentUserService.getCurrentUser()).thenReturn(Optional.of(actorUser()));
        User target = targetUser(savedAssignment(districtAdminRole, 1), savedAssignment(teacherRole, 1));
        when(userRepository.findById(10)).thenReturn(Optional.of(target));
        when(userRepository.findByIdWithRoleAssignments(10)).thenReturn(Optional.of(target));

        assertThrows(AccessDeniedException.class, () -> userService.validateDeleteAccess(10));
    }

    @Test
    void districtAdminCanDeleteOwnDistrictPrincipal() {
        asDistrictAdmin();
        when(currentUserService.getCurrentUser()).thenReturn(Optional.of(actorUser()));
        User target = targetUser(savedAssignment(principalRole, 1));
        when(userRepository.findById(10)).thenReturn(Optional.of(target));
        when(userRepository.findByIdWithRoleAssignments(10)).thenReturn(Optional.of(target));

        assertDoesNotThrow(() -> userService.validateDeleteAccess(10));
    }

    @Test
    void superAdminCanDeleteAnyone() {
        asSuperAdmin();
        when(currentUserService.getCurrentUser()).thenReturn(Optional.of(actorUser()));
        User target = targetUser(savedAssignment(superAdminRole, null), savedAssignment(districtAdminRole, 2));
        when(userRepository.findById(10)).thenReturn(Optional.of(target));

        assertDoesNotThrow(() -> userService.validateDeleteAccess(10));
    }

    // ------------------------------------------------------------------ helpers

    private static User actorUser() {
        User actor = new User();
        actor.setUserId(99);
        actor.setEmail("actor@example.com");
        return actor;
    }

    private static Role role(int roleId, String roleName) {
        Role role = new Role();
        role.setRoleId(roleId);
        role.setRoleName(roleName);
        return role;
    }

    private static UserRoleAssignmentRequest assignment(int roleId, Integer districtId) {
        UserRoleAssignmentRequest assignment = new UserRoleAssignmentRequest();
        assignment.setRoleId(roleId);
        assignment.setStateId(1);
        assignment.setDistrictId(districtId);
        assignment.setIsActive(true);
        return assignment;
    }

    private static UserRoleAssignment savedAssignment(Role role, Integer districtId) {
        UserRoleAssignment assignment = new UserRoleAssignment();
        assignment.setRole(role);
        assignment.setDistrictId(districtId);
        assignment.setStateId(1);
        assignment.setIsActive(true);
        return assignment;
    }

    private static User targetUser(UserRoleAssignment... assignments) {
        User user = new User();
        user.setUserId(10);
        user.setEmail("target@example.com");
        user.setDisplayName("Target User");
        user.setRoleAssignments(new ArrayList<>(List.of(assignments)));
        return user;
    }

    private static UserRequest request(String email, UserRoleAssignmentRequest... assignments) {
        UserRequest request = new UserRequest();
        request.setEmail(email);
        request.setPassword("StrongPassword123");
        request.setFirstName("First");
        request.setLastName("Last");
        request.setIsActive(true);
        request.setRoleAssignments(new ArrayList<>(List.of(assignments)));
        return request;
    }
}
