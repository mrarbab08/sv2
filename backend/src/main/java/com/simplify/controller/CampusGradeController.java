package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.campus.CampusGradeItemDto;
import com.simplify.dto.campus.CampusGradeSyncRequest;
import com.simplify.dto.campus.CampusGradeSyncResultDto;
import com.simplify.entity.Campus;
import com.simplify.entity.CampusGrade;
import com.simplify.repository.CampusGradeRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.GradeRepository;
import com.simplify.service.campus.CampusGradeMapper;
import com.simplify.service.campus.CampusGradeService;
import com.simplify.service.campus.InvalidGradeIdsException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/campus-grades")
@Tag(name = "Campus Grades", description = "Grades offered at each campus (dbo.CampusGrades)")
public class CampusGradeController {

    private final CampusGradeRepository campusGradeRepository;
    private final DistrictRepository districtRepository;
    private final CampusRepository campusRepository;
    private final GradeRepository gradeRepository;
    private final CampusGradeService campusGradeService;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public CampusGradeController(
            CampusGradeRepository campusGradeRepository,
            DistrictRepository districtRepository,
            CampusRepository campusRepository,
            GradeRepository gradeRepository,
            CampusGradeService campusGradeService,
            com.simplify.service.security.AccessScopeService accessScope) {
        this.campusGradeRepository = campusGradeRepository;
        this.districtRepository = districtRepository;
        this.campusRepository = campusRepository;
        this.gradeRepository = gradeRepository;
        this.campusGradeService = campusGradeService;
        this.accessScope = accessScope;
    }

