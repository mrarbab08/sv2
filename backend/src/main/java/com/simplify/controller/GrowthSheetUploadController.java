package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.growth.GrowthSheetUploadRequest;
import com.simplify.dto.growth.GrowthSheetUploadResponse;
import com.simplify.entity.GrowthSheetUpload;
import com.simplify.repository.GrowthSheetUploadRepository;
import com.simplify.service.growth.GrowthSheetUploadService;
import com.simplify.service.upload.UploadListingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/**
 * Growth sheet upload API. Accepts CSV or Excel (.xlsx) with 40k+ rows.
 * Upload is processed asynchronously by a background worker; poll status by upload id.
 */
@RestController
@RequestMapping("/api/growth-sheet")
@Tag(name = "Growth Sheet Upload", description = "Upload growth sheet (CSV or Excel) per quarter/campus/year")
public class GrowthSheetUploadController {

    private final GrowthSheetUploadService uploadService;
    private final UploadListingService uploadListingService;
    private final GrowthSheetUploadRepository growthSheetUploadRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public GrowthSheetUploadController(
            GrowthSheetUploadService uploadService,
            UploadListingService uploadListingService,
            GrowthSheetUploadRepository growthSheetUploadRepository,
            com.simplify.service.security.AccessScopeService accessScope) {
        this.uploadService = uploadService;
        this.uploadListingService = uploadListingService;
        this.growthSheetUploadRepository = growthSheetUploadRepository;
        this.accessScope = accessScope;
    }

    @Operation(
            summary = "List growth sheet uploads",
            description = "Optional filters: districtId, academicYearId, quarterCode; newest first."
    )
    @GetMapping("/uploads")
    public ResponseEntity<ApiResponse<List<GrowthSheetUpload>>> listUploads(
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false) Integer academicYearId,
            @RequestParam(required = false) String quarterCode) {
        accessScope.requireNotPrincipal();
        districtId = accessScope.scopeDistrict(districtId);
        List<GrowthSheetUpload> list =
                uploadListingService.listGrowthSheetUploads(districtId, academicYearId, quarterCode);
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get growth sheet upload by id")
    @GetMapping("/uploads/{id}")
    public ResponseEntity<ApiResponse<GrowthSheetUpload>> getUploadById(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        return growthSheetUploadRepository.findById(id)
                .map(entity -> {
                    accessScope.scopeDistrict(entity.getDistrictId());
                    return ResponseEntity.ok(ApiResponse.success(entity));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "Growth sheet upload not found")));
    }

    @Operation(
            summary = "Upload growth sheet (async)",
            description = """
                    Accepts CSV or Excel (.xlsx) for one district/year/quarter. Returns immediately with status Processing.
                    Poll GET /api/growth-sheet/upload/{uploadId} until status is Completed or Failed.
                    """
    )
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<GrowthSheetUploadResponse>> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("districtId") Integer districtId,
            @RequestParam("academicYearId") Integer academicYearId,
            @RequestParam("quarterCode") String quarterCode,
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

        GrowthSheetUploadRequest request = new GrowthSheetUploadRequest();
        request.setDistrictId(districtId);
        request.setAcademicYearId(academicYearId);
        request.setQuarterCode(quarterCode);
        request.setUploadedBy(uploadedBy);

        var validationError = uploadService.validateRequest(request);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, validationError.get()));
        }

        try {
            GrowthSheetUploadResponse response = uploadService.submitUpload(file, request);
            if ("Failed".equals(response.getStatus())) {
                int code = response.getErrorMessage() != null && response.getErrorMessage().contains("busy") ? 503 : 400;
                return ResponseEntity.status(code)
                        .body(ApiResponse.error(code, response.getErrorMessage(), response));
            }
            return ResponseEntity.accepted()
                    .body(ApiResponse.success("Growth sheet accepted for processing", response));
        } catch (IOException e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Upload failed: " + e.getMessage()));
        }
    }

    @Operation(
            summary = "Delete growth sheet upload",
            description = """
                    Deletes StudentGrowthRecords for this GrowthSheetUploadId, clears Students/Teachers.GrowthSheetUploadId
                    origin FKs for this upload, then deletes the upload row.
                    Does not delete shared Students or Teachers (other quarters/modules remain intact).
                    Fails if upload status is Processing.
                    """
    )
    @DeleteMapping("/uploads/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteUpload(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        var upload = growthSheetUploadRepository.findById(id).orElse(null);
        if (upload == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(404, "Growth sheet upload not found"));
        }
        accessScope.scopeDistrict(upload.getDistrictId());
        try {
            uploadService.deleteUploadAndAssociatedData(id);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error(409, e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, e.getMessage()));
        }
        return ResponseEntity.ok(ApiResponse.success("Growth sheet upload deleted", null));
    }

    @Operation(summary = "Get growth upload status", description = "Poll until status is Completed or Failed.")
    @GetMapping("/upload/{uploadId}")
    public ResponseEntity<ApiResponse<GrowthSheetUploadResponse>> getUploadStatus(@PathVariable Integer uploadId) {
        accessScope.requireDistrictAdmin();
        return uploadService.getUploadStatus(uploadId)
                .map(response -> {
                    accessScope.scopeDistrict(response.getDistrictId());
                    return ResponseEntity.ok(ApiResponse.success(response));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "Growth sheet upload not found: " + uploadId)));
    }
}
