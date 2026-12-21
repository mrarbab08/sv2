package com.simplify.service.user;

import com.simplify.dto.user.UserItemDto;
import com.simplify.dto.user.UserListAccessResult;
import com.simplify.dto.user.UserListFilter;
import com.simplify.dto.user.UserRequest;
import com.simplify.dto.user.UserRoleAssignmentItemDto;
import com.simplify.dto.user.UserRoleAssignmentRequest;
import com.simplify.config.JwtAuthenticationDetails;
import com.simplify.entity.Role;
import com.simplify.entity.User;
import com.simplify.entity.UserRoleAssignment;
import com.simplify.entity.District;
import com.simplify.entity.Campus;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.RoleRepository;
import com.simplify.repository.StateRepository;
import com.simplify.repository.TeacherRepository;
import com.simplify.repository.UserRepository;
import com.simplify.repository.UserRoleAssignmentRepository;
import com.simplify.service.security.PasswordPolicy;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class UserService {

    private static final String ROLE_SUPER_ADMIN = "SuperAdmin";
    private static final String ROLE_DISTRICT_ADMIN = "DistrictAdmin";
    private static final String ROLE_PRINCIPAL = "Principal";
    private static final String ROLE_TEACHER = "Teacher";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final DistrictRepository districtRepository;
    private final CampusRepository campusRepository;
    private final TeacherRepository teacherRepository;
    private final StateRepository stateRepository;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUserService currentUserService;
    private final UserRoleAssignmentRepository userRoleAssignmentRepository;

    public UserService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            DistrictRepository districtRepository,
            CampusRepository campusRepository,
            TeacherRepository teacherRepository,
            StateRepository stateRepository,
            PasswordEncoder passwordEncoder,
            CurrentUserService currentUserService,
            UserRoleAssignmentRepository userRoleAssignmentRepository) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.districtRepository = districtRepository;
        this.campusRepository = campusRepository;
        this.teacherRepository = teacherRepository;
        this.stateRepository = stateRepository;
        this.passwordEncoder = passwordEncoder;
        this.currentUserService = currentUserService;
        this.userRoleAssignmentRepository = userRoleAssignmentRepository;
    }

    @Transactional(readOnly = true)
    public UserListAccessResult resolveListAccess(Integer districtId) {
        return resolveListAccess(districtId, null, null);
    }

    @Transactional(readOnly = true)
    public UserListAccessResult resolveListAccess(
            Integer districtId, Integer userRoleAssignmentId, Integer roleId) {
        Optional<User> currentUser = currentUserService.getCurrentUser();
        if (currentUser.isEmpty()) {
            return UserListAccessResult.denied(403, "Not authorized to list users");
        }

        ListRoleContext context = resolveListRoleContext(
                currentUser.get(), userRoleAssignmentId, roleId);
        if (context.getError().isPresent()) {
            String message = context.getError().get();
            int status = message.contains("must both be provided") || message.contains("does not match")
                    ? 400
                    : 403;
            return UserListAccessResult.denied(status, message);
        }

        String activeRole = context.getRoleName();
        Integer scopedDistrictId = context.getDistrictId();
        Integer scopedCampusId = context.getCampusId();
        Integer currentUserId = currentUser.get().getUserId();
        Integer activeAssignmentId = context.getUserRoleAssignmentId();

        if (ROLE_SUPER_ADMIN.equals(activeRole)) {
            return UserListAccessResult.allowed(new UserListFilter(
                    districtId, null, null, currentUserId, activeAssignmentId));
        }

        if (districtId == null) {
            return UserListAccessResult.denied(400, "districtId is required");
        }
        if (scopedDistrictId == null || !districtId.equals(scopedDistrictId)) {
            return UserListAccessResult.denied(403, "Not authorized to list users for district: " + districtId);
        }

        Set<String> subordinateRoles = visibleSubordinateRoleNames(activeRole);
        if (ROLE_TEACHER.equals(activeRole)) {
            return UserListAccessResult.allowed(new UserListFilter(
                    districtId, Set.of(), null, currentUserId, activeAssignmentId));
        }
        if (ROLE_DISTRICT_ADMIN.equals(activeRole)) {
            return UserListAccessResult.allowed(new UserListFilter(
                    districtId, subordinateRoles, null, currentUserId, activeAssignmentId));
        }
        if (ROLE_PRINCIPAL.equals(activeRole)) {
            return UserListAccessResult.allowed(new UserListFilter(
                    districtId, subordinateRoles, scopedCampusId, currentUserId, activeAssignmentId));
        }

        return UserListAccessResult.denied(403, "Not authorized to list users");
    }

    private ListRoleContext resolveListRoleContext(
            User currentUser, Integer userRoleAssignmentId, Integer roleId) {
        if (userRoleAssignmentId != null || roleId != null) {
            if (userRoleAssignmentId == null || roleId == null) {
                return ListRoleContext.failed("userRoleAssignmentId and roleId must both be provided");
            }
            Optional<UserRoleAssignment> assignmentOpt = userRoleAssignmentRepository
                    .findActiveByIdAndUserId(userRoleAssignmentId, currentUser.getUserId());
            if (assignmentOpt.isEmpty()) {
                return ListRoleContext.failed("Role assignment not found or inactive: " + userRoleAssignmentId);
            }
            UserRoleAssignment assignment = assignmentOpt.get();
            if (!roleId.equals(assignment.getRole().getRoleId())) {
                return ListRoleContext.failed("roleId does not match userRoleAssignmentId");
            }
            return ListRoleContext.of(
                    assignment.getRole().getRoleName(),
                    assignment.getDistrictId(),
                    assignment.getCampusId(),
                    assignment.getUserRoleAssignmentId());
        }

        Optional<String> activeRoleOpt = currentUserService.getCurrentActiveRoleName();
        if (activeRoleOpt.isEmpty()) {
            return ListRoleContext.failed("Not authorized to list users");
        }
        Optional<JwtAuthenticationDetails> jwtDetails = currentUserService.getCurrentJwtDetails();
        return ListRoleContext.of(
                activeRoleOpt.get(),
                districtIdFromJwt(jwtDetails),
                campusIdFromJwt(jwtDetails),
                userRoleAssignmentIdFromJwt(jwtDetails));
    }

    private static Set<String> visibleSubordinateRoleNames(String activeRoleName) {
        if (ROLE_DISTRICT_ADMIN.equals(activeRoleName)) {
            return Set.of(ROLE_PRINCIPAL, ROLE_TEACHER);
        }
        if (ROLE_PRINCIPAL.equals(activeRoleName)) {
            return Set.of(ROLE_TEACHER);
        }
        return Set.of();
    }

    /**
     * Roles the current user may assign, based on the active JWT role (not all DB assignments).
     * A null return means all roles (SuperAdmin).
     */
    @Transactional(readOnly = true)
    public Set<String> resolveAssignableRoleNames() {
        Optional<String> activeRole = currentUserService.getCurrentActiveRoleName();
        if (activeRole.isEmpty()) {
            return Set.of();
        }
        // Do not use Optional.map here: SuperAdmin returns null (all roles), and map() would drop that.
        return assignableRoleNamesForActiveRole(activeRole.get());
    }

    private static Set<String> assignableRoleNamesForActiveRole(String activeRoleName) {
        if (ROLE_SUPER_ADMIN.equals(activeRoleName)) {
            return null;
        }
        if (ROLE_DISTRICT_ADMIN.equals(activeRoleName)) {
            return Set.of(ROLE_DISTRICT_ADMIN, ROLE_PRINCIPAL, ROLE_TEACHER);
        }
        if (ROLE_PRINCIPAL.equals(activeRoleName)) {
            return Set.of(ROLE_PRINCIPAL, ROLE_TEACHER);
        }
        return Set.of();
    }

    @Transactional(readOnly = true)
    public List<Role> listRolesForCurrentUser(boolean activeOnly) {
        Set<String> assignable = resolveAssignableRoleNames();
        List<Role> all = loadAllRoles(activeOnly);
        if (assignable == null) {
            return all;
        }
        return all.stream().filter(role -> assignable.contains(role.getRoleName())).toList();
    }

    @Transactional(readOnly = true)
    public List<Role> listAllRoles(boolean activeOnly) {
        return loadAllRoles(activeOnly);
    }

    private List<Role> loadAllRoles(boolean activeOnly) {
        return activeOnly
                ? roleRepository.findByIsActiveTrueOrderByRoleNameAsc()
                : roleRepository.findAllByOrderByRoleNameAsc();
    }

    @Transactional(readOnly = true)
    public Optional<Role> getRoleByIdForCurrentUser(Integer roleId) {
        return roleRepository.findById(roleId).filter(this::isRoleVisibleToCurrentUser);
    }

    private boolean isRoleVisibleToCurrentUser(Role role) {
        Set<String> assignable = resolveAssignableRoleNames();
        return assignable == null || assignable.contains(role.getRoleName());
    }

    @Transactional(readOnly = true)
    public List<UserItemDto> listUsers(boolean activeOnly, UserListFilter filter) {
        return userRepository.findAllWithRoleAssignments().stream()
                .filter(user -> !activeOnly || Boolean.TRUE.equals(user.getIsActive()))
                .filter(user -> hasVisibleAssignment(user, filter))
                .map(user -> toFilteredItemDto(user, filter))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<UserItemDto> getUserById(Integer userId) {
        return userRepository.findByIdWithRoleAssignments(userId).map(user -> {
            requireManageableTarget(user);
            return toItemDto(user);
        });
    }

    public Optional<String> validateCreateRequest(UserRequest request) {
        Optional<String> passwordError = PasswordPolicy.validate(request.getPassword());
        if (passwordError.isPresent()) {
            return passwordError;
        }
        return validateRequest(request, null);
    }

    public Optional<String> validateUpdateRequest(Integer userId, UserRequest request) {
        if (userRepository.findById(userId).isEmpty()) {
            return Optional.of("User not found: " + userId);
        }
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            Optional<String> passwordError = PasswordPolicy.validate(request.getPassword());
            if (passwordError.isPresent()) {
                return passwordError;
            }
        }
        return validateRequest(request, userId);
    }

    @Transactional
    public UserItemDto createUser(UserRequest request) {
        requireManageableAssignments(request.getRoleAssignments());
        String email = normalizeEmail(request.getEmail());
        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setFirstName(trimToNull(request.getFirstName()));
        user.setLastName(trimToNull(request.getLastName()));
        user.setDisplayName(resolveDisplayName(
                request.getDisplayName(), request.getFirstName(), request.getLastName(), email));
        user.setIsActive(request.getIsActive() != null ? request.getIsActive() : true);
        user.setCreatedBy(trimToNull(request.getCreatedBy()));
        user.setUpdatedBy(trimToNull(request.getUpdatedBy()));
        applyRoleAssignments(user, request.getRoleAssignments(), user.getCreatedBy(), user.getUpdatedBy());
        user = userRepository.save(user);
        return userRepository.findByIdWithRoleAssignments(user.getUserId())
                .map(UserService::toItemDto)
                .orElseThrow();
    }

    @Transactional
    public Optional<UserItemDto> updateUser(Integer userId, UserRequest request) {
        return userRepository.findByIdWithRoleAssignments(userId).map(existing -> {
            requireManageableTarget(existing);
            requireManageableAssignments(request.getRoleAssignments());
            String email = normalizeEmail(request.getEmail());
            existing.setEmail(email);
            if (request.getPassword() != null && !request.getPassword().isBlank()) {
                existing.setPassword(passwordEncoder.encode(request.getPassword()));
            }
            existing.setFirstName(trimToNull(request.getFirstName()));
            existing.setLastName(trimToNull(request.getLastName()));
            existing.setDisplayName(resolveDisplayName(
                    request.getDisplayName(), request.getFirstName(), request.getLastName(), email));
            existing.setIsActive(request.getIsActive() != null ? request.getIsActive() : true);
            if (request.getUpdatedBy() != null && !request.getUpdatedBy().isBlank()) {
                existing.setUpdatedBy(request.getUpdatedBy().trim());
            }
            applyRoleAssignments(
                    existing,
                    request.getRoleAssignments(),
                    existing.getCreatedBy(),
                    existing.getUpdatedBy());
            User saved = userRepository.save(existing);
            return userRepository.findByIdWithRoleAssignments(saved.getUserId())
                    .map(UserService::toItemDto)
                    .orElseThrow();
        });
    }

    @Transactional
    public Optional<String> validateDeleteAccess(Integer targetUserId) {
        if (userRepository.findById(targetUserId).isEmpty()) {
            return Optional.of("User not found: " + targetUserId);
        }
        Optional<User> currentUser = currentUserService.getCurrentUser();
        if (currentUser.isPresent() && currentUser.get().getUserId().equals(targetUserId)) {
            return Optional.of("Cannot delete your own account");
        }
        Optional<String> activeRole = currentUserService.getCurrentActiveRoleName();
        if (activeRole.isEmpty()) {
            return Optional.of("Not authorized to delete users");
        }
        if (ROLE_SUPER_ADMIN.equals(activeRole.get())) {
            return Optional.empty();
        }
        Optional<JwtAuthenticationDetails> jwtDetails = currentUserService.getCurrentJwtDetails();
        Integer jwtDistrictId = districtIdFromJwt(jwtDetails);
        if (jwtDistrictId == null) {
            return Optional.of("Not authorized to delete users");
        }
        UserListAccessResult access = resolveListAccess(jwtDistrictId);
        if (!access.isAllowed()) {
            return Optional.of(access.getMessage() != null ? access.getMessage() : "Not authorized to delete users");
        }
        User target = userRepository.findByIdWithRoleAssignments(targetUserId).orElseThrow();
        // A non-SuperAdmin may delete only Principal/Teacher users whose every assignment
        // is in their own district - never a District Admin or SuperAdmin holder.
        requireManageableTarget(target);
        return Optional.empty();
    }

    @Transactional
    public boolean deleteUser(Integer userId) {
        return userRepository.findByIdWithRoleAssignments(userId)
                .map(user -> {
                    userRepository.delete(user);
                    return true;
                })
                .orElse(false);
    }

    private boolean isSuperAdminActor() {
        return currentUserService.getCurrentActiveRoleName()
                .map(ROLE_SUPER_ADMIN::equals)
                .orElse(false);
    }

    private Integer actorDistrictId() {
        return districtIdFromJwt(currentUserService.getCurrentJwtDetails());
    }

    /**
     * A non-SuperAdmin actor (District Admin with Users access) may only assign
     * Principal or Teacher inside their own district. SuperAdmin is unrestricted.
     */
    private void requireManageableAssignment(Role role, Integer districtId) {
        if (isSuperAdminActor()) {
            return;
        }
        String roleName = role.getRoleName() == null ? "" : role.getRoleName().trim();
        if (!ROLE_PRINCIPAL.equals(roleName) && !ROLE_TEACHER.equals(roleName)) {
            throw new AccessDeniedException("You cannot assign the " + roleName + " role.");
        }
        Integer actorDistrictId = actorDistrictId();
        if (actorDistrictId == null) {
            throw new AccessDeniedException("You are not authorized to manage users.");
        }
        if (districtId == null || !actorDistrictId.equals(districtId)) {
            throw new AccessDeniedException("You can only manage users in your own district.");
        }
    }

    private void requireManageableAssignments(List<UserRoleAssignmentRequest> assignments) {
        if (assignments == null) {
            return;
        }
        for (UserRoleAssignmentRequest assignment : assignments) {
            if (assignment.getRoleId() == null) {
                continue;
            }
            roleRepository.findById(assignment.getRoleId()).ifPresent(role ->
                    requireManageableAssignment(role, assignment.getDistrictId()));
        }
    }

    /**
     * A non-SuperAdmin actor may only view or edit users whose assignments all live
     * in their own district, and may never touch a District Admin or SuperAdmin
     * account (this also blocks resetting their password).
     */
    private void requireManageableTarget(User user) {
        if (isSuperAdminActor()) {
            return;
        }
        Integer actorDistrictId = actorDistrictId();
        if (actorDistrictId == null) {
            throw new AccessDeniedException("You are not authorized to manage users.");
        }
        for (UserRoleAssignment assignment : user.getRoleAssignments()) {
            String roleName = assignment.getRole() == null ? "" : assignment.getRole().getRoleName();
            if (ROLE_SUPER_ADMIN.equals(roleName) || ROLE_DISTRICT_ADMIN.equals(roleName)) {
                throw new AccessDeniedException("You cannot manage a " + roleName + " account.");
            }
            if (!actorDistrictId.equals(assignment.getDistrictId())) {
                throw new AccessDeniedException("You can only manage users in your own district.");
            }
        }
    }

    private Optional<String> validateRequest(UserRequest request, Integer excludeUserId) {
        String email = request.getEmail() != null ? request.getEmail().trim() : "";
        if (email.isEmpty()) {
            return Optional.of("email is required");
        }
        if (userRepository.existsByEmailIgnoreCaseExcludingUserId(email, excludeUserId)) {
            return Optional.of("Email already registered: " + email);
        }
        List<UserRoleAssignmentRequest> assignments = request.getRoleAssignments();
        if (assignments == null || assignments.isEmpty()) {
            return Optional.of("At least one role assignment is required");
        }
        Set<String> seenKeys = new HashSet<>();
        for (UserRoleAssignmentRequest assignment : assignments) {
            Optional<String> assignmentError = validateRoleAssignment(assignment);
            if (assignmentError.isPresent()) {
                return assignmentError;
            }
            String key = assignmentKey(assignment);
            if (!seenKeys.add(key)) {
                return Optional.of("Duplicate role assignment in request: " + key);
            }
        }
        return Optional.empty();
    }

    private Optional<String> validateRoleAssignment(UserRoleAssignmentRequest assignment) {
        if (assignment.getRoleId() == null) {
            return Optional.of("roleId is required for each role assignment");
        }
        Optional<Role> roleOpt = roleRepository.findById(assignment.getRoleId());
        if (roleOpt.isEmpty()) {
            return Optional.of("Role not found: " + assignment.getRoleId());
        }
        if (Boolean.FALSE.equals(roleOpt.get().getIsActive())) {
            return Optional.of("Role is inactive: " + assignment.getRoleId());
        }

        String roleName = roleOpt.get().getRoleName();
        Integer stateId = assignment.getStateId();
        Integer districtId = assignment.getDistrictId();
        Integer campusId = assignment.getCampusId();
        Integer teacherId = assignment.getTeacherId();

        switch (roleName) {
            case ROLE_SUPER_ADMIN:
                if (districtId != null || campusId != null || teacherId != null) {
                    return Optional.of("SuperAdmin role must not have districtId, campusId, or teacherId");
                }
                break;
            case ROLE_DISTRICT_ADMIN:
                if (districtId == null) {
                    return Optional.of("DistrictAdmin role requires districtId");
                }
                if (campusId != null || teacherId != null) {
                    return Optional.of("DistrictAdmin role must not have campusId or teacherId");
                }
                break;
            case ROLE_PRINCIPAL:
                if (districtId == null || campusId == null) {
                    return Optional.of("Principal role requires districtId and campusId");
                }
                if (teacherId != null) {
                    return Optional.of("Principal role must not have teacherId");
                }
                break;
            case ROLE_TEACHER:
                if (teacherId == null) {
                    return Optional.of("Teacher role requires teacherId");
                }
                break;
            default:
                break;
        }

        if (districtId != null && districtRepository.findById(districtId).isEmpty()) {
            return Optional.of("District not found: " + districtId);
        }
        if (districtId != null) {
            District district = districtRepository.findById(districtId).orElseThrow();
            if (stateId == null) {
                stateId = district.getStateId();
            } else if (!stateId.equals(district.getStateId())) {
                return Optional.of("stateId does not match district state for districtId: " + districtId);
            }
        } else if (stateId == null) {
            return Optional.of("stateId is required when districtId is not provided");
        }
        if (stateRepository.findById(stateId).isEmpty()) {
            return Optional.of("State not found: " + stateId);
        }
        assignment.setStateId(stateId);

        if (campusId != null) {
            Optional<Campus> campus = campusRepository.findById(campusId);
            if (campus.isEmpty()) {
                return Optional.of("Campus not found: " + campusId);
            }
            if (districtId != null && !districtId.equals(campus.get().getDistrictId())) {
                return Optional.of("Campus does not belong to district: " + districtId);
            }
        }
        if (teacherId != null && teacherRepository.findById(teacherId).isEmpty()) {
            return Optional.of("Teacher not found: " + teacherId);
        }
        return Optional.empty();
    }

    private void applyRoleAssignments(
            User user,
            List<UserRoleAssignmentRequest> assignments,
            String createdBy,
            String updatedBy) {
        Map<String, UserRoleAssignment> existingByKey = new LinkedHashMap<>();
        for (UserRoleAssignment existing : user.getRoleAssignments()) {
            existingByKey.put(assignmentKey(existing), existing);
        }

        Set<String> requestedKeys = new HashSet<>();
        for (UserRoleAssignmentRequest req : assignments) {
            String key = assignmentKey(req);
            requestedKeys.add(key);

            Role role = roleRepository.findById(req.getRoleId()).orElseThrow();
            String roleDescription = trimToNull(req.getRoleDescription());
            String resolvedDescription = roleDescription != null ? roleDescription : role.getDescription();
            Integer stateId = resolveStateId(req);
            Boolean isActive = req.getIsActive() != null ? req.getIsActive() : true;
            Boolean ttessAccess = req.getTtessAccess() != null ? req.getTtessAccess() : true;
            Boolean classroomObservationAccess = req.getClassroomObservationAccess() != null
                    ? req.getClassroomObservationAccess() : true;
            Boolean usersAccess = req.getUsersAccess() != null ? req.getUsersAccess() : true;

            UserRoleAssignment assignment = existingByKey.get(key);
            if (assignment != null) {
                assignment.setRole(role);
                assignment.setRoleDescription(resolvedDescription);
                assignment.setStateId(stateId);
                assignment.setDistrictId(req.getDistrictId());
                assignment.setCampusId(req.getCampusId());
                assignment.setTeacherId(req.getTeacherId());
                assignment.setIsActive(isActive);
                assignment.setTtessAccess(ttessAccess);
                assignment.setClassroomObservationAccess(classroomObservationAccess);
                assignment.setUsersAccess(usersAccess);
                assignment.setUpdatedBy(updatedBy);
            } else {
                UserRoleAssignment newAssignment = new UserRoleAssignment();
                newAssignment.setUser(user);
                newAssignment.setRole(role);
                newAssignment.setRoleDescription(resolvedDescription);
                newAssignment.setStateId(stateId);
                newAssignment.setDistrictId(req.getDistrictId());
                newAssignment.setCampusId(req.getCampusId());
                newAssignment.setTeacherId(req.getTeacherId());
                newAssignment.setIsActive(isActive);
                newAssignment.setTtessAccess(ttessAccess);
                newAssignment.setClassroomObservationAccess(classroomObservationAccess);
                newAssignment.setUsersAccess(usersAccess);
                newAssignment.setCreatedBy(createdBy);
                newAssignment.setUpdatedBy(updatedBy);
                user.getRoleAssignments().add(newAssignment);
            }
        }

        user.getRoleAssignments().removeIf(assignment -> !requestedKeys.contains(assignmentKey(assignment)));
    }

    private Integer resolveStateId(UserRoleAssignmentRequest req) {
        if (req.getStateId() != null) {
            return req.getStateId();
        }
        if (req.getDistrictId() != null) {
            return districtRepository.findById(req.getDistrictId())
                    .map(d -> d.getStateId())
                    .orElseThrow(() -> new IllegalStateException("District not found: " + req.getDistrictId()));
        }
        throw new IllegalStateException("stateId is required for roleId: " + req.getRoleId());
    }

    private static String assignmentKey(UserRoleAssignmentRequest assignment) {
        return assignment.getRoleId()
                + "|" + (assignment.getDistrictId() != null ? assignment.getDistrictId() : "null")
                + "|" + (assignment.getCampusId() != null ? assignment.getCampusId() : "null")
                + "|" + (assignment.getTeacherId() != null ? assignment.getTeacherId() : "null");
    }

    private static String assignmentKey(UserRoleAssignment assignment) {
        return assignment.getRole().getRoleId()
                + "|" + (assignment.getDistrictId() != null ? assignment.getDistrictId() : "null")
                + "|" + (assignment.getCampusId() != null ? assignment.getCampusId() : "null")
                + "|" + (assignment.getTeacherId() != null ? assignment.getTeacherId() : "null");
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }

    private static String resolveDisplayName(String displayName, String firstName, String lastName, String email) {
        if (displayName != null && !displayName.isBlank()) {
            return displayName.trim();
        }
        String combined = combineName(firstName, lastName);
        if (!combined.isBlank()) {
            return combined;
        }
        return email;
    }

    private static String combineName(String firstName, String lastName) {
        String first = firstName != null ? firstName.trim() : "";
        String last = lastName != null ? lastName.trim() : "";
        if (first.isEmpty() && last.isEmpty()) {
            return "";
        }
        if (first.isEmpty()) {
            return last;
        }
        if (last.isEmpty()) {
            return first;
        }
        return first + " " + last;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static UserItemDto toItemDto(User user) {
        UserItemDto dto = new UserItemDto();
        dto.setUserId(user.getUserId());
        dto.setEmail(user.getEmail());
        dto.setDisplayName(user.getDisplayName());
        dto.setFirstName(user.getFirstName());
        dto.setLastName(user.getLastName());
        dto.setIsActive(user.getIsActive());
        dto.setCreatedAt(user.getCreatedAt());
        dto.setUpdatedAt(user.getUpdatedAt());
        dto.setCreatedBy(user.getCreatedBy());
        dto.setUpdatedBy(user.getUpdatedBy());
        dto.setRoleAssignments(user.getRoleAssignments().stream()
                .map(UserService::toRoleAssignmentDto)
                .toList());
        return dto;
    }

    private static UserItemDto toFilteredItemDto(User user, UserListFilter filter) {
        UserItemDto dto = toItemDto(user);
        dto.setRoleAssignments(dto.getRoleAssignments().stream()
                .filter(assignment -> assignmentMatchesFilter(assignment, filter))
                .toList());
        return dto;
    }

    private static boolean hasVisibleAssignment(User user, UserListFilter filter) {
        if (filter.includeUserId() != null && filter.includeUserId().equals(user.getUserId())) {
            return true;
        }
        if (filter.visibleRoleNames() != null && filter.visibleRoleNames().isEmpty()) {
            return false;
        }
        return user.getRoleAssignments().stream()
                .filter(assignment -> Boolean.TRUE.equals(assignment.getIsActive()))
                .anyMatch(assignment -> entityAssignmentMatchesFilter(assignment, filter));
    }

    private static boolean assignmentMatchesFilter(UserRoleAssignmentItemDto assignment, UserListFilter filter) {
        if (filter.activeUserRoleAssignmentId() != null
                && filter.activeUserRoleAssignmentId().equals(assignment.getUserRoleAssignmentId())) {
            return true;
        }
        if (filter.visibleRoleNames() != null && filter.visibleRoleNames().isEmpty()) {
            return false;
        }
        if (filter.visibleRoleNames() != null && !filter.visibleRoleNames().contains(assignment.getRoleName())) {
            return false;
        }
        if (!matchesDistrictScope(filter, assignment.getRoleName(), assignment.getDistrictId())) {
            return false;
        }
        if (filter.principalCampusId() != null
                && (ROLE_TEACHER.equals(assignment.getRoleName())
                    || ROLE_PRINCIPAL.equals(assignment.getRoleName()))) {
            if (assignment.getCampusId() != null
                    && !filter.principalCampusId().equals(assignment.getCampusId())) {
                return false;
            }
        }
        return true;
    }

    private static boolean entityAssignmentMatchesFilter(UserRoleAssignment assignment, UserListFilter filter) {
        if (filter.activeUserRoleAssignmentId() != null
                && filter.activeUserRoleAssignmentId().equals(assignment.getUserRoleAssignmentId())) {
            return true;
        }
        if (filter.visibleRoleNames() != null && filter.visibleRoleNames().isEmpty()) {
            return false;
        }
        if (filter.visibleRoleNames() != null
                && !filter.visibleRoleNames().contains(assignment.getRole().getRoleName())) {
            return false;
        }
        if (!matchesDistrictScope(filter, assignment.getRole().getRoleName(), assignment.getDistrictId())) {
            return false;
        }
        if (filter.principalCampusId() != null
                && (ROLE_TEACHER.equals(assignment.getRole().getRoleName())
                    || ROLE_PRINCIPAL.equals(assignment.getRole().getRoleName()))) {
            if (assignment.getCampusId() != null
                    && !filter.principalCampusId().equals(assignment.getCampusId())) {
                return false;
            }
        }
        return true;
    }

    /**
     * SuperAdmin list (visibleRoleNames is null): SuperAdmin assignments are state-scoped
     * (no districtId) and remain visible even when a districtId query filter is applied.
     */
    private static boolean matchesDistrictScope(UserListFilter filter, String roleName, Integer assignmentDistrictId) {
        if (filter.districtId() == null) {
            return true;
        }
        if (filter.visibleRoleNames() == null && ROLE_SUPER_ADMIN.equals(roleName)) {
            return true;
        }
        return assignmentDistrictId != null && filter.districtId().equals(assignmentDistrictId);
    }

    private static Integer districtIdFromJwt(Optional<JwtAuthenticationDetails> jwtDetails) {
        if (jwtDetails.isEmpty()) {
            return null;
        }
        return jwtDetails.get().districtId();
    }

    private static Integer campusIdFromJwt(Optional<JwtAuthenticationDetails> jwtDetails) {
        if (jwtDetails.isEmpty()) {
            return null;
        }
        return jwtDetails.get().campusId();
    }

    private static Integer userRoleAssignmentIdFromJwt(Optional<JwtAuthenticationDetails> jwtDetails) {
        if (jwtDetails.isEmpty()) {
            return null;
        }
        return jwtDetails.get().userRoleAssignmentId();
    }

    private static UserRoleAssignmentItemDto toRoleAssignmentDto(UserRoleAssignment assignment) {
        UserRoleAssignmentItemDto dto = new UserRoleAssignmentItemDto();
        dto.setUserRoleAssignmentId(assignment.getUserRoleAssignmentId());
        dto.setRoleId(assignment.getRole().getRoleId());
        dto.setRoleName(assignment.getRole().getRoleName());
        dto.setRoleDescription(resolveRoleDescription(assignment));
        dto.setStateId(assignment.getStateId());
        dto.setDistrictId(assignment.getDistrictId());
        dto.setCampusId(assignment.getCampusId());
        dto.setTeacherId(assignment.getTeacherId());
        dto.setIsActive(assignment.getIsActive());
        dto.setTtessAccess(assignment.getTtessAccess());
        dto.setClassroomObservationAccess(assignment.getClassroomObservationAccess());
        dto.setUsersAccess(assignment.getUsersAccess());
        dto.setCreatedAt(assignment.getCreatedAt());
        dto.setUpdatedAt(assignment.getUpdatedAt());
        return dto;
    }

    private static String resolveRoleDescription(UserRoleAssignment assignment) {
        if (assignment.getRoleDescription() != null && !assignment.getRoleDescription().isBlank()) {
            return assignment.getRoleDescription();
        }
        return assignment.getRole() != null ? assignment.getRole().getDescription() : null;
    }
}
