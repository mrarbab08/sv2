package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.entity.District;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.StateRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/districts")
@Tag(name = "Districts", description = "Districts within a state")
public class DistrictController {

    private final DistrictRepository districtRepository;
    private final StateRepository stateRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public DistrictController(DistrictRepository districtRepository, StateRepository stateRepository,
                              com.simplify.service.security.AccessScopeService accessScope) {
        this.districtRepository = districtRepository;
        this.stateRepository = stateRepository;
        this.accessScope = accessScope;
    }

    @Operation(summary = "List districts", description = "Get all districts or filter by stateId, optionally active only.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<District>>> list(
            @RequestParam(required = false) Integer stateId,
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {
        var scope = accessScope.current();
        if (!scope.isSuperAdmin()) {
            // Every other role only ever sees its own district.
            List<District> own = scope.districtId() == null
                    ? List.of()
                    : districtRepository.findById(scope.districtId()).map(List::of).orElse(List.of());
            return ResponseEntity.ok(ApiResponse.success(own));
        }
        List<District> list;
        if (stateId != null) {
            list = activeOnly
                    ? districtRepository.findByStateIdAndIsActiveTrueOrderByDistrictNameAsc(stateId)
                    : districtRepository.findByStateIdOrderByDistrictNameAsc(stateId);
        } else {
            list = activeOnly
                    ? districtRepository.findByIsActiveTrueOrderByDistrictNameAsc()
                    : districtRepository.findAllByOrderByDistrictNameAsc();
        }
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get district by ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<District>> getById(@PathVariable Integer id) {
        var scope = accessScope.current();
        if (!scope.isSuperAdmin() && !java.util.Objects.equals(id, scope.districtId())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "You can only access your own district.");
        }
        return districtRepository.findById(id)
                .map(d -> ResponseEntity.ok(ApiResponse.success(d)))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "District not found")));
    }

    @Operation(summary = "Create district")
    @PostMapping
    public ResponseEntity<ApiResponse<District>> create(@Valid @RequestBody DistrictRequest request) {
        accessScope.requireSuperAdmin();
        if (stateRepository.findById(request.getStateId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "State not found: " + request.getStateId()));
        }
        if (request.getDistrictCode() != null && !request.getDistrictCode().isBlank()
                && districtRepository.existsByDistrictCode(request.getDistrictCode())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "District code already exists: " + request.getDistrictCode()));
        }
        District district = mapToEntity(new District(), request);
        district = districtRepository.save(district);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(201, "District created", district));
    }

    @Operation(summary = "Update district")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<District>> update(@PathVariable Integer id, @Valid @RequestBody DistrictRequest request) {
        accessScope.requireSuperAdmin();
        if (stateRepository.findById(request.getStateId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "State not found: " + request.getStateId()));
        }
        return districtRepository.findById(id)
                .map(existing -> {
                    District updated = mapToEntity(existing, request);
                    updated = districtRepository.save(updated);
                    return ResponseEntity.ok(ApiResponse.success("District updated", updated));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "District not found")));
    }

    private static District mapToEntity(District entity, DistrictRequest request) {
        entity.setStateId(request.getStateId());
        entity.setDistrictName(request.getDistrictName());
        entity.setDistrictCode(request.getDistrictCode());
        entity.setDistrictAbbreviation(request.getDistrictAbbreviation());
        entity.setDistrictPhone(request.getDistrictPhone());
        entity.setDistrictLogo(request.getDistrictLogo());
        entity.setDistrictTimeZone(request.getDistrictTimeZone());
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

    public static class DistrictRequest {
        @NotNull
        private Integer stateId;
        @NotBlank
        private String districtName;
        private String districtCode;
        private String districtAbbreviation;
        private String districtPhone;
        private String districtLogo;
        private String districtTimeZone;
        private Boolean isActive = true;
        /** Optional. Who created this record. Max 50 chars. */
        private String createdBy;
        /** Optional. Who last updated this record. Max 50 chars. */
        private String updatedBy;

        public Integer getStateId() { return stateId; }
        public void setStateId(Integer stateId) { this.stateId = stateId; }
        public String getDistrictName() { return districtName; }
        public void setDistrictName(String districtName) { this.districtName = districtName; }
        public String getDistrictCode() { return districtCode; }
        public void setDistrictCode(String districtCode) { this.districtCode = districtCode; }
        public String getDistrictAbbreviation() { return districtAbbreviation; }
        public void setDistrictAbbreviation(String districtAbbreviation) { this.districtAbbreviation = districtAbbreviation; }
        public String getDistrictPhone() { return districtPhone; }
        public void setDistrictPhone(String districtPhone) { this.districtPhone = districtPhone; }
        public String getDistrictLogo() { return districtLogo; }
        public void setDistrictLogo(String districtLogo) { this.districtLogo = districtLogo; }
        public String getDistrictTimeZone() { return districtTimeZone; }
        public void setDistrictTimeZone(String districtTimeZone) { this.districtTimeZone = districtTimeZone; }
        public Boolean getIsActive() { return isActive; }
        public void setIsActive(Boolean isActive) { this.isActive = isActive; }
        public String getCreatedBy() { return createdBy; }
        public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
        public String getUpdatedBy() { return updatedBy; }
        public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    }
}
