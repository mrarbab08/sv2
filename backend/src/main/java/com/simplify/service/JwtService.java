package com.simplify.service;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import com.simplify.config.JwtProperties;
import com.simplify.dto.auth.AuthRoleItemDto;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService {

    private final SecretKey secretKey;
    private final long expirationMs;

    public JwtService(JwtProperties jwtProperties) {
        this.secretKey = Keys.hmacShaKeyFor(jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8));
        this.expirationMs = jwtProperties.getExpirationMs();
    }

    public String generateToken(Integer userId, String email, AuthRoleItemDto activeRole) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);
        JwtBuilder builder = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("email", email)
                .claim("userRoleAssignmentId", activeRole.getUserRoleAssignmentId())
                .claim("roleId", activeRole.getRoleId())
                .claim("role", activeRole.getRoleName())
                .claim("stateId", activeRole.getStateId())
                .issuedAt(now)
                .expiration(expiry);
        if (activeRole.getDistrictId() != null) {
            builder.claim("districtId", activeRole.getDistrictId());
        }
        if (activeRole.getCampusId() != null) {
            builder.claim("campusId", activeRole.getCampusId());
        }
        if (activeRole.getTeacherId() != null) {
            builder.claim("teacherId", activeRole.getTeacherId());
        }
        return builder.signWith(secretKey).compact();
    }

    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
