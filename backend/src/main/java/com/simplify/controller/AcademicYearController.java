package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.entity.AcademicYear;
import com.simplify.repository.AcademicYearRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/academic-years")
@Tag(name = "Academic Years", description = "Academic year definitions (e.g. 2024-2025)")
public class AcademicYearController {

    private final AcademicYearRepository academicYearRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public AcademicYearController(AcademicYearRepository academicYearRepository,
                                  com.simplify.service.security.AccessScopeService accessScope) {
        this.academicYearRepository = academicYearRepository;
        this.accessScope = accessScope;
    }

    @Operation(summary = "List academic years", description = "Get all academic years, optionally active only, ordered by start date descending.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<AcademicYear>>> list(
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {
        List<AcademicYear> list = activeOnly
                ? academicYearRepository.findByIsActiveTrueOrderByStartDateDesc()
                : academicYearRepository.findAllByOrderByStartDateDesc();
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get academic year by ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AcademicYear>> getById(@PathVariable Integer id) {
        return academicYearRepository.findById(id)
                .map(ay -> ResponseEntity.ok(ApiResponse.success(ay)))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "Academic year not found")));
    }

    @Operation(summary = "Create academic year")
    @PostMapping
    public ResponseEntity<ApiResponse<AcademicYear>> create(@Valid @RequestBody AcademicYearRequest request) {
        accessScope.requireSuperAdmin();
        if (academicYearRepository.existsByYearLabel(request.getYearLabel())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "Year label already exists: " + request.getYearLabel()));
        }
        if (request.getEndDate() != null && request.getStartDate() != null && !request.getEndDate().isAfter(request.getStartDate())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "EndDate must be after StartDate"));
        }
        AcademicYear academicYear = mapToEntity(new AcademicYear(), request);
        academicYear = academicYearRepository.save(academicYear);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(201, "Academic year created", academicYear));
    }

    @Operation(summary = "Update academic year")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<AcademicYear>> update(@PathVariable Integer id, @Valid @RequestBody AcademicYearRequest request) {
        accessScope.requireSuperAdmin();
        return academicYearRepository.findById(id)
                .map(existing -> {
                    AcademicYear updated = mapToEntity(existing, request);
                    updated = academicYearRepository.save(updated);
                    return ResponseEntity.ok(ApiResponse.success("Academic year updated", updated));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "Academic year not found")));
    }

    private static AcademicYear mapToEntity(AcademicYear entity, AcademicYearRequest request) {
        entity.setYearLabel(request.getYearLabel());
        entity.setStartDate(request.getStartDate());
        entity.setEndDate(request.getEndDate());
        if (request.getIsActive() != null) entity.setIsActive(request.getIsActive());
        if (request.getCreatedBy() != null && !request.getCreatedBy().isBlank())
            entity.setCreatedBy(trimMax(request.getCreatedBy(), 50));
        if (request.getUpdatedBy() != null && !request.getUpdatedBy().isBlank())
            entity.setUpdatedBy(trimMax(request.getUpdatedBy(), 50));
        return entity;
    }

    private static String trimMax(String value, int max) {
        String t = value.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    public static class AcademicYearRequest {
        @NotBlank
        private String yearLabel;
        @NotNull
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        private LocalDate startDate;
        @NotNull
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        private LocalDate endDate;
        private Boolean isActive = true;
        /** Optional. Who created this record (e.g. display name or email). Max 50 chars. */
        private String createdBy;
        /** Optional. Who last updated this record. Max 50 chars. */
        private String updatedBy;

        public String getYearLabel() { return yearLabel; }
        public void setYearLabel(String yearLabel) { this.yearLabel = yearLabel; }
        public LocalDate getStartDate() { return startDate; }
        public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
        public LocalDate getEndDate() { return endDate; }
        public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
        public Boolean getIsActive() { return isActive; }
        public void setIsActive(Boolean isActive) { this.isActive = isActive; }
        public String getCreatedBy() { return createdBy; }
        public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
        public String getUpdatedBy() { return updatedBy; }
        public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    }
}
