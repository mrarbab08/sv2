package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.observation.*;
import com.simplify.service.observation.ObservationAnalyticsService;
import com.simplify.service.observation.ObservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/observations")
@Tag(name = "Classroom Observations", description = "Observation instruments, observations, ratings and analytics")
public class ObservationController {

    private final ObservationService observationService;
    private final ObservationAnalyticsService analyticsService;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public ObservationController(ObservationService observationService,
                                 ObservationAnalyticsService analyticsService,
                                 com.simplify.service.security.AccessScopeService accessScope) {
        this.observationService = observationService;
        this.analyticsService = analyticsService;
        this.accessScope = accessScope;
    }

    // ------------------------------------------------------------------ templates

    @Operation(summary = "List observation instruments with sections, questions and rubric levels")
    @GetMapping("/templates")
    public ResponseEntity<ApiResponse<List<ObservationTemplateDto>>> templates() {
        return ResponseEntity.ok(ApiResponse.success(observationService.listTemplates()));
    }

    @Operation(summary = "Get one observation instrument")
    @GetMapping("/templates/{id}")
    public ResponseEntity<ApiResponse<ObservationTemplateDto>> template(@PathVariable Integer id) {
        return observationService.getTemplate(id)
                .map(t -> ResponseEntity.ok(ApiResponse.success(t)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "Template not found: " + id)));
    }

    // ------------------------------------------------------------------ teacher directory

    @Operation(summary = "Teachers with campus, subject and observation activity")
    @GetMapping("/teachers")
    public ResponseEntity<ApiResponse<List<ObservationTeacherDto>>> teachers(
            @RequestParam Integer districtId) {
        accessScope.requireNotTeacher();
        districtId = accessScope.scopeDistrict(districtId);
        List<ObservationTeacherDto> teachers = observationService.listTeachers(districtId);
        Integer principalCampusId = accessScope.principalCampusIdOrNull();
        if (principalCampusId != null) {
            teachers = teachers.stream()
                    .filter(t -> principalCampusId.equals(t.campusId()))
                    .toList();
        }
        return ResponseEntity.ok(ApiResponse.success(teachers));
    }

    // ------------------------------------------------------------------ observations

    @Operation(summary = "List observations (draft and submitted) for a district/year/quarter")
    @GetMapping
    public ResponseEntity<ApiResponse<List<ObservationDto>>> list(
            @RequestParam Integer districtId,
            @RequestParam Integer academicYearId,
            @RequestParam String quarterCode,
            @RequestParam(required = false) Integer campusId,
            @RequestParam(required = false) Integer teacherId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        districtId = accessScope.scopeDistrict(districtId);
        campusId = accessScope.scopeCampus(campusId);
        if (accessScope.current().isTeacher()) teacherId = accessScope.current().teacherId();
        return ResponseEntity.ok(ApiResponse.success(observationService.list(
                districtId, academicYearId, quarterCode, campusId, teacherId, status, from, to)));
    }

    @Operation(summary = "Get one observation with ratings")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ObservationDto>> get(@PathVariable Integer id) {
        accessScope.requireNotTeacher();
        return observationService.get(id)
                .map(o -> {
                    accessScope.scopeDistrict(o.districtId());
                    accessScope.scopeCampus(o.campusId());
                    return ResponseEntity.ok(ApiResponse.success(o));
                })
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "Observation not found: " + id)));
    }

    @Operation(summary = "Create an observation (Draft or Submitted)")
    @PostMapping
    public ResponseEntity<ApiResponse<ObservationDto>> create(@RequestBody ObservationRequest request) {
        accessScope.requireNotTeacher();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        request.setCampusId(accessScope.scopeCampus(request.getCampusId()));
        try {
            ObservationDto created = observationService.create(request);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(ApiResponse.success(201, "Observation created", created));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, e.getMessage()));
        }
    }

    @Operation(summary = "Update an observation (save draft or submit)")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ObservationDto>> update(@PathVariable Integer id,
                                                              @RequestBody ObservationRequest request) {
        accessScope.requireNotTeacher();
        observationService.get(id).ifPresent(o -> {
            accessScope.scopeDistrict(o.districtId());
            accessScope.scopeCampus(o.campusId());
        });
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        request.setCampusId(accessScope.scopeCampus(request.getCampusId()));
        try {
            return ResponseEntity.ok(ApiResponse.success("Observation updated", observationService.update(id, request)));
        } catch (IllegalArgumentException e) {
            HttpStatus status = e.getMessage() != null && e.getMessage().startsWith("Observation not found")
                    ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(status).body(ApiResponse.error(status.value(), e.getMessage()));
        }
    }

    @Operation(summary = "Delete an observation and its ratings")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        observationService.get(id).ifPresent(o -> {
            accessScope.scopeDistrict(o.districtId());
            accessScope.scopeCampus(o.campusId());
        });
        try {
            observationService.delete(id);
            return ResponseEntity.ok(ApiResponse.success("Observation deleted", null));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, e.getMessage()));
        }
    }

    // ------------------------------------------------------------------ analytics

    @Operation(summary = "District or campus observation dashboard")
    @GetMapping("/analytics/summary")
    public ResponseEntity<ApiResponse<ObservationAnalyticsDto>> summary(
            @RequestParam Integer districtId,
            @RequestParam Integer academicYearId,
            @RequestParam String quarterCode,
            @RequestParam(required = false) Integer campusId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        accessScope.requireNotTeacher();
        districtId = accessScope.scopeDistrict(districtId);
        campusId = accessScope.scopeCampus(campusId);
        return ResponseEntity.ok(ApiResponse.success(
                analyticsService.summary(districtId, academicYearId, quarterCode, campusId, from, to)));
    }

    @Operation(summary = "Teacher observation profile with history, trend and growth")
    @GetMapping("/analytics/teacher/{teacherId}")
    public ResponseEntity<ApiResponse<TeacherObservationAnalyticsDto>> teacherAnalytics(
            @PathVariable Integer teacherId,
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false) Integer academicYearId,
            @RequestParam(required = false) String quarterCode) {
        districtId = accessScope.scopeDistrict(districtId);
        accessScope.requireTeacherSelf(teacherId);
        Integer principalCampusId = accessScope.principalCampusIdOrNull();
        if (principalCampusId != null) {
            boolean atPrincipalCampus = observationService.listTeachers(districtId).stream()
                    .anyMatch(t -> teacherId.equals(t.teacherId())
                            && principalCampusId.equals(t.campusId()));
            if (!atPrincipalCampus) {
                throw new org.springframework.security.access.AccessDeniedException(
                        "You can only access teachers at your own campus.");
            }
        }
        return ResponseEntity.ok(ApiResponse.success(
                analyticsService.teacher(teacherId, districtId, academicYearId, quarterCode)));
    }
}