    @Operation(summary = "List campus grades",
            description = "Filter by districtId and/or campusId. Returns campusCode, campusName, gradeCode, and gradeName.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<CampusGradeItemDto>>> list(
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false) Integer campusId,
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {
        if (districtId == null && campusId == null) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, "Provide districtId and/or campusId"));
        }
        if (districtId != null) {
            districtId = accessScope.scopeDistrict(districtId);
        } else {
            var campus = campusRepository.findById(campusId).orElse(null);
            if (campus != null) {
                accessScope.scopeDistrict(campus.getDistrictId());
            }
        }
        int activeFlag = activeOnly ? 1 : 0;
        campusId = accessScope.scopeCampus(campusId);
        List<Object[]> rows = districtId != null
                ? campusGradeRepository.findDetailRowsFiltered(districtId, campusId, activeFlag)
                : campusGradeRepository.findAllDetailRowsFiltered(null, campusId, activeFlag);
        return ResponseEntity.ok(ApiResponse.success(CampusGradeMapper.toItemDtos(rows)));
    }

    @Operation(summary = "Get campus grade by ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<CampusGradeItemDto>> getById(@PathVariable Integer id) {
        campusGradeRepository.findById(id).ifPresent(cg -> {
            accessScope.scopeDistrict(cg.getDistrictId());
            accessScope.scopeCampus(cg.getCampusId());
        });
        List<Object[]> rows = campusGradeRepository.findDetailRowById(id);
        if (rows.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(404, "Campus grade not found"));
        }
        return ResponseEntity.ok(ApiResponse.success(CampusGradeMapper.toItemDto(rows.get(0))));
    }

    @Operation(summary = "Create campus grade")
    @PostMapping
    public ResponseEntity<ApiResponse<CampusGradeItemDto>> create(@Valid @RequestBody CampusGradeRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        Optional<String> validationError = validateRequest(request, null);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        if (campusGradeRepository.findByCampusIdAndGradeId(request.getCampusId(), request.getGradeId()).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "Grade already linked to campus"));
        }
        CampusGrade entity = mapToEntity(new CampusGrade(), request);
        entity = campusGradeRepository.save(entity);
        CampusGradeItemDto dto = CampusGradeMapper.toItemDto(
                campusGradeRepository.findDetailRowById(entity.getCampusGradeId()).get(0));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(201, "Campus grade created", dto));
    }

    @Operation(summary = "Update campus grade")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<CampusGradeItemDto>> update(
            @PathVariable Integer id,
            @Valid @RequestBody CampusGradeRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        campusGradeRepository.findById(id).ifPresent(cg -> {
            accessScope.scopeDistrict(cg.getDistrictId());
            accessScope.scopeCampus(cg.getCampusId());
        });
        Optional<String> validationError = validateRequest(request, id);
        if (validationError.isPresent()) {
            HttpStatus status = validationError.get().startsWith("Campus grade already exists")
                    ? HttpStatus.CONFLICT
                    : HttpStatus.BAD_REQUEST;
            int code = status.value();
            return ResponseEntity.status(status).body(ApiResponse.error(code, validationError.get()));
        }
        return campusGradeRepository.findById(id)
                .map(existing -> {
                    CampusGrade updated = mapToEntity(existing, request);
                    updated = campusGradeRepository.save(updated);
                    CampusGradeItemDto dto = CampusGradeMapper.toItemDto(
                            campusGradeRepository.findDetailRowById(updated.getCampusGradeId()).get(0));
                    return ResponseEntity.ok(ApiResponse.success("Campus grade updated", dto));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "Campus grade not found")));
    }

    @Operation(summary = "Delete campus grade")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        var campusGrade = campusGradeRepository.findById(id).orElse(null);
        if (campusGrade == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(404, "Campus grade not found"));
        }
        accessScope.scopeDistrict(campusGrade.getDistrictId());
        campusGradeRepository.deleteById(id);
        return ResponseEntity.ok(ApiResponse.success("Campus grade deleted", null));
    }

    @Operation(
            summary = "Sync campus grades",
            description = """
                    Replaces the campus grade associations with the provided gradeIds list.
                    Adds missing links, removes links not in the list, and reactivates inactive links
                    that are included again. Pass an empty gradeIds array to remove all associations.
                    """)
    @PutMapping("/sync")
    public ResponseEntity<?> sync(@Valid @RequestBody CampusGradeSyncRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        try {
            CampusGradeSyncResultDto result = campusGradeService.sync(request);
            return ResponseEntity.ok(ApiResponse.success("Campus grades synced", result));
        } catch (InvalidGradeIdsException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "One or more grade IDs were not found",
                            Map.of("missingGradeIds", ex.getMissingGradeIds())));
        } catch (IllegalArgumentException ex) {
            String message = ex.getMessage();
            if (message != null && message.startsWith("District not found:")) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, message));
            }
            if (message != null && message.startsWith("Campus not found:")) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, message));
            }
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, message != null ? message : "Invalid request"));
        }
    }

    private Optional<String> validateRequest(CampusGradeRequest request, Integer excludeId) {
        if (districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return Optional.of("District not found: " + request.getDistrictId());
        }
        Optional<Campus> campus = campusRepository.findById(request.getCampusId());
        if (campus.isEmpty()) {
            return Optional.of("Campus not found: " + request.getCampusId());
        }
        if (!request.getDistrictId().equals(campus.get().getDistrictId())) {
            return Optional.of("Campus does not belong to district: " + request.getDistrictId());
        }
        if (gradeRepository.findById(request.getGradeId()).isEmpty()) {
            return Optional.of("Grade not found: " + request.getGradeId());
        }
        boolean duplicate = campusGradeRepository.findByCampusIdAndGradeId(request.getCampusId(), request.getGradeId())
                .filter(existing -> excludeId == null || !existing.getCampusGradeId().equals(excludeId))
                .isPresent();
        if (duplicate) {
            return Optional.of("Campus grade already exists for campus and grade");
        }
        return Optional.empty();
    }

    private static CampusGrade mapToEntity(CampusGrade entity, CampusGradeRequest request) {
        entity.setDistrictId(request.getDistrictId());
        entity.setCampusId(request.getCampusId());
        entity.setGradeId(request.getGradeId());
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

    public static class CampusGradeRequest {
        @NotNull
        private Integer districtId;
        @NotNull
        private Integer campusId;
        @NotNull
        private Integer gradeId;
        private Boolean isActive = true;
        private String createdBy;
        private String updatedBy;

        public Integer getDistrictId() {
            return districtId;
        }

        public void setDistrictId(Integer districtId) {
            this.districtId = districtId;
        }

        public Integer getCampusId() {
            return campusId;
        }

        public void setCampusId(Integer campusId) {
            this.campusId = campusId;
        }

        public Integer getGradeId() {
            return gradeId;
        }

        public void setGradeId(Integer gradeId) {
            this.gradeId = gradeId;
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
