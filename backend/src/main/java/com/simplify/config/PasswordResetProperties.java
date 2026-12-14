package com.simplify.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.password-reset")
public class PasswordResetProperties {

    /**
     * Token lifetime in milliseconds. Default 1 hour.
     */
    private long expirationMs = 3600000;

    /**
     * Frontend reset page base URL. Token is appended as ?token=...
     */
    private String resetUrlBase = "http://localhost:4200/auth/change-password";

    /**
     * When true, API response includes devResetLink (local/dev only).
     */
    private boolean exposeTokenInResponse = false;

    /** Display name on the From header (e.g. S-IMPLIFY). */
    private String fromName = "S-IMPLIFY";

    /** From address; defaults to the SMTP username. */
    private String fromEmail = "support@s-implify.tech";

    public long getExpirationMs() {
        return expirationMs;
    }

    public void setExpirationMs(long expirationMs) {
        this.expirationMs = expirationMs;
    }

    public String getResetUrlBase() {
        return resetUrlBase;
    }

    public void setResetUrlBase(String resetUrlBase) {
        this.resetUrlBase = resetUrlBase;
    }

    public boolean isExposeTokenInResponse() {
        return exposeTokenInResponse;
    }

    public void setExposeTokenInResponse(boolean exposeTokenInResponse) {
        this.exposeTokenInResponse = exposeTokenInResponse;
    }

    public String getFromName() {
        return fromName;
    }

    public void setFromName(String fromName) {
        this.fromName = fromName;
    }

    public String getFromEmail() {
        return fromEmail;
    }

    public void setFromEmail(String fromEmail) {
        this.fromEmail = fromEmail;
    }
}
