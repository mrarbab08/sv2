package com.simplify.config;

import com.simplify.entity.Role;
import com.simplify.entity.State;
import com.simplify.entity.User;
import com.simplify.entity.UserRoleAssignment;
import com.simplify.repository.RoleRepository;
import com.simplify.repository.StateRepository;
import com.simplify.repository.UserRepository;
import com.simplify.repository.UserRoleAssignmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Locale;

/**
 * One-time production bootstrap for the first SuperAdmin.
 *
 * <p>Runs only when {@code INITIAL_ADMIN_EMAIL} and {@code INITIAL_ADMIN_PASSWORD} are set and
 * no active SuperAdmin assignment exists yet. The password is BCrypt-hashed and is never
 * logged. A seeded state is required because {@code UserRoleAssignments.stateId} is NOT NULL;
 * {@code INITIAL_ADMIN_STATE_ID} wins, otherwise the first active seeded state is used.
 */
@Component
public class InitialAdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitialAdminBootstrap.class);
    private static final String SUPER_ADMIN = "SuperAdmin";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final StateRepository stateRepository;
    private final UserRoleAssignmentRepository assignmentRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${INITIAL_ADMIN_EMAIL:}")
    private String initialAdminEmail;

    @Value("${INITIAL_ADMIN_PASSWORD:}")
    private String initialAdminPassword;

    @Value("${INITIAL_ADMIN_NAME:}")
    private String initialAdminName;

    @Value("${INITIAL_ADMIN_STATE_ID:}")
    private String initialAdminStateId;

    public InitialAdminBootstrap(UserRepository userRepository,
                                 RoleRepository roleRepository,
                                 StateRepository stateRepository,
                                 UserRoleAssignmentRepository assignmentRepository,
                                 PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.stateRepository = stateRepository;
        this.assignmentRepository = assignmentRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = initialAdminEmail == null ? "" : initialAdminEmail.trim().toLowerCase(Locale.ROOT);
        if (!StringUtils.hasText(email) || !StringUtils.hasText(initialAdminPassword)) {
            log.info("Initial admin bootstrap skipped: INITIAL_ADMIN_EMAIL/INITIAL_ADMIN_PASSWORD not set.");
            return;
        }

        Role superAdmin = roleRepository.findByRoleName(SUPER_ADMIN).orElse(null);
        if (superAdmin == null) {
            log.warn("Initial admin bootstrap skipped: SuperAdmin role is not seeded yet.");
            return;
        }
        if (assignmentRepository.existsActiveByRoleName(SUPER_ADMIN)) {
            log.info("Initial admin bootstrap skipped: an active SuperAdmin already exists.");
            return;
        }

        Integer stateId = resolveStateId();
        if (stateId == null) {
            log.warn("Initial admin bootstrap skipped: no valid seeded state (set INITIAL_ADMIN_STATE_ID).");
            return;
        }
        if (userRepository.existsByEmail(email)) {
            log.warn("Initial admin bootstrap skipped: {} already exists without an active SuperAdmin assignment.",
                    email);
            return;
        }

        String name = StringUtils.hasText(initialAdminName) ? initialAdminName.trim() : "Initial Admin";
        String[] parts = name.split("\\s+", 2);

        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(initialAdminPassword));
        user.setDisplayName(name);
        user.setFirstName(parts[0]);
        user.setLastName(parts.length > 1 ? parts[1] : "");
        user.setIsActive(true);
        user.setCreatedBy("initial-admin-bootstrap");
        user.setUpdatedBy("initial-admin-bootstrap");
        user = userRepository.saveAndFlush(user);

        UserRoleAssignment assignment = new UserRoleAssignment();
        assignment.setUser(user);
        assignment.setRole(superAdmin);
        assignment.setRoleDescription(superAdmin.getDescription());
        assignment.setStateId(stateId);
        assignment.setIsActive(true);
        assignment.setCreatedBy("initial-admin-bootstrap");
        assignment.setUpdatedBy("initial-admin-bootstrap");
        assignmentRepository.saveAndFlush(assignment);

        log.info("Initial SuperAdmin created for {} (password not logged).", email);
    }

    private Integer resolveStateId() {
        if (StringUtils.hasText(initialAdminStateId)) {
            try {
                Integer requested = Integer.valueOf(initialAdminStateId.trim());
                if (stateRepository.findById(requested).isPresent()) return requested;
            } catch (NumberFormatException ignored) {
                // fall through to the seeded state
            }
            log.warn("INITIAL_ADMIN_STATE_ID is not a valid state id; falling back to the first active state.");
        }
        return stateRepository.findByIsActiveTrueOrderByStateCodeAsc().stream()
                .map(State::getStateId)
                .findFirst()
                .orElse(null);
    }
}
