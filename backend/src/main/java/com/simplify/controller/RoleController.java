package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.entity.Role;
import com.simplify.service.user.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/roles")
@Tag(name = "Roles", description = "Application roles from dbo.Roles (SuperAdmin, DistrictAdmin, Principal, Teacher)")
public class RoleController {

    private final UserService userService;

    public RoleController(UserService userService) {
        this.userService = userService;
    }

    @Operation(
            summary = "List roles",
            description = """
                    Returns dbo.Roles rows the logged-in user may assign when creating or updating users,
                    ordered by role name. Filtering uses the active role in the JWT (after switch-role),
                    not every role assignment on the account. SuperAdmin sees all roles; DistrictAdmin and
                    Principal see Principal and Teacher; DistrictAdmin sees DistrictAdmin, Principal,
                    and Teacher; Teacher sees an empty list.
                    Use activeOnly=true to return only roles where IsActive = 1.
                    Use all=true (SuperAdmin only) to bypass assignability filtering and return every role.
                    """)
    @GetMapping
    public ResponseEntity<ApiResponse<List<Role>>> list(
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly,
            @RequestParam(required = false, defaultValue = "false") boolean all) {
        if (all) {
            if (userService.resolveAssignableRoleNames() != null) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(ApiResponse.error(403, "Not authorized to list all roles"));
            }
            List<Role> everyRole = userService.listAllRoles(activeOnly);
            return ResponseEntity.ok(ApiResponse.success(everyRole));
        }
        List<Role> list = userService.listRolesForCurrentUser(activeOnly);
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get role by ID", description = "Returns the role only if the logged-in user may assign it.")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Role>> getById(@PathVariable Integer id) {
        return userService.getRoleByIdForCurrentUser(id)
                .map(role -> ResponseEntity.ok(ApiResponse.success(role)))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "Role not found")));
    }
}
