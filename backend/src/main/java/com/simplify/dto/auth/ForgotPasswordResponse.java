package com.simplify.dto.auth;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class ForgotPasswordResponse {

    /**
     * Present only when app.password-reset.expose-token-in-response=true (dev/local).
     */
    private String devResetLink;

    public ForgotPasswordResponse() {
    }

    public ForgotPasswordResponse(String devResetLink) {
        this.devResetLink = devResetLink;
    }

    public String getDevResetLink() {
        return devResetLink;
    }

    public void setDevResetLink(String devResetLink) {
        this.devResetLink = devResetLink;
    }
}
