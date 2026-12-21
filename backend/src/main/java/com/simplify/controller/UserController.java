package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.user.UserItemDto;
import com.simplify.dto.user.UserRequest;
import com.simplify.service.user.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/users")
@Tag(name = "Users", description = "User management (dbo.Users and dbo.UserRoleAssignments)")
public class UserController {

    private final UserService userService;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public UserController(UserService userService,
                          com.simplify.service.security.AccessScopeService accessScope) {
        this.userService = userService;
        this.accessScope = accessScope;
    }

    @Operation(
            summary = "List users",
            description = """
                    Role-based, district-scoped user list.
                    Optional userRoleAssignmentId and roleId (both required together) select the active role context;
                    when omitted, the JWT active role (after switch-role) is used.
                    Returns the current user plus subordinate roles only:
                    DistrictAdmin → Principals and Teachers in the district; Principal → Teachers at JWT/assignment campus;
                    Teacher → only the current user; SuperAdmin → all users (optional districtId filter).
                    Passwords are never included in the response.
                    """
    )
     @GetMapping
    public ResponseEntity<ApiResponse<List<UserItemDto>>> list(
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly,
            @RequestParam(required = false) Integer userRoleAssignmentId,
            @RequestParam(required = false) Integer roleId) {
        accessScope.requireFeature(com.simplify.service.security.AccessScopeService.Feature.USERS);
        var access = userService.resolveListAccess(districtId, userRoleAssignmentId, roleId);
        if (!access.isAllowed()) {
            return ResponseEntity.status(access.getStatusCode())
                    .body(ApiResponse.error(access.getStatusCode(), access.getMessage()));
        }
        List<UserItemDto> data = userService.listUsers(activeOnly, access.getFilter());
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(summary = "Get user by ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<UserItemDto>> getById(@PathVariable Integer id) {
        accessScope.requireFeature(com.simplify.service.security.AccessScopeService.Feature.USERS);
        Optional<UserItemDto> user = userService.getUserById(id);
        if (user.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(404, "User not found"));
        }
        return ResponseEntity.ok(ApiResponse.success(user.get()));
    }

    @Operation(
            summary = "Create user",
            description = """
                    Creates dbo.Users row and one or more dbo.UserRoleAssignments rows.
                    Users: email, password, optional displayName, firstName, lastName.
                    Role assignments: roleId, stateId (required unless districtId is provided),
                    plus scope ids per role (SuperAdmin: stateId only; DistrictAdmin: districtId;
                    Principal: districtId + campusId; Teacher: teacherId + stateId when no districtId).
                    """
    )
    @PostMapping
    public ResponseEntity<ApiResponse<UserItemDto>> create(@Valid @RequestBody UserRequest request) {
        accessScope.requireFeature(com.simplify.service.security.AccessScopeService.Feature.USERS);
        Optional<String> validationError = userService.validateCreateRequest(request);
        if (validationError.isPresent()) {
            HttpStatus status = validationError.get().startsWith("Email already registered")
                    ? HttpStatus.CONFLICT
                    : HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(status).body(ApiResponse.error(status.value(), validationError.get()));
        }
        UserItemDto created = userService.createUser(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(201, "User created", created));
    }

    @Operation(
            summary = "Update user",
            description = """
                    Updates user fields and replaces all role assignments with the request list.
                    Omit password or send blank to keep the existing password.
                    """
    )
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<UserItemDto>> update(
            @PathVariable Integer id,
            @Valid @RequestBody UserRequest request) {
        accessScope.requireFeature(com.simplify.service.security.AccessScopeService.Feature.USERS);
        Optional<String> validationError = userService.validateUpdateRequest(id, request);
        if (validationError.isPresent()) {
            HttpStatus status = switch (validationError.get()) {
                case String msg when msg.startsWith("User not found") -> HttpStatus.NOT_FOUND;
                case String msg when msg.startsWith("Email already registered") -> HttpStatus.CONFLICT;
                default -> HttpStatus.BAD_REQUEST;
            };
            return ResponseEntity.status(status).body(ApiResponse.error(status.value(), validationError.get()));
        }
        return userService.updateUser(id, request)
                .map(updated -> ResponseEntity.ok(ApiResponse.success("User updated", updated)))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "User not found")));
    }

    @Operation(
            summary = "Delete user",
            description = """
                    Deletes the dbo.Users row by userId and all dbo.UserRoleAssignments for that user
                    (multiple roles are removed in one call). To remove only one role, use PUT /api/users/{id}
                    with an updated roleAssignments list instead of DELETE.
                    Authorization follows the active JWT role, same as GET /api/users.
                    You cannot delete your own account.
                    """)
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Integer id) {
        accessScope.requireFeature(com.simplify.service.security.AccessScopeService.Feature.USERS);
        Optional<String> accessError = userService.validateDeleteAccess(id);
        if (accessError.isPresent()) {
            String message = accessError.get();
            if (message.startsWith("User not found")) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, message));
            }
            if (message.startsWith("Cannot delete") || message.startsWith("Not authorized")) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(ApiResponse.error(403, message));
            }
            return ResponseEntity.badRequest().body(ApiResponse.error(400, message));
        }
        if (!userService.deleteUser(id)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(404, "User not found"));
        }
        return ResponseEntity.ok(ApiResponse.success("User deleted", null));
    }
}
