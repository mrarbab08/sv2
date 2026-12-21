package com.simplify.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.simplify.dto.auth.AuthResponse;
import com.simplify.dto.auth.AuthRoleItemDto;
import com.simplify.dto.auth.LoginRequest;
import com.simplify.dto.auth.RegisterRequest;
import com.simplify.dto.auth.SwitchRoleRequest;
import com.simplify.entity.Role;
import com.simplify.entity.User;
import com.simplify.entity.UserRoleAssignment;
import com.simplify.repository.RoleRepository;
import com.simplify.repository.StateRepository;
import com.simplify.repository.UserRepository;
import com.simplify.repository.UserRoleAssignmentRepository;
import com.simplify.service.user.CurrentUserService;

import java.util.ArrayList;
import java.util.List;

/**
 * Handles user authentication (login) and SuperAdmin registration.
 */
@Service
public class AuthService {

    private static final String ROLE_SUPER_ADMIN = "SuperAdmin";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final StateRepository stateRepository;
    private final UserRoleAssignmentRepository userRoleAssignmentRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CurrentUserService currentUserService;

    public AuthService(UserRepository userRepository,
                       RoleRepository roleRepository,
                       StateRepository stateRepository,
                       UserRoleAssignmentRepository userRoleAssignmentRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       CurrentUserService currentUserService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.stateRepository = stateRepository;
        this.userRoleAssignmentRepository = userRoleAssignmentRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.currentUserService = currentUserService;
    }

    /**
     * Authenticate user by email and password. Returns user info, all active roles, and JWT for the first role.
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail().trim())
                .orElseThrow(() -> new IllegalArgumentException("Invalid email or password"));

        if (Boolean.FALSE.equals(user.getIsActive())) {
            throw new IllegalArgumentException("Account is inactive");
        }

        if (user.getPassword() == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new IllegalArgumentException("Invalid email or password");
        }

        List<UserRoleAssignment> assignments = userRoleAssignmentRepository.findActiveByUserId(user.getUserId());
        if (assignments.isEmpty()) {
            throw new IllegalArgumentException("No active role assigned to this user");
        }

        List<AuthRoleItemDto> roles = mapRoles(assignments);
        AuthRoleItemDto activeRole = roles.get(0);
        String token = jwtService.generateToken(user.getUserId(), user.getEmail(), activeRole);

        return buildAuthResponse(user, token, activeRole, roles);
    }

    /**
     * Switch active role for the authenticated user. Returns a new JWT scoped to the selected assignment.
     */
    @Transactional(readOnly = true)
    public AuthResponse switchRole(SwitchRoleRequest request) {
        User user = currentUserService.getCurrentUser()
                .orElseThrow(() -> new IllegalArgumentException("Not authenticated"));

        UserRoleAssignment assignment = userRoleAssignmentRepository
                .findActiveByIdAndUserId(request.getUserRoleAssignmentId(), user.getUserId())
                .orElseThrow(() -> new IllegalArgumentException("Role assignment not found or not active"));

        List<UserRoleAssignment> assignments = userRoleAssignmentRepository.findActiveByUserId(user.getUserId());
        AuthRoleItemDto activeRole = toRoleItem(assignment);
        List<AuthRoleItemDto> roles = mapRoles(assignments);
        String token = jwtService.generateToken(user.getUserId(), user.getEmail(), activeRole);

        return buildAuthResponse(user, token, activeRole, roles);
    }

    /**
     * Register a new user with SuperAdmin role.
     */
    @Transactional
    public AuthResponse registerSuperAdmin(RegisterRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email already registered");
        }
        // The public endpoint may create the very first SuperAdmin only. Once one exists,
        // further SuperAdmins must be created by an authenticated admin, never anonymously.
        if (userRoleAssignmentRepository.existsActiveByRoleName(ROLE_SUPER_ADMIN)) {
            throw new IllegalArgumentException("A SuperAdmin already exists. Sign in with the existing admin account.");
        }

