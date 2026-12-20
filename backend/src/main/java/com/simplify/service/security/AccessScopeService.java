package com.simplify.service.security;

import com.simplify.config.JwtAuthenticationDetails;
import com.simplify.entity.Teacher;
import com.simplify.entity.User;
import com.simplify.entity.UserRoleAssignment;
import com.simplify.repository.TeacherRepository;
import com.simplify.service.user.CurrentUserService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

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

    public AccessScopeService(CurrentUserService currentUserService,
                              TeacherRepository teacherRepository) {
        this.currentUserService = currentUserService;
        this.teacherRepository = teacherRepository;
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

    public Scope requireTeacherSelf(Integer requestedTeacherId) {
        Scope scope = current();
        if (scope.isTeacher() && !Objects.equals(requestedTeacherId, scope.teacherId())) {
            throw new AccessDeniedException("Teachers can only access their own records.");
        }
        return scope;
    }
}
