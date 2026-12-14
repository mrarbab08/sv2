package com.simplify.service.user;

import com.simplify.config.JwtAuthenticationDetails;
import com.simplify.entity.User;
import com.simplify.entity.UserRoleAssignment;
import com.simplify.repository.UserRepository;
import com.simplify.repository.UserRoleAssignmentRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class CurrentUserService {

    private final UserRepository userRepository;
    private final UserRoleAssignmentRepository userRoleAssignmentRepository;

    public CurrentUserService(
            UserRepository userRepository,
            UserRoleAssignmentRepository userRoleAssignmentRepository) {
        this.userRepository = userRepository;
        this.userRoleAssignmentRepository = userRoleAssignmentRepository;
    }

    @Transactional(readOnly = true)
    public Optional<User> getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        Object principal = authentication.getPrincipal();
        if (!(principal instanceof String email) || email.isBlank()) {
            return Optional.empty();
        }
        return userRepository.findByEmail(email);
    }

    @Transactional(readOnly = true)
    public List<UserRoleAssignment> getCurrentUserActiveAssignments() {
        return getCurrentUser()
                .map(user -> userRoleAssignmentRepository.findActiveByUserId(user.getUserId()))
                .orElse(List.of());
    }

    /** Active role from JWT {@code role} claim (set in {@link JwtAuthenticationDetails}). */
    @Transactional(readOnly = true)
    public Optional<String> getCurrentActiveRoleName() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        Object details = authentication.getDetails();
        if (!(details instanceof JwtAuthenticationDetails jwtDetails)) {
            return Optional.empty();
        }
        String roleName = jwtDetails.roleName();
        if (roleName == null || roleName.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(roleName);
    }

    @Transactional(readOnly = true)
    public Optional<JwtAuthenticationDetails> getCurrentJwtDetails() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        Object details = authentication.getDetails();
        if (details instanceof JwtAuthenticationDetails jwtDetails) {
            return Optional.of(jwtDetails);
        }
        return Optional.empty();
    }
}
