package com.simplify.controller;

import java.io.IOException;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.rawscores.RawscoresUploadResponse;
import com.simplify.entity.RawscoresUpload;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.RawscoresUploadRepository;
import com.simplify.service.rawscores.RawscoresImportService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Rawscores upload metadata CRUD and file import (CSV / Excel → {@code RawscoresUploads} + {@code Rawscores}).
 */
@RestController
@RequestMapping("/api/rawscores-uploads")
@Tag(name = "Rawscores uploads", description = "Rawscores file metadata and sheet import per district/academic year")
public class RawscoresUploadController {

    private final RawscoresUploadRepository rawscoresUploadRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final RawscoresImportService rawscoresImportService;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public RawscoresUploadController(RawscoresUploadRepository rawscoresUploadRepository,
                                     DistrictRepository districtRepository,
                                     AcademicYearRepository academicYearRepository,
                                     RawscoresImportService rawscoresImportService,
                                     com.simplify.service.security.AccessScopeService accessScope) {
        this.rawscoresUploadRepository = rawscoresUploadRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.rawscoresImportService = rawscoresImportService;
        this.accessScope = accessScope;
    }

    @Operation(summary = "Import rawscores sheet", description = "Upload CSV or .xlsx; replaces prior Rawscores for this district + academic year. Rows require Subject, Grade, Test Lang matching dbo.Subjects / dbo.Grades.")
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<RawscoresUploadResponse>> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("districtId") Integer districtId,
            @RequestParam("academicYearId") Integer academicYearId,
            @RequestParam(value = "uploadedBy", required = false) String uploadedBy) {

        accessScope.requireDistrictAdmin();
        districtId = accessScope.scopeDistrict(districtId);
        if (file.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, "File is required and must not be empty"));
        }
        String filename = file.getOriginalFilename();
        if (filename != null && !filename.toLowerCase().endsWith(".csv") && !filename.toLowerCase().endsWith(".xlsx")) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, "File must be CSV or Excel (.xlsx)"));
        }

        try {
            RawscoresUploadResponse response = rawscoresImportService.importSheet(file, districtId, academicYearId, uploadedBy);
            if (RawscoresImportService.STATUS_FAILED.equals(response.getStatus())) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error(400, response.getErrorMessage(), response));
            }
            return ResponseEntity.ok(ApiResponse.success("Rawscores imported", response));
        } catch (IOException | RuntimeException e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Import failed: " + e.getMessage()));
        }
    }

    @Operation(summary = "List rawscores uploads", description = "Optional filters: districtId, academicYearId; newest first.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<RawscoresUpload>>> list(
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false) Integer academicYearId) {
        accessScope.requireDistrictAdmin();
        districtId = accessScope.scopeDistrict(districtId);
        List<RawscoresUpload> list;
        if (districtId != null && academicYearId != null) {
            list = rawscoresUploadRepository.findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc(districtId, academicYearId);
        } else if (districtId != null) {
            list = rawscoresUploadRepository.findByDistrictIdOrderByUploadedAtDesc(districtId);
        } else if (academicYearId != null) {
            list = rawscoresUploadRepository.findByAcademicYearIdOrderByUploadedAtDesc(academicYearId);
        } else {
            list = rawscoresUploadRepository.findAllByOrderByUploadedAtDesc();
        }
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get rawscores upload by id")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RawscoresUpload>> getById(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        return rawscoresUploadRepository.findById(id)
                .map(u -> {
                    accessScope.scopeDistrict(u.getDistrictId());
                    return ResponseEntity.ok(ApiResponse.success(u));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "Rawscores upload not found")));
    }

    @Operation(summary = "Create rawscores upload (metadata only)", description = "Does not parse a file; use POST .../upload to import rows.")
    @PostMapping
    public ResponseEntity<ApiResponse<RawscoresUpload>> create(@Valid @RequestBody RawscoresUploadRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        if (districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "District not found: " + request.getDistrictId()));
        }
        if (academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "Academic year not found: " + request.getAcademicYearId()));
        }
        RawscoresUpload entity = new RawscoresUpload();
        entity.setDistrictId(request.getDistrictId());
        entity.setAcademicYearId(request.getAcademicYearId());
        entity.setFileName(trimOrNull(request.getFileName(), 500));
        entity.setUploadedBy(trimOrNull(request.getUploadedBy(), 50));
        entity.setRecordCount(request.getRecordCount());
        entity.setSkippedRowCount(request.getSkippedRowCount());
        entity.setUpdatedRowCount(request.getUpdatedRowCount());
        String statusVal = trimOrNull(request.getStatus(), 20);
        entity.setStatus(statusVal != null ? statusVal : "Completed");
        entity.setErrorMessage(request.getErrorMessage());
        entity = rawscoresUploadRepository.save(entity);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(201, "Rawscores upload created", entity));
    }

    @Operation(summary = "Update rawscores upload (metadata only)")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<RawscoresUpload>> update(
            @PathVariable Integer id, @Valid @RequestBody RawscoresUploadRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        var existingUpload = rawscoresUploadRepository.findById(id).orElse(null);
        if (existingUpload != null) {
            accessScope.scopeDistrict(existingUpload.getDistrictId());
        }
        if (districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "District not found: " + request.getDistrictId()));
        }
        if (academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "Academic year not found: " + request.getAcademicYearId()));
        }
        return rawscoresUploadRepository.findById(id)
                .map(existing -> {
                    existing.setDistrictId(request.getDistrictId());
                    existing.setAcademicYearId(request.getAcademicYearId());
                    existing.setFileName(trimOrNull(request.getFileName(), 500));
                    existing.setUploadedBy(trimOrNull(request.getUploadedBy(), 50));
                    existing.setRecordCount(request.getRecordCount());
                    if (request.getSkippedRowCount() != null) existing.setSkippedRowCount(request.getSkippedRowCount());
                    if (request.getUpdatedRowCount() != null) existing.setUpdatedRowCount(request.getUpdatedRowCount());
                    if (request.getStatus() != null && !request.getStatus().isBlank())
                        existing.setStatus(trimOrNull(request.getStatus(), 20));
                    if (request.getErrorMessage() != null) existing.setErrorMessage(request.getErrorMessage());
                    RawscoresUpload saved = rawscoresUploadRepository.save(existing);
                    return ResponseEntity.ok(ApiResponse.success("Rawscores upload updated", saved));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "Rawscores upload not found")));
    }

    @Operation(
            summary = "Delete rawscores upload",
            description = "Deletes cut-score rows in dbo.Rawscores for this upload, then the upload row. Does not affect Students, Teachers, or other modules."
    )
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        var upload = rawscoresUploadRepository.findById(id).orElse(null);
        if (upload == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "Rawscores upload not found"));
        }
        accessScope.scopeDistrict(upload.getDistrictId());
        try {
            rawscoresImportService.deleteUploadAndRows(id);
        } catch (DataIntegrityViolationException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "Cannot delete rawscores upload."));
        }
        return ResponseEntity.ok(ApiResponse.success("Rawscores upload deleted", null));
    }

    private static String trimOrNull(String value, int maxLen) {
        if (value == null) return null;
        String t = value.trim();
        if (t.isEmpty()) return null;
        return t.length() <= maxLen ? t : t.substring(0, maxLen);
    }

    public static class RawscoresUploadRequest {
        @NotNull
        private Integer districtId;
        @NotNull
        private Integer academicYearId;
        private String fileName;
        private String uploadedBy;
        private Integer recordCount;
        private Integer skippedRowCount;
        private Integer updatedRowCount;
        private String status;
        private String errorMessage;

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

        public String getFileName() {
            return fileName;
        }

        public void setFileName(String fileName) {
            this.fileName = fileName;
        }

        public String getUploadedBy() {
            return uploadedBy;
        }

        public void setUploadedBy(String uploadedBy) {
            this.uploadedBy = uploadedBy;
        }

        public Integer getRecordCount() {
            return recordCount;
        }

        public void setRecordCount(Integer recordCount) {
            this.recordCount = recordCount;
        }

        public Integer getSkippedRowCount() {
            return skippedRowCount;
        }

        public void setSkippedRowCount(Integer skippedRowCount) {
            this.skippedRowCount = skippedRowCount;
        }

        public Integer getUpdatedRowCount() {
            return updatedRowCount;
        }

        public void setUpdatedRowCount(Integer updatedRowCount) {
            this.updatedRowCount = updatedRowCount;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public String getErrorMessage() {
            return errorMessage;
        }

        public void setErrorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
        }
    }
}
