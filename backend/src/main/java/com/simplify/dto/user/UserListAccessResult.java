package com.simplify.dto.user;

public class UserListAccessResult {

    private final boolean allowed;
    private final int statusCode;
    private final String message;
    private final UserListFilter filter;

    private UserListAccessResult(boolean allowed, int statusCode, String message, UserListFilter filter) {
        this.allowed = allowed;
        this.statusCode = statusCode;
        this.message = message;
        this.filter = filter;
    }

    public static UserListAccessResult allowed(UserListFilter filter) {
        return new UserListAccessResult(true, 200, null, filter);
    }

    public static UserListAccessResult denied(int statusCode, String message) {
        return new UserListAccessResult(false, statusCode, message, null);
    }

    public boolean isAllowed() {
        return allowed;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getMessage() {
        return message;
    }

    public UserListFilter getFilter() {
        return filter;
    }
}