        Role superAdminRole = roleRepository.findByRoleName(ROLE_SUPER_ADMIN)
                .orElseThrow(() -> new IllegalStateException("SuperAdmin role not found in database. Run seed_data.sql."));
        if (request.getStateId() == null) {
            throw new IllegalArgumentException("stateId is required");
        }
        if (stateRepository.findById(request.getStateId()).isEmpty()) {
            throw new IllegalArgumentException("State not found: " + request.getStateId());
        }

        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setFirstName(trim(request.getFirstName()));
        user.setLastName(trim(request.getLastName()));
        user.setDisplayName(resolveDisplayName(
                request.getDisplayName(), request.getFirstName(), request.getLastName(), email));
        user.setIsActive(true);
        user = userRepository.save(user);

        UserRoleAssignment assignment = new UserRoleAssignment();
        assignment.setUser(user);
        assignment.setRole(superAdminRole);
        assignment.setRoleDescription(superAdminRole.getDescription());
        assignment.setStateId(request.getStateId());
        assignment.setDistrictId(null);
        assignment.setCampusId(null);
        assignment.setTeacherId(null);
        assignment.setIsActive(true);
        assignment = userRoleAssignmentRepository.save(assignment);

        AuthRoleItemDto activeRole = toRoleItem(assignment);
        String token = jwtService.generateToken(user.getUserId(), user.getEmail(), activeRole);

        return buildAuthResponse(user, token, activeRole, List.of(activeRole));
    }

    private static AuthResponse buildAuthResponse(
            User user,
            String token,
            AuthRoleItemDto activeRole,
            List<AuthRoleItemDto> roles) {
        AuthResponse response = new AuthResponse();
        response.setUserId(user.getUserId());
        response.setEmail(user.getEmail());
        response.setDisplayName(user.getDisplayName());
        response.setFirstName(user.getFirstName());
        response.setLastName(user.getLastName());
        response.setToken(token);
        response.setActiveRole(activeRole);
        response.setRoles(new ArrayList<>(roles));
        return response;
    }

    private static List<AuthRoleItemDto> mapRoles(List<UserRoleAssignment> assignments) {
        List<AuthRoleItemDto> roles = new ArrayList<>(assignments.size());
        for (UserRoleAssignment assignment : assignments) {
            roles.add(toRoleItem(assignment));
        }
        return roles;
    }

    private static AuthRoleItemDto toRoleItem(UserRoleAssignment assignment) {
        AuthRoleItemDto dto = new AuthRoleItemDto();
        dto.setUserRoleAssignmentId(assignment.getUserRoleAssignmentId());
        dto.setRoleId(assignment.getRole().getRoleId());
        dto.setRoleName(assignment.getRole().getRoleName());
        dto.setRoleDescription(resolveRoleDescription(assignment));
        dto.setStateId(assignment.getStateId());
        dto.setDistrictId(assignment.getDistrictId());
        dto.setCampusId(assignment.getCampusId());
        dto.setTeacherId(assignment.getTeacherId());
        dto.setTtessAccess(Boolean.TRUE.equals(assignment.getTtessAccess()));
        dto.setClassroomObservationAccess(Boolean.TRUE.equals(assignment.getClassroomObservationAccess()));
        dto.setUsersAccess(Boolean.TRUE.equals(assignment.getUsersAccess()));
        return dto;
    }

    private static String resolveRoleDescription(UserRoleAssignment assignment) {
        if (assignment.getRoleDescription() != null && !assignment.getRoleDescription().isBlank()) {
            return assignment.getRoleDescription();
        }
        return assignment.getRole() != null ? assignment.getRole().getDescription() : null;
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String resolveDisplayName(String displayName, String firstName, String lastName, String email) {
        if (displayName != null && !displayName.isBlank()) {
            return displayName.trim();
        }
        String first = firstName != null ? firstName.trim() : "";
        String last = lastName != null ? lastName.trim() : "";
        if (!first.isEmpty() || !last.isEmpty()) {
            return (first + " " + last).trim();
        }
        return email;
    }

}
