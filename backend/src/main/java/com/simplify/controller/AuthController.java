package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.auth.AuthResponse;
import com.simplify.dto.auth.ForgotPasswordRequest;
import com.simplify.dto.auth.ForgotPasswordResponse;
import com.simplify.dto.auth.LoginRequest;
import com.simplify.dto.auth.RegisterRequest;
import com.simplify.dto.auth.ResetPasswordRequest;
import com.simplify.dto.auth.SwitchRoleRequest;
import com.simplify.service.AuthService;
import com.simplify.service.PasswordResetService;
import com.simplify.service.security.AccessScopeService;
import com.simplify.service.security.AuthRateLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST API for user authentication: login and register as SuperAdmin.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Login, register, password reset, and switch active role")
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;
    private final AccessScopeService accessScope;
    private final AuthRateLimiter rateLimiter;

    public AuthController(AuthService authService, PasswordResetService passwordResetService,
                          AccessScopeService accessScope, AuthRateLimiter rateLimiter) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
        this.accessScope = accessScope;
        this.rateLimiter = rateLimiter;
    }

    @Operation(
            summary = "Login",
            description = """
                    Authenticate by email and password.
                    Returns user info, all active role assignments in roles[],
                    activeRole (lowest UserRoleAssignmentId, used for the JWT), and token.
                    """)
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request,
                                                           HttpServletRequest httpRequest) {
        String clientIp = clientIp(httpRequest);
        String account = request.getEmail();
        rateLimiter.checkAllowed("login", clientIp, account);
        AuthResponse response;
        try {
            response = authService.login(request);
        } catch (IllegalArgumentException ex) {
            rateLimiter.recordFailure("login", clientIp, account);
            throw ex;
        }
        rateLimiter.recordSuccess("login", account);
        return ResponseEntity.ok(ApiResponse.success("Login successful", response));
    }

    @Operation(
            summary = "Switch active role",
            description = """
                    Authenticated users switch to another active role assignment they own.
                    Returns the same shape as login: new token, updated activeRole, and full roles[].
                    The client must replace the stored JWT with the new token.
                    """)
    @PostMapping("/switch-role")
    public ResponseEntity<ApiResponse<AuthResponse>> switchRole(@Valid @RequestBody SwitchRoleRequest request) {
        AuthResponse response = authService.switchRole(request);
        return ResponseEntity.ok(ApiResponse.success("Active role switched", response));
    }

    @Operation(summary = "Register SuperAdmin", description = "Create a new user with SuperAdmin role. Returns user info and JWT token.")
    @PostMapping("/register/super-admin")
    public ResponseEntity<ApiResponse<AuthResponse>> registerSuperAdmin(@Valid @RequestBody RegisterRequest request) {
        accessScope.requireSuperAdmin();
        AuthResponse response = authService.registerSuperAdmin(request);
        return ResponseEntity.status(201).body(ApiResponse.success(201, "SuperAdmin registered successfully", response));
    }

    @Operation(
            summary = "Forgot password",
            description = """
                    Request a password reset for the given email.
                    When the account exists and is active, sends an HTML email from support@s-implify.tech
                    with a reset button, link, and token. Always returns the same success message
                    whether or not the email exists (prevents enumeration).
                    Set app.password-reset.expose-token-in-response=true to include devResetLink in local/dev.
                    """)
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<ForgotPasswordResponse>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest) {
        String clientIp = clientIp(httpRequest);
        String account = request.getEmail();
        rateLimiter.checkAllowed("forgot", clientIp, account);
        // Count every request (sent or not) so the endpoint cannot be used to spray emails
        // or probe accounts. The response stays generic either way.
        rateLimiter.recordFailure("forgot", clientIp, account);
        ForgotPasswordResponse response = passwordResetService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.success(
                "If an account exists for that email, a password reset link has been sent.",
                response));
    }

    /** Client address as seen by the server. Forwarded headers are not trusted by default. */
    private static String clientIp(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        return remote == null || remote.isBlank() ? "unknown" : remote;
    }

    @Operation(
            summary = "Reset password",
            description = "Set a new password using the token from the forgot-password email/link.")
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success("Password reset successful", null));
    }
}
