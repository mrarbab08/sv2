package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.entity.Campus;
import com.simplify.repository.CampusCategoryRepository;
import com.simplify.repository.CampusRepository;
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
@RequestMapping("/api/campuses")
@Tag(name = "Campuses", description = "Campuses within a district (with category and code)")
public class CampusController {

    private final CampusRepository campusRepository;
    private final DistrictRepository districtRepository;
    private final CampusCategoryRepository campusCategoryRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public CampusController(CampusRepository campusRepository,
                            DistrictRepository districtRepository,
                            CampusCategoryRepository campusCategoryRepository,
                            com.simplify.service.security.AccessScopeService accessScope) {
        this.campusRepository = campusRepository;
        this.districtRepository = districtRepository;
        this.campusCategoryRepository = campusCategoryRepository;
        this.accessScope = accessScope;
    }

    @Operation(summary = "List campuses", description = "Get all campuses or filter by districtId, optionally active only.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<Campus>>> list(
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {
        districtId = accessScope.scopeDistrict(districtId);
        List<Campus> list;
        if (districtId != null) {
            list = activeOnly
                    ? campusRepository.findByDistrictIdAndIsActiveTrueOrderByCampusNameAsc(districtId)
                    : campusRepository.findByDistrictIdOrderByCampusNameAsc(districtId);
        } else {
            list = activeOnly
                    ? campusRepository.findByIsActiveTrueOrderByCampusNameAsc()
                    : campusRepository.findAllByOrderByCampusNameAsc();
        }
        Integer principalCampusId = accessScope.principalCampusIdOrNull();
        if (principalCampusId != null) {
            list = list.stream().filter(c -> principalCampusId.equals(c.getCampusId())).toList();
        }
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get campus by ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Campus>> getById(@PathVariable Integer id) {
        return campusRepository.findById(id)
                .map(c -> {
                    accessScope.scopeDistrict(c.getDistrictId());
                    accessScope.scopeCampus(c.getCampusId());
                    return ResponseEntity.ok(ApiResponse.success(c));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "Campus not found")));
    }

    @Operation(summary = "Create campus")
    @PostMapping
    public ResponseEntity<ApiResponse<Campus>> create(@Valid @RequestBody CampusRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        if (districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "District not found: " + request.getDistrictId()));
        }
        if (campusCategoryRepository.findById(request.getCampusCategoryId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "Campus category not found: " + request.getCampusCategoryId()));
        }
        Campus entity = mapToEntity(new Campus(), request);
        entity = campusRepository.save(entity);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(201, "Campus created", entity));
    }

    @Operation(summary = "Update campus")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Campus>> update(@PathVariable Integer id, @Valid @RequestBody CampusRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        campusRepository.findById(id).ifPresent(c -> accessScope.scopeDistrict(c.getDistrictId()));
        if (districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "District not found: " + request.getDistrictId()));
        }
        if (campusCategoryRepository.findById(request.getCampusCategoryId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "Campus category not found: " + request.getCampusCategoryId()));
        }
        return campusRepository.findById(id)
                .map(existing -> {
                    Campus updated = mapToEntity(existing, request);
                    updated = campusRepository.save(updated);
                    return ResponseEntity.ok(ApiResponse.success("Campus updated", updated));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "Campus not found")));
    }

    private static Campus mapToEntity(Campus entity, CampusRequest request) {
        entity.setDistrictId(request.getDistrictId());
        entity.setCampusCategoryId(request.getCampusCategoryId());
        entity.setCampusCode(trimMax(request.getCampusCode().trim(), 20));
        entity.setCampusIdExternal(trimOrNull(request.getCampusIdExternal(), 50));
        entity.setCampusName(trimMax(request.getCampusName().trim(), 200));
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

    private static String trimOrNull(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String t = value.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    public static class CampusRequest {
        @NotNull
        private Integer districtId;
        @NotNull
        private Integer campusCategoryId;
        @NotBlank
        private String campusCode;
        private String campusIdExternal;
        @NotBlank
        private String campusName;
        private Boolean isActive = true;
        private String createdBy;
        private String updatedBy;

        public Integer getDistrictId() { return districtId; }
        public void setDistrictId(Integer districtId) { this.districtId = districtId; }
        public Integer getCampusCategoryId() { return campusCategoryId; }
        public void setCampusCategoryId(Integer campusCategoryId) { this.campusCategoryId = campusCategoryId; }
        public String getCampusCode() { return campusCode; }
        public void setCampusCode(String campusCode) { this.campusCode = campusCode; }
        public String getCampusIdExternal() { return campusIdExternal; }
        public void setCampusIdExternal(String campusIdExternal) { this.campusIdExternal = campusIdExternal; }
        public String getCampusName() { return campusName; }
        public void setCampusName(String campusName) { this.campusName = campusName; }
        public Boolean getIsActive() { return isActive; }
        public void setIsActive(Boolean isActive) { this.isActive = isActive; }
        public String getCreatedBy() { return createdBy; }
        public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
        public String getUpdatedBy() { return updatedBy; }
        public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    }
}
