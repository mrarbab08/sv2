package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.entity.CampusCategory;
import com.simplify.repository.CampusCategoryRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/campus-categories")
@Tag(name = "Campus Categories", description = "Campus categories (e.g. Elementary School, High School)")
public class CampusCategoryController {

    private final CampusCategoryRepository campusCategoryRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public CampusCategoryController(CampusCategoryRepository campusCategoryRepository,
                                    com.simplify.service.security.AccessScopeService accessScope) {
        this.campusCategoryRepository = campusCategoryRepository;
        this.accessScope = accessScope;
    }

    @Operation(summary = "List campus categories", description = "Get all campus categories, optionally active only.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<CampusCategory>>> list(
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {
        List<CampusCategory> list = activeOnly
                ? campusCategoryRepository.findByIsActiveTrueOrderByCategoryNameAsc()
                : campusCategoryRepository.findAllByOrderByCategoryNameAsc();
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get campus category by ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<CampusCategory>> getById(@PathVariable Integer id) {
        return campusCategoryRepository.findById(id)
                .map(c -> ResponseEntity.ok(ApiResponse.success(c)))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "Campus category not found")));
    }

    @Operation(summary = "Create campus category")
    @PostMapping
    public ResponseEntity<ApiResponse<CampusCategory>> create(@Valid @RequestBody CampusCategoryRequest request) {
        accessScope.requireSuperAdmin();
        if (request.getCategoryCode() != null && !request.getCategoryCode().isBlank()
                && campusCategoryRepository.existsByCategoryCode(request.getCategoryCode().trim())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "Category code already exists: " + request.getCategoryCode()));
        }
        CampusCategory entity = mapToEntity(new CampusCategory(), request);
        entity = campusCategoryRepository.save(entity);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(201, "Campus category created", entity));
    }

    @Operation(summary = "Update campus category")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<CampusCategory>> update(@PathVariable Integer id, @Valid @RequestBody CampusCategoryRequest request) {
        accessScope.requireSuperAdmin();
        if (request.getCategoryCode() != null && !request.getCategoryCode().isBlank()) {
            boolean codeUsedByOther = campusCategoryRepository.findByCategoryCode(request.getCategoryCode().trim())
                    .filter(c -> !c.getCampusCategoryId().equals(id))
                    .isPresent();
            if (codeUsedByOther) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(ApiResponse.error(409, "Category code already exists: " + request.getCategoryCode()));
            }
        }
        return campusCategoryRepository.findById(id)
                .map(existing -> {
                    CampusCategory updated = mapToEntity(existing, request);
                    updated = campusCategoryRepository.save(updated);
                    return ResponseEntity.ok(ApiResponse.success("Campus category updated", updated));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "Campus category not found")));
    }

    private static CampusCategory mapToEntity(CampusCategory entity, CampusCategoryRequest request) {
        entity.setCategoryName(request.getCategoryName().trim());
        entity.setCategoryCode(trimOrNull(request.getCategoryCode(), 10));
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

    public static class CampusCategoryRequest {
        @NotBlank
        private String categoryName;
        private String categoryCode;
        private Boolean isActive = true;
        private String createdBy;
        private String updatedBy;

        public String getCategoryName() { return categoryName; }
        public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
        public String getCategoryCode() { return categoryCode; }
        public void setCategoryCode(String categoryCode) { this.categoryCode = categoryCode; }
        public Boolean getIsActive() { return isActive; }
        public void setIsActive(Boolean isActive) { this.isActive = isActive; }
        public String getCreatedBy() { return createdBy; }
        public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
        public String getUpdatedBy() { return updatedBy; }
        public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    }
}
