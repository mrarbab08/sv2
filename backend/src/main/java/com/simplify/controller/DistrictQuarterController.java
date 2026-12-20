package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.entity.DistrictQuarter;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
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
import java.util.Optional;

@RestController
@RequestMapping("/api/district-quarters")
@Tag(name = "District Quarters", description = "Quarter definitions per district and academic year (BOY, PA1, MOY, EOY, etc.)")
public class DistrictQuarterController {

    private final DistrictQuarterRepository districtQuarterRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public DistrictQuarterController(
            DistrictQuarterRepository districtQuarterRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            com.simplify.service.security.AccessScopeService accessScope) {
        this.districtQuarterRepository = districtQuarterRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.accessScope = accessScope;
    }

    @Operation(
            summary = "List district quarters",
            description = "Filter by districtId and/or academicYearId, optionally active only.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<DistrictQuarter>>> list(
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false) Integer academicYearId,
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {
        districtId = accessScope.scopeDistrict(districtId);
        List<DistrictQuarter> list;
        if (districtId != null && academicYearId != null) {
            list = activeOnly
                    ? districtQuarterRepository
                            .findByDistrictIdAndAcademicYearIdAndIsActiveTrueOrderBySortOrderAscQuarterCodeAsc(
                                    districtId, academicYearId)
                    : districtQuarterRepository.findByDistrictIdAndAcademicYearIdOrderBySortOrderAscQuarterCodeAsc(
                            districtId, academicYearId);
        } else if (districtId != null) {
            list = activeOnly
                    ? districtQuarterRepository
                            .findByDistrictIdAndIsActiveTrueOrderByAcademicYearIdAscSortOrderAscQuarterCodeAsc(
                                    districtId)
                    : districtQuarterRepository.findByDistrictIdOrderByAcademicYearIdAscSortOrderAscQuarterCodeAsc(
                            districtId);
        } else if (academicYearId != null) {
            list = activeOnly
                    ? districtQuarterRepository
                            .findByAcademicYearIdAndIsActiveTrueOrderByDistrictIdAscSortOrderAscQuarterCodeAsc(
                                    academicYearId)
                    : districtQuarterRepository.findByAcademicYearIdOrderByDistrictIdAscSortOrderAscQuarterCodeAsc(
                            academicYearId);
        } else {
            list = districtQuarterRepository.findAllByOrderByDistrictIdAscAcademicYearIdAscSortOrderAscQuarterCodeAsc();
        }
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get district quarter by ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<DistrictQuarter>> getById(@PathVariable Integer id) {
        return districtQuarterRepository.findById(id)
                .map(q -> {
                    accessScope.scopeDistrict(q.getDistrictId());
                    return ResponseEntity.ok(ApiResponse.success(q));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "District quarter not found")));
    }

