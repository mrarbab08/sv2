package com.simplify.service;

import com.simplify.config.PasswordResetProperties;
import com.simplify.dto.auth.ForgotPasswordRequest;
import com.simplify.dto.auth.ForgotPasswordResponse;
import com.simplify.dto.auth.ResetPasswordRequest;
import com.simplify.entity.PasswordResetToken;
import com.simplify.entity.User;
import com.simplify.repository.PasswordResetTokenRepository;
import com.simplify.repository.UserRepository;
import com.simplify.service.security.PasswordPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

@Service
public class PasswordResetService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetProperties passwordResetProperties;
    private final PasswordResetNotificationService notificationService;

    public PasswordResetService(
            UserRepository userRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordEncoder passwordEncoder,
            PasswordResetProperties passwordResetProperties,
            PasswordResetNotificationService notificationService) {
        this.userRepository = userRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordResetProperties = passwordResetProperties;
        this.notificationService = notificationService;
    }

    /**
     * Initiates password reset. Always returns the same generic outcome to avoid email enumeration.
     */
    @Transactional
    public ForgotPasswordResponse forgotPassword(ForgotPasswordRequest request) {
        String email = normalizeEmail(request.getEmail());
        Optional<User> userOptional = userRepository.findByEmailIgnoreCase(email);
        if (userOptional.isEmpty() || Boolean.FALSE.equals(userOptional.get().getIsActive())) {
            return new ForgotPasswordResponse();
        }

        User user = userOptional.get();
        passwordResetTokenRepository.deleteByUserId(user.getUserId());

        String rawToken = generateRawToken();
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUser(user);
        resetToken.setTokenHash(hashToken(rawToken));
        resetToken.setExpiresAt(Instant.now().plusMillis(passwordResetProperties.getExpirationMs()));
        passwordResetTokenRepository.save(resetToken);

        String resetLink = buildResetLink(rawToken);
        notificationService.sendPasswordResetEmail(
                user.getEmail(),
                user.getDisplayName(),
                resetLink,
                rawToken);

        if (passwordResetProperties.isExposeTokenInResponse()) {
            return new ForgotPasswordResponse(resetLink);
        }
        return new ForgotPasswordResponse();
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        PasswordPolicy.validate(request.getNewPassword()).ifPresent(message -> {
            throw new IllegalArgumentException(message);
        });
        String tokenHash = hashToken(request.getToken().trim());
        PasswordResetToken resetToken = passwordResetTokenRepository
                .findValidByTokenHash(tokenHash, Instant.now())
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired reset token"));

        User user = resetToken.getUser();
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        resetToken.setUsedAt(Instant.now());
        userRepository.save(user);
        passwordResetTokenRepository.save(resetToken);
    }

    private String buildResetLink(String rawToken) {
        String base = passwordResetProperties.getResetUrlBase().trim();
        if (base.contains("?")) {
            return base + "&token=" + rawToken;
        }
        return base + "?token=" + rawToken;
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }

    private static String generateRawToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
