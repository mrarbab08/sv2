package com.simplify.controller;

import java.util.HashMap;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.simplify.dto.ApiResponse;

@RestController
@RequestMapping("/api")
public class ServerHealthController {

    @GetMapping("/hello")
    public ApiResponse<Map<String, String>> hello() {
        Map<String, String> data = new HashMap<>();
        data.put("greeting", "Hello from Spring Boot!");
        data.put("timestamp", String.valueOf(System.currentTimeMillis()));
        return ApiResponse.success("Hello endpoint accessed successfully", data);
    }

    @GetMapping("/health")
    public ApiResponse<Map<String, String>> health() {
        Map<String, String> data = new HashMap<>();
        data.put("status", "UP");
        data.put("service", "s-implify-server-phase2");
        return ApiResponse.success("Service is healthy", data);
    }
}
