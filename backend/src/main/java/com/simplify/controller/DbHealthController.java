package com.simplify.controller;

import java.util.HashMap;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.simplify.dto.ApiResponse;

@RestController
@RequestMapping("/api")
public class DbHealthController {

    private final JdbcTemplate jdbcTemplate;

    public DbHealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/health/db")
    public ResponseEntity<ApiResponse<Map<String, Object>>> dbHealth() {
        Map<String, Object> data = new HashMap<>();
        long start = System.currentTimeMillis();

        try {
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            long elapsed = System.currentTimeMillis() - start;

            data.put("status", "UP");
            data.put("database", "SQL Server");
            data.put("responseTimeMs", elapsed);
            data.put("check", result != null ? "OK" : "UNKNOWN");

            return ResponseEntity.ok(
                ApiResponse.success("Database connection is healthy", data));
        } catch (DataAccessException e) {
            long elapsed = System.currentTimeMillis() - start;
            data.put("status", "DOWN");
            data.put("database", "SQL Server");
            data.put("responseTimeMs", elapsed);
            data.put("error", e.getMessage());
            data.put("hint", "Check: 1) SQL Server running 2) Host/port (default 1433) 3) DB exists 4) Username/password in application.properties");

            return ResponseEntity.status(503).body(
                ApiResponse.error(503, "Database connection failed", data));
        }
    }
}
