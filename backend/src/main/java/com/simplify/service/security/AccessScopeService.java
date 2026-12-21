package com.simplify.service.security;

import com.simplify.config.JwtAuthenticationDetails;
import com.simplify.entity.Campus;
import com.simplify.entity.Teacher;
import com.simplify.entity.User;
import com.simplify.entity.UserRoleAssignment;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.TeacherRepository;
import com.simplify.service.user.CurrentUserService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Backend scope of the signed-in role. Reads the same JWT details and role
 * assignments the rest of the application uses; no new role model.
 */
@Service
public class AccessScopeService {

    public record Scope(String roleName, Integer userId, Integer districtId,
                        Integer campusId, Integer teacherId, String teacherExternalId) {

        public boolean isSuperAdmin() {
            return roleName != null && roleName.equalsIgnoreCase("SuperAdmin");
        }

        public boolean isTeacher() {
            return roleName != null && roleName.trim().equalsIgnoreCase("teacher");
        }
    }

    /** Exact role names understood by the backend. Anything else is denied, never defaulted. */
    private static final java.util.Set<String> KNOWN_ROLES =
            java.util.Set.of("superadmin", "districtadmin", "principal", "teacher");

    private final CurrentUserService currentUserService;
    private final TeacherRepository teacherRepository;
    private final CampusRepository campusRepository;

    public AccessScopeService(CurrentUserService currentUserService,
                              TeacherRepository teacherRepository,
                              CampusRepository campusRepository) {
        this.currentUserService = currentUserService;
        this.teacherRepository = teacherRepository;
        this.campusRepository = campusRepository;
    }

    public Scope current() {
        User user = currentUserService.getCurrentUser()
                .orElseThrow(() -> new AccessDeniedException("Your portal account could not be resolved."));
        JwtAuthenticationDetails jwt = currentUserService.getCurrentJwtDetails().orElse(null);
        var assignments = currentUserService.getCurrentUserActiveAssignments();

        String roleName = jwt != null && jwt.roleName() != null ? jwt.roleName()
                : assignments.stream().map(a -> a.getRole() == null ? "" : a.getRole().getRoleName())
                        .filter(r -> !r.isBlank()).findFirst().orElse("");
        if (roleName == null || !KNOWN_ROLES.contains(roleName.trim().toLowerCase(Locale.ROOT))) {
            throw new AccessDeniedException("Your account role is not recognised.");
        }
        Integer districtId = jwt == null ? null : jwt.districtId();
        if (districtId == null) {
            districtId = assignments.stream().map(UserRoleAssignment::getDistrictId)
                    .filter(Objects::nonNull).findFirst().orElse(null);
        }
        Integer campusId = jwt == null ? null : jwt.campusId();
        Integer teacherId = jwt == null ? null : jwt.teacherId();
        if (teacherId == null) {
            teacherId = assignments.stream().map(UserRoleAssignment::getTeacherId)
                    .filter(Objects::nonNull).findFirst().orElse(null);
        }
        String teacherExternalId = null;
        if (teacherId != null) {
            Teacher teacher = teacherRepository.findById(teacherId).orElse(null);
            teacherExternalId = teacher == null ? null : teacher.getTeacherIdExternal();
        }
        return new Scope(roleName, user.getUserId(), districtId, campusId, teacherId, teacherExternalId);
    }

    /**
     * Validates a requested district against the caller's own district and returns the
     * district that may actually be queried. SuperAdmin keeps today's behaviour.
     */
    public Integer scopeDistrict(Integer requestedDistrictId) {
        Scope scope = current();
        if (scope.isSuperAdmin()) return requestedDistrictId;
        if (scope.districtId() == null) {
            throw new AccessDeniedException("Your account is not linked to a district.");
        }
        if (requestedDistrictId != null && !requestedDistrictId.equals(scope.districtId())) {
            throw new AccessDeniedException("You can only access your own district's data.");
        }
        return scope.districtId();
    }

    public void requireSuperAdmin() {
        if (!current().isSuperAdmin()) {
            throw new AccessDeniedException("SuperAdmin role required.");
        }
    }

    public void requireNotTeacher() {
        if (current().isTeacher()) {
            throw new AccessDeniedException("Teachers cannot access this data.");
        }
    }

    /**
     * Principal callers are limited to their own assigned campus. Every other role keeps
     * the requested value. Returns the campus that may actually be queried.
     */
    public Integer scopeCampus(Integer requestedCampusId) {
        Scope scope = current();
        if (!isRole(scope, "principal")) {
            return requestedCampusId;
        }
        Integer ownCampusId = requirePrincipalCampusId(scope);
        if (requestedCampusId != null && !requestedCampusId.equals(ownCampusId)) {
            throw new AccessDeniedException("You can only access your own campus's data.");
        }
        return ownCampusId;
    }

