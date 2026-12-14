package com.simplify.dto.auth;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.ArrayList;
import java.util.List;

/**
 * Response for login and register (user info, all role assignments, active role, JWT token).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AuthResponse {

    private Integer userId;
    private String email;
    private String displayName;
    private String firstName;
    private String lastName;
    private String token;
    private AuthRoleItemDto activeRole;
    private List<AuthRoleItemDto> roles = new ArrayList<>();

    public Integer getUserId() {
        return userId;
    }

    public void setUserId(Integer userId) {
        this.userId = userId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public AuthRoleItemDto getActiveRole() {
        return activeRole;
    }

    public void setActiveRole(AuthRoleItemDto activeRole) {
        this.activeRole = activeRole;
    }

    public List<AuthRoleItemDto> getRoles() {
        return roles;
    }

    public void setRoles(List<AuthRoleItemDto> roles) {
        this.roles = roles;
    }
}
