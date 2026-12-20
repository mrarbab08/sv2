package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.service.classroom.ClassroomObservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Endpoints used by the embedded Classroom Observation page. They return exactly the
 * shape that page expects, scoped to the signed-in user's active role and the academic
 * year selected in the portal header. Every endpoint requires that year; there is no
 * silent fallback to another year.
 */
@RestController
@RequestMapping("/api/classroom-observation")
@Tag(name = "Classroom Observation (V5 page)", description = "Bootstrap, observations, tools, settings and teacher roster")
public class ClassroomObservationController {

    private final ClassroomObservationService service;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public ClassroomObservationController(ClassroomObservationService service,
                                          com.simplify.service.security.AccessScopeService accessScope) {
        this.service = service;
        this.accessScope = accessScope;
    }

    @Operation(summary = "Everything the Classroom Observation page needs for this viewer and year")
    @GetMapping("/bootstrap")
    public ResponseEntity<ApiResponse<Map<String, Object>>> bootstrap(
            @RequestParam(required = false) Integer academicYearId) {
        return ResponseEntity.ok(ApiResponse.success(service.bootstrap(academicYearId)));
    }

    @Operation(summary = "Create or update a draft/submitted observation in the selected year")
    @PostMapping("/observations")
    public ResponseEntity<ApiResponse<Map<String, Object>>> saveObservation(
            @RequestParam(required = false) Integer academicYearId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.success(service.saveObservation(academicYearId, body)));
    }

    @Operation(summary = "Save unpublished changes to an observation tool")
    @PostMapping("/templates/{templateId}/draft")
    public ResponseEntity<ApiResponse<Map<String, Object>>> saveDraft(
            @PathVariable String templateId,
            @RequestParam(required = false) Integer academicYearId,
            @RequestBody Map<String, Object> body) {
        accessScope.requireSuperAdmin();
        return ResponseEntity.ok(ApiResponse.success(
                service.saveTemplateDraft(academicYearId, templateId, body)));
    }

    @Operation(summary = "Publish an observation tool as a new version")
    @PostMapping("/templates/{templateId}/publish")
    public ResponseEntity<ApiResponse<Map<String, Object>>> publish(
            @PathVariable String templateId,
            @RequestParam(required = false) Integer academicYearId,
            @RequestBody Map<String, Object> body) {
        accessScope.requireSuperAdmin();
        return ResponseEntity.ok(ApiResponse.success(
                service.publishTemplate(academicYearId, templateId, body)));
    }

    @Operation(summary = "Create a new observation tool")
    @PostMapping("/templates")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createTemplate(
            @RequestParam(required = false) Integer academicYearId,
            @RequestBody Map<String, Object> body) {
        accessScope.requireSuperAdmin();
        return ResponseEntity.ok(ApiResponse.success(service.createTemplate(academicYearId, body)));
    }

    @Operation(summary = "Activate, deactivate or archive an observation tool")
    @PutMapping("/templates/{templateId}/status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> templateStatus(
            @PathVariable String templateId,
            @RequestParam(required = false) Integer academicYearId,
            @RequestBody Map<String, Object> body) {
        accessScope.requireSuperAdmin();
        return ResponseEntity.ok(ApiResponse.success(
                service.updateTemplateStatus(academicYearId, templateId, body)));
    }

    @Operation(summary = "Discard unpublished changes to an observation tool")
    @PostMapping("/templates/{templateId}/discard")
    public ResponseEntity<ApiResponse<Map<String, Object>>> discardDraft(
            @PathVariable String templateId,
            @RequestParam(required = false) Integer academicYearId) {
        accessScope.requireSuperAdmin();
        return ResponseEntity.ok(ApiResponse.success(
                service.discardTemplateDraft(academicYearId, templateId)));
    }

    @Operation(summary = "Save district Classroom Observation settings")
    @PutMapping("/settings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> saveSettings(
            @RequestParam(required = false) Integer academicYearId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.success(service.saveSettings(academicYearId, body)));
    }

    @Operation(summary = "Add or update one teacher in the selected year")
    @PostMapping("/teachers")
    public ResponseEntity<ApiResponse<Map<String, Object>>> saveTeacher(
            @RequestParam(required = false) Integer academicYearId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.success(service.saveTeacher(academicYearId, body)));
    }

    @Operation(summary = "Activate or deactivate one teacher in the selected year")
    @PutMapping("/teachers/{teacherId}/status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> teacherStatus(
            @PathVariable Integer teacherId,
            @RequestParam(required = false) Integer academicYearId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.success(
                service.setTeacherStatus(academicYearId, teacherId, body)));
    }

    @Operation(summary = "Apply a checked teacher roster upload in the selected year")
    @PostMapping("/teachers/upload")
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadTeachers(
            @RequestParam(required = false) Integer academicYearId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.success(service.uploadTeachers(academicYearId, body)));
    }
}