    /**
     * Same as {@link #scopeCampus(Integer)} for endpoints that identify the campus by code.
     * Resolves the Principal's assigned campus and rejects any other requested code.
     */
    public String scopeCampusCode(String requestedCampusCode) {
        Scope scope = current();
        if (!isRole(scope, "principal")) {
            return requestedCampusCode;
        }
        Campus own = requirePrincipalCampus(scope);
        String ownCode = own.getCampusCode();
        if (requestedCampusCode != null
                && !requestedCampusCode.trim().equalsIgnoreCase(ownCode)) {
            throw new AccessDeniedException("You can only access your own campus's data.");
        }
        return ownCode;
    }

    /** The Principal's assigned campus, or null for other roles. */
    public Integer principalCampusIdOrNull() {
        Scope scope = current();
        return isRole(scope, "principal") ? requirePrincipalCampusId(scope) : null;
    }

    /** Rejects only Principal callers; every other role keeps its current access. */
    public void requireNotPrincipal() {
        if (isRole(current(), "principal")) {
            throw new AccessDeniedException("This data is not available for a principal account.");
        }
    }

    /**
     * Writes that change district-wide setup or uploaded data are limited to DistrictAdmin
     * and SuperAdmin. Principal and Teacher callers are rejected.
     */
    public void requireDistrictAdmin() {
        Scope scope = current();
        if (!scope.isSuperAdmin() && !isRole(scope, "districtadmin")) {
            throw new AccessDeniedException("Only district administrators can perform this action.");
        }
    }

    private Integer requirePrincipalCampusId(Scope scope) {
        if (scope.campusId() == null) {
            throw new AccessDeniedException("Your principal account is not linked to a campus.");
        }
        return scope.campusId();
    }

    private Campus requirePrincipalCampus(Scope scope) {
        Integer campusId = requirePrincipalCampusId(scope);
        return campusRepository.findById(campusId)
                .orElseThrow(() -> new AccessDeniedException("Your assigned campus could not be found."));
    }

    private static boolean isRole(Scope scope, String role) {
        return scope.roleName() != null && scope.roleName().trim().equalsIgnoreCase(role);
    }

    public Scope requireTeacherSelf(Integer requestedTeacherId) {
        Scope scope = current();
        if (scope.isTeacher() && !Objects.equals(requestedTeacherId, scope.teacherId())) {
            throw new AccessDeniedException("Teachers can only access their own records.");
        }
        return scope;
    }

    /** Features that can be switched per role assignment in the Users form. */
    public enum Feature {
        TTESS("T-TESS"),
        CLASSROOM_OBSERVATION("Classroom Observation"),
        USERS("Users");

        private final String label;

        Feature(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        /** Roles whose assignment carries this toggle. SuperAdmin is handled separately. */
        boolean appliesTo(String roleName) {
            String role = roleName == null ? "" : roleName.trim();
            if (this == USERS) {
                return role.equalsIgnoreCase("DistrictAdmin");
            }
            return role.equalsIgnoreCase("DistrictAdmin")
                    || role.equalsIgnoreCase("Principal")
                    || role.equalsIgnoreCase("Teacher");
        }
    }

    /**
     * Effective access for a feature: the union over all active role assignments of the
     * signed-in user. A feature is allowed when any assignment that carries it has it
     * checked, and denied only when every such assignment has it unchecked. SuperAdmin
     * keeps unrestricted access.
     */
    public boolean hasFeatureAccess(Feature feature) {
        List<UserRoleAssignment> assignments = currentUserService.getCurrentUserActiveAssignments();
        boolean anyApplicable = false;
        for (UserRoleAssignment assignment : assignments) {
            String roleName = assignment.getRole() == null ? "" : assignment.getRole().getRoleName();
            if (roleName != null && roleName.trim().equalsIgnoreCase("SuperAdmin")) {
                return true;
            }
            if (!feature.appliesTo(roleName)) {
                continue;
            }
            anyApplicable = true;
            Boolean enabled = switch (feature) {
                case TTESS -> assignment.getTtessAccess();
                case CLASSROOM_OBSERVATION -> assignment.getClassroomObservationAccess();
                case USERS -> assignment.getUsersAccess();
            };
            if (!Boolean.FALSE.equals(enabled)) {
                return true;
            }
        }
        if (anyApplicable) {
            return false;
        }
        // No assignment carries the feature: keep the legacy active-role behaviour.
        Scope scope = current();
        return switch (feature) {
            case TTESS -> !scope.isTeacher();
            case CLASSROOM_OBSERVATION -> true;
            case USERS -> false;
        };
    }

    /** Denies the request when the feature is switched off for every assignment of the user. */
    public void requireFeature(Feature feature) {
        if (!hasFeatureAccess(feature)) {
            throw new AccessDeniedException(
                    feature.label() + " access is not enabled for your account.");
        }
    }
}
