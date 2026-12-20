package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.entity.Subject;
import com.simplify.repository.DistrictSubjectRepository;
import com.simplify.repository.SubjectRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/subjects")
@Tag(name = "Subjects", description = "Global subject catalog (dbo.Subjects)")
public class SubjectController {

    private final SubjectRepository subjectRepository;
    private final DistrictSubjectRepository districtSubjectRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public SubjectController(
            SubjectRepository subjectRepository,
            DistrictSubjectRepository districtSubjectRepository,
            com.simplify.service.security.AccessScopeService accessScope) {
        this.subjectRepository = subjectRepository;
        this.districtSubjectRepository = districtSubjectRepository;
        this.accessScope = accessScope;
    }

    @Operation(
            summary = "List subjects",
            description = """
                    Returns all rows from dbo.Subjects ordered by subject name.
                    Use activeOnly=true to return only subjects where IsActive = 1.
                    """)
    @GetMapping
    public ResponseEntity<ApiResponse<List<Subject>>> list(
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {
        List<Subject> list = activeOnly
                ? subjectRepository.findByIsActiveTrueOrderBySubjectNameAsc()
                : subjectRepository.findAllByOrderBySubjectNameAsc();
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get subject by id")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Subject>> getById(@PathVariable Integer id) {
        return subjectRepository.findById(id)
                .map(subject -> ResponseEntity.ok(ApiResponse.success(subject)))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "Subject not found")));
    }

    @Operation(
            summary = "Create subject",
            description = "Inserts a row in dbo.Subjects. SubjectCode must be globally unique.")
    @PostMapping
    public ResponseEntity<ApiResponse<Subject>> create(@Valid @RequestBody SubjectRequest request) {
        accessScope.requireSuperAdmin();
        String code = request.getSubjectCode().trim();
        if (subjectRepository.existsBySubjectCodeIgnoreCase(code)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "Subject code already exists: " + code));
        }
        Subject saved = subjectRepository.save(mapToEntity(new Subject(), request));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(201, "Subject created", saved));
    }

    @Operation(summary = "Update subject", description = "Updates the dbo.Subjects row by subjectId.")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Subject>> update(
            @PathVariable Integer id,
            @Valid @RequestBody SubjectRequest request) {
        accessScope.requireSuperAdmin();
        return subjectRepository.findById(id)
                .map(existing -> {
                    String code = request.getSubjectCode().trim();
                    if (subjectRepository.existsBySubjectCodeIgnoreCaseAndSubjectIdNot(code, id)) {
                        return ResponseEntity.status(HttpStatus.CONFLICT)
                                .<ApiResponse<Subject>>body(ApiResponse.error(409, "Subject code already exists: " + code));
                    }
                    Subject updated = subjectRepository.save(mapToEntity(existing, request));
                    return ResponseEntity.ok(ApiResponse.success("Subject updated", updated));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "Subject not found")));
    }

    @Operation(
            summary = "Delete subject",
            description = """
                    Deletes the dbo.Subjects row by subjectId.
                    Returns 409 when the subject is still referenced by dbo.DistrictSubjects or other data.
                    """)
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Integer id) {
        accessScope.requireSuperAdmin();
        if (subjectRepository.findById(id).isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(404, "Subject not found"));
        }
        if (districtSubjectRepository.existsBySubject_SubjectId(id)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "Subject is linked to one or more districts and cannot be deleted"));
        }
        subjectRepository.deleteById(id);
        return ResponseEntity.ok(ApiResponse.success("Subject deleted", null));
    }

    private static Subject mapToEntity(Subject entity, SubjectRequest request) {
        entity.setSubjectCode(trimMax(request.getSubjectCode().trim(), 20));
        entity.setSubjectName(trimMax(request.getSubjectName().trim(), 100));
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

    public static class SubjectRequest {
        @NotBlank
        private String subjectCode;

        @NotBlank
        private String subjectName;

        private Boolean isActive = true;
        private String createdBy;
        private String updatedBy;

        public String getSubjectCode() {
            return subjectCode;
        }

        public void setSubjectCode(String subjectCode) {
            this.subjectCode = subjectCode;
        }

        public String getSubjectName() {
            return subjectName;
        }

        public void setSubjectName(String subjectName) {
            this.subjectName = subjectName;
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
