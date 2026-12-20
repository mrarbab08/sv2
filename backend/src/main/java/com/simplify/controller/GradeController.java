package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.entity.Grade;
import com.simplify.repository.GradeRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/grades")
@Tag(name = "Grades", description = "Grades (K, 1, 2, ... 12)")
public class GradeController {

    private final GradeRepository gradeRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public GradeController(GradeRepository gradeRepository,
                           com.simplify.service.security.AccessScopeService accessScope) {
        this.gradeRepository = gradeRepository;
        this.accessScope = accessScope;
    }

    @Operation(summary = "List grades", description = "Get all grades ordered by sort order, optionally active only.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<Grade>>> list(
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {
        List<Grade> list = activeOnly
                ? gradeRepository.findByIsActiveTrueOrderBySortOrderAscGradeCodeAsc()
                : gradeRepository.findAllByOrderBySortOrderAscGradeCodeAsc();
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get grade by ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Grade>> getById(@PathVariable Integer id) {
        return gradeRepository.findById(id)
                .map(g -> ResponseEntity.ok(ApiResponse.success(g)))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "Grade not found")));
    }

    @Operation(summary = "Create grade")
    @PostMapping
    public ResponseEntity<ApiResponse<Grade>> create(@Valid @RequestBody GradeRequest request) {
        accessScope.requireSuperAdmin();
        String code = request.getGradeCode().trim();
        if (gradeRepository.existsByGradeCode(code)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "Grade code already exists: " + request.getGradeCode()));
        }
        Grade entity = mapToEntity(new Grade(), request);
        entity = gradeRepository.save(entity);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(201, "Grade created", entity));
    }

    @Operation(summary = "Update grade")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Grade>> update(@PathVariable Integer id, @Valid @RequestBody GradeRequest request) {
        accessScope.requireSuperAdmin();
        String code = request.getGradeCode().trim();
        boolean codeUsedByOther = gradeRepository.findByGradeCode(code)
                .filter(g -> !g.getGradeId().equals(id))
                .isPresent();
        if (codeUsedByOther) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "Grade code already exists: " + request.getGradeCode()));
        }
        return gradeRepository.findById(id)
                .map(existing -> {
                    Grade updated = mapToEntity(existing, request);
                    updated = gradeRepository.save(updated);
                    return ResponseEntity.ok(ApiResponse.success("Grade updated", updated));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "Grade not found")));
    }

    private static Grade mapToEntity(Grade entity, GradeRequest request) {
        entity.setGradeCode(trimMax(request.getGradeCode().trim(), 10));
        entity.setGradeName(trimOrNull(request.getGradeName(), 50));
        if (request.getSortOrder() != null) entity.setSortOrder(request.getSortOrder());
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

    public static class GradeRequest {
        @NotBlank
        private String gradeCode;
        private String gradeName;
        private Integer sortOrder = 0;
        private Boolean isActive = true;
        private String createdBy;
        private String updatedBy;

        public String getGradeCode() { return gradeCode; }
        public void setGradeCode(String gradeCode) { this.gradeCode = gradeCode; }
        public String getGradeName() { return gradeName; }
        public void setGradeName(String gradeName) { this.gradeName = gradeName; }
        public Integer getSortOrder() { return sortOrder; }
        public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
        public Boolean getIsActive() { return isActive; }
        public void setIsActive(Boolean isActive) { this.isActive = isActive; }
        public String getCreatedBy() { return createdBy; }
        public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
        public String getUpdatedBy() { return updatedBy; }
        public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    }
}