    @Operation(summary = "Create district quarter")
    @PostMapping
    public ResponseEntity<ApiResponse<DistrictQuarter>> create(@Valid @RequestBody DistrictQuarterRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        Optional<String> validationError = validateRequest(request, null);
        if (validationError.isPresent()) {
            HttpStatus status = validationError.get().contains("already exists")
                    ? HttpStatus.CONFLICT
                    : HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(status).body(ApiResponse.error(status.value(), validationError.get()));
        }
        if (request.getEndDate() != null && request.getStartDate() != null && request.getEndDate().isBefore(request.getStartDate())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "EndDate must be >= StartDate"));
        }
        DistrictQuarter quarter = mapToEntity(new DistrictQuarter(), request);
        quarter = districtQuarterRepository.save(quarter);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(201, "District quarter created", quarter));
    }

    @Operation(summary = "Update district quarter")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<DistrictQuarter>> update(
            @PathVariable Integer id,
            @Valid @RequestBody DistrictQuarterRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        districtQuarterRepository.findById(id).ifPresent(q -> accessScope.scopeDistrict(q.getDistrictId()));
        Optional<String> validationError = validateRequest(request, id);
        if (validationError.isPresent()) {
            HttpStatus status = validationError.get().contains("already exists")
                    ? HttpStatus.CONFLICT
                    : HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(status).body(ApiResponse.error(status.value(), validationError.get()));
        }
        return districtQuarterRepository.findById(id)
                .map(existing -> {
                    DistrictQuarter updated = mapToEntity(existing, request);
                    updated = districtQuarterRepository.save(updated);
                    return ResponseEntity.ok(ApiResponse.success("District quarter updated", updated));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "District quarter not found")));
    }

    private Optional<String> validateRequest(DistrictQuarterRequest request, Integer excludeId) {
        if (districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return Optional.of("District not found: " + request.getDistrictId());
        }
        if (academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
            return Optional.of("Academic year not found: " + request.getAcademicYearId());
        }
        String quarterCode = request.getQuarterCode() != null ? request.getQuarterCode().trim() : "";
        if (quarterCode.isEmpty()) {
            return Optional.of("quarterCode is required");
        }
        boolean duplicate = districtQuarterRepository
                .findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                        request.getDistrictId(), request.getAcademicYearId(), quarterCode)
                .filter(existing -> excludeId == null || !existing.getDistrictQuarterId().equals(excludeId))
                .isPresent();
        if (duplicate) {
            return Optional.of("District quarter already exists for district, academic year, and quarter code");
        }
        return Optional.empty();
    }

    private static DistrictQuarter mapToEntity(DistrictQuarter entity, DistrictQuarterRequest request) {
        entity.setDistrictId(request.getDistrictId());
        entity.setAcademicYearId(request.getAcademicYearId());
        entity.setQuarterCode(trimMax(request.getQuarterCode(), 20));
        if (request.getQuarterName() != null) {
            entity.setQuarterName(trimMax(request.getQuarterName(), 100));
        }
        entity.setStartDate(request.getStartDate());
        entity.setEndDate(request.getEndDate());
        if (request.getSortOrder() != null) {
            entity.setSortOrder(request.getSortOrder());
        } else {
            entity.setSortOrder(1);
        }
        if (request.getIsActive() != null) {
            entity.setIsActive(request.getIsActive());
        }
        if (request.getCreatedBy() != null && !request.getCreatedBy().isBlank()) {
            entity.setCreatedBy(trimMax(request.getCreatedBy(), 50));
        }
        if (request.getUpdatedBy() != null && !request.getUpdatedBy().isBlank()) {
            entity.setUpdatedBy(trimMax(request.getUpdatedBy(), 50));
        }
        return entity;
    }

    private static String trimMax(String value, int max) {
        String t = value.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    public static class DistrictQuarterRequest {
        @NotNull
        private Integer districtId;
        @NotNull
        private Integer academicYearId;
        @NotBlank
        private String quarterCode;
        private String quarterName;
        @NotNull
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        private LocalDate startDate;
        @NotNull
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        private LocalDate endDate;
        private Integer sortOrder = 1;
        private Boolean isActive = true;
        private String createdBy;
        private String updatedBy;

        public Integer getDistrictId() {
            return districtId;
        }

        public void setDistrictId(Integer districtId) {
            this.districtId = districtId;
        }

        public Integer getAcademicYearId() {
            return academicYearId;
        }

        public void setAcademicYearId(Integer academicYearId) {
            this.academicYearId = academicYearId;
        }

        public String getQuarterCode() {
            return quarterCode;
        }

        public void setQuarterCode(String quarterCode) {
            this.quarterCode = quarterCode;
        }

        public String getQuarterName() {
            return quarterName;
        }

        public void setQuarterName(String quarterName) {
            this.quarterName = quarterName;
        }

        public LocalDate getStartDate() {
            return startDate;
        }

        public void setStartDate(LocalDate startDate) {
            this.startDate = startDate;
        }

        public LocalDate getEndDate() {
            return endDate;
        }

        public void setEndDate(LocalDate endDate) {
            this.endDate = endDate;
        }

        public Integer getSortOrder() {
            return sortOrder;
        }

        public void setSortOrder(Integer sortOrder) {
            this.sortOrder = sortOrder;
        }

        public Boolean getIsActive() {
            return isActive;
        }

        public void setIsActive(Boolean isActive) {
            this.isActive = isActive;
        }

        public String getCreatedBy() {
            return createdBy;
        }

        public void setCreatedBy(String createdBy) {
            this.createdBy = createdBy;
        }

        public String getUpdatedBy() {
            return updatedBy;
        }

        public void setUpdatedBy(String updatedBy) {
            this.updatedBy = updatedBy;
        }
    }
}
