package com.simplify.service.security;

import java.util.Optional;

/**
 * Minimum password requirements for every path that sets a new password
 * (self-registration, password reset, and admin-created or admin-edited users).
 * Existing stored passwords are never re-validated, so no user is forced to reset.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;
    public static final String MIN_LENGTH_MESSAGE = "Password must be at least 12 characters";

    private PasswordPolicy() {
    }

    /** Returns an error message when the password is missing or too short. */
    public static Optional<String> validate(String password) {
        if (password == null || password.isBlank()) {
            return Optional.of("password is required");
        }
        if (password.length() < MIN_LENGTH) {
            return Optional.of(MIN_LENGTH_MESSAGE);
        }
        return Optional.empty();
    }
}
