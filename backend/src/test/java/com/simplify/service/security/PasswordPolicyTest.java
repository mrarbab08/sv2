package com.simplify.service.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordPolicyTest {

    @Test
    void rejectsShortPasswords() {
        assertEquals(PasswordPolicy.MIN_LENGTH_MESSAGE,
                PasswordPolicy.validate("Abc123!").orElseThrow());
        assertTrue(PasswordPolicy.validate("Abc12345678").isPresent());
    }

    @Test
    void acceptsTwelveOrMoreCharacters() {
        assertTrue(PasswordPolicy.validate("Abc123456789").isEmpty());
        assertTrue(PasswordPolicy.validate("a-longer passphrase").isEmpty());
    }

    @Test
    void rejectsMissingPasswords() {
        assertEquals("password is required", PasswordPolicy.validate(null).orElseThrow());
        assertEquals("password is required", PasswordPolicy.validate("   ").orElseThrow());
    }
}
