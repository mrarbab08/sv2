package com.simplify.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    /**
     * Secret key for signing JWTs (min 256 bits for HS256). Use env JWT_SECRET in production.
     */
    private String secret = "${JWT_SECRET}";

    /**
     * Token expiration in milliseconds. Default 24 hours.
     */
    private long expirationMs = 86400000;

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public long getExpirationMs() {
        return expirationMs;
    }

    public void setExpirationMs(long expirationMs) {
        this.expirationMs = expirationMs;
    }
}
