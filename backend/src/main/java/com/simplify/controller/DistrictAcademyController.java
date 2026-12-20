package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.entity.DistrictAcademy;
import com.simplify.repository.DistrictAcademyRepository;
import com.simplify.repository.DistrictRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/district-academies")
@Tag(name = "District Academies", description = "Career academy codes per district (CCMR Academy column)")
public class DistrictAcademyController {

    private final DistrictAcademyRepository districtAcademyRepository;
    private final DistrictRepository districtRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public DistrictAcademyController(DistrictAcademyRepository districtAcademyRepository,
                                     DistrictRepository districtRepository,
                                     com.simplify.service.security.AccessScopeService accessScope) {
        this.districtAcademyRepository = districtAcademyRepository;
        this.districtRepository = districtRepository;
        this.accessScope = accessScope;
    }

    @Operation(summary = "List district academies", description = "Get all academies or filter by districtId, optionally active only.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<DistrictAcademy>>> list(
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {
        districtId = accessScope.scopeDistrict(districtId);
        List<DistrictAcademy> list;
        if (districtId != null) {
            list = activeOnly
                    ? districtAcademyRepository.findByDistrictIdAndIsActiveTrueOrderBySortOrderAscAcademyCodeAsc(districtId)
                    : districtAcademyRepository.findByDistrictIdOrderBySortOrderAscAcademyCodeAsc(districtId);
        } else {
            list = districtAcademyRepository.findAllByOrderByDistrictIdAscSortOrderAscAcademyCodeAsc();
        }
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get district academy by ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<DistrictAcademy>> getById(@PathVariable Integer id) {
        return districtAcademyRepository.findById(id)
                .map(a -> {
                    accessScope.scopeDistrict(a.getDistrictId());
                    return ResponseEntity.ok(ApiResponse.success(a));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "District academy not found")));
    }

    @Operation(summary = "Create district academy")
    @PostMapping
    public ResponseEntity<ApiResponse<DistrictAcademy>> create(@Valid @RequestBody DistrictAcademyRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        if (districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "District not found: " + request.getDistrictId()));
        }
        String code = request.getAcademyCode().trim();
        if (districtAcademyRepository.findByDistrictIdAndAcademyCodeIgnoreCase(request.getDistrictId(), code).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "Academy code already exists for district: " + code));
        }
        DistrictAcademy academy = mapToEntity(new DistrictAcademy(), request);
        academy = districtAcademyRepository.save(academy);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(201, "District academy created", academy));
    }

    @Operation(summary = "Update district academy")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<DistrictAcademy>> update(@PathVariable Integer id,
                                                                 @Valid @RequestBody DistrictAcademyRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        districtAcademyRepository.findById(id).ifPresent(a -> accessScope.scopeDistrict(a.getDistrictId()));
        if (districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "District not found: " + request.getDistrictId()));
        }
        String code = request.getAcademyCode().trim();
        boolean codeUsedByOther = districtAcademyRepository
                .findByDistrictIdAndAcademyCodeIgnoreCase(request.getDistrictId(), code)
                .filter(a -> !a.getDistrictAcademyId().equals(id))
                .isPresent();
        if (codeUsedByOther) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "Academy code already exists for district: " + code));
        }
        return districtAcademyRepository.findById(id)
                .map(existing -> {
                    DistrictAcademy updated = mapToEntity(existing, request);
                    updated = districtAcademyRepository.save(updated);
                    return ResponseEntity.ok(ApiResponse.success("District academy updated", updated));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "District academy not found")));
    }

    private static DistrictAcademy mapToEntity(DistrictAcademy entity, DistrictAcademyRequest request) {
        entity.setDistrictId(request.getDistrictId());
        entity.setAcademyCode(trimMax(request.getAcademyCode(), 20));
        entity.setAcademyName(trimMax(request.getAcademyName(), 200));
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

    public static class DistrictAcademyRequest {
        @NotNull
        private Integer districtId;
        @NotBlank
        private String academyCode;
        @NotBlank
        private String academyName;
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

        public String getAcademyCode() {
            return academyCode;
        }

        public void setAcademyCode(String academyCode) {
            this.academyCode = academyCode;
        }

        public String getAcademyName() {
            return academyName;
        }

        public void setAcademyName(String academyName) {
            this.academyName = academyName;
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
