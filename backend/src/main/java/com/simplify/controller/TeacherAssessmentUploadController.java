package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.teacherassessment.TeacherAssessmentRecordPageResponse;
import com.simplify.dto.teacherassessment.TeacherAssessmentUploadRequest;
import com.simplify.dto.teacherassessment.TeacherAssessmentUploadResponse;
import com.simplify.entity.TeacherAssessmentUpload;
import com.simplify.repository.TeacherAssessmentUploadRepository;
import com.simplify.service.teacherassessment.TeacherAssessmentUploadService;
import com.simplify.service.upload.UploadListingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

/**
 * Teacher assessment (e.g. T-TESS) upload: reads CSV or Excel and persists {@code TeacherAssessmentRecords}.
 * Teacher Id from the sheet is stored as text only (no lookup against dbo.Teachers). Walkthrough and observation scores
 * are multiplied by scoreMultiplier (default 20) before Average Score is computed server-side
 * (average of scaled walkthrough and observation scores), not read from an Average column on the file.
 */
@RestController
@RequestMapping("/api/teacher-assessment")
@Tag(name = "Teacher Assessment", description = "Teacher evaluation uploads and assessment records")
public class TeacherAssessmentUploadController {

    private final TeacherAssessmentUploadService uploadService;
    private final UploadListingService uploadListingService;
    private final TeacherAssessmentUploadRepository teacherAssessmentUploadRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public TeacherAssessmentUploadController(
            TeacherAssessmentUploadService uploadService,
            UploadListingService uploadListingService,
            TeacherAssessmentUploadRepository teacherAssessmentUploadRepository,
            com.simplify.service.security.AccessScopeService accessScope) {
        this.uploadService = uploadService;
        this.uploadListingService = uploadListingService;
        this.teacherAssessmentUploadRepository = teacherAssessmentUploadRepository;
        this.accessScope = accessScope;
    }

    @Operation(
            summary = "List teacher assessment uploads",
            description = "Optional filters: districtId, academicYearId; newest first."
    )
    @GetMapping("/uploads")
    public ResponseEntity<ApiResponse<List<TeacherAssessmentUpload>>> listUploads(
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false) Integer academicYearId) {
        accessScope.requireFeature(com.simplify.service.security.AccessScopeService.Feature.TTESS);
        accessScope.requireNotPrincipal();
        districtId = accessScope.scopeDistrict(districtId);
        List<TeacherAssessmentUpload> list =
                uploadListingService.listTeacherAssessmentUploads(districtId, academicYearId);
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get teacher assessment upload by id")
    @GetMapping("/uploads/{id}")
    public ResponseEntity<ApiResponse<TeacherAssessmentUpload>> getUploadById(@PathVariable Integer id) {
        accessScope.requireFeature(com.simplify.service.security.AccessScopeService.Feature.TTESS);
        accessScope.requireDistrictAdmin();
        return teacherAssessmentUploadRepository.findById(id)
                .map(entity -> {
                    accessScope.scopeDistrict(entity.getDistrictId());
                    return ResponseEntity.ok(ApiResponse.success(entity));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "Teacher assessment upload not found")));
    }

    @Operation(
            summary = "List teacher assessment records (paginated)",
            description = """
                    Returns a page of rows from dbo.TeacherAssessmentRecords for the given districtId and academicYearId.
                    Order: UpdatedAt descending. Query params: districtId, academicYearId, offset (0-based row skip), limit
                    (page size, max 100); optional gradeCode and subjectCode filter on Grade and Subjects columns;
                    optional averageScoreMin and averageScoreMax (inclusive range on AverageScore; either or both).
                    Examples: max=63 (scores <= 63), min=64&max=74 (64–74), min=75 (scores >= 75).
                    Records with null AverageScore are excluded when either bound is set.
                    Each record includes growth (average StudentGrowthRecords.Growth × 100) matched on teacherIdExternal,
                    campusCode, grade, and subjects for the latest growth upload in that academic year and the district's
                    current quarter (from today's date). Page-level growthQuarterCode shows which quarter was used.
                    """)
    @GetMapping("/records")
    public ResponseEntity<ApiResponse<TeacherAssessmentRecordPageResponse>> listRecords(
            @RequestParam Integer districtId,
            @RequestParam Integer academicYearId,
            @RequestParam Integer offset,
            @RequestParam Integer limit,
            @RequestParam(required = false) String gradeCode,
            @RequestParam(required = false) String subjectCode,
            @RequestParam(required = false) BigDecimal averageScoreMin,
            @RequestParam(required = false) BigDecimal averageScoreMax) {

        accessScope.requireFeature(com.simplify.service.security.AccessScopeService.Feature.TTESS);
        districtId = accessScope.scopeDistrict(districtId);
        var accessViewer = accessScope.current();
        String teacherFilter = null;
        if (accessViewer.isTeacher()) {
            teacherFilter = accessViewer.teacherExternalId();
            if (teacherFilter == null || teacherFilter.isBlank()) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponse.error(403,
                        "Your teacher account is not linked to a teacher record."));
            }
        }

        var districtYearError = uploadService.validateListRecordsByDistrictAndAcademicYear(districtId, academicYearId);
        if (districtYearError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, districtYearError.get()));
        }
        var paginationError = uploadService.validateRecordListPagination(offset, limit);
        if (paginationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, paginationError.get()));
        }
        var rangeError = uploadService.validateAverageScoreRange(averageScoreMin, averageScoreMax);
        if (rangeError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, rangeError.get()));
        }
        TeacherAssessmentRecordPageResponse page = uploadService.listRecordsByDistrictAndAcademicYear(
                districtId, academicYearId, offset, limit,
                gradeCode, subjectCode, averageScoreMin, averageScoreMax, teacherFilter,
                accessScope.scopeCampusCode(null));
        return ResponseEntity.ok(ApiResponse.success(page));
    }

    @Operation(
            summary = "Upload teacher assessment sheet",
            description = """
                    Multipart form: file (CSV or .xlsx), districtId, optional academicYearId, optional uploadedBy (max 50 chars),
                    optional scoreMultiplier (default 20). Walkthrough 1–3, Observation 1–2, and Summative scores from the sheet are multiplied
                    by scoreMultiplier before they are stored and before Average Score is computed as their average.
                    Expected headers include: Evaluation Id, Teacher Id (optional if Evaluation Id is used as fallback), Teacher First Name,
                    Teacher Last Name, Subject, Grade, Evaluation Date, Appraiser First Name, Appraiser Last Name, Appraiser Title,
                    Campus Code, Walkthrough 1–3 Score, Observation 1–2 Score, Summative Score. Average Score is stored as the average of those
                    six scaled values (null walkthrough/observation/summative cells are skipped in the mean; if all are null, Average is null).
                    An Average column on the sheet, if present, is ignored.
                    Teacher Id is persisted as TeacherIdExternal without validating dbo.Teachers.                     Rows with duplicate business key
                    (district + year + teacher + campus + subject + grade) in the same file keep the last row; uploads upsert
                    against existing records with the same key.
                    skippedCount includes validation skips (blank Evaluation Id / Teacher Id) and rows superseded by a later
                    duplicate (same Teacher Id + Campus + Subject + Grade in file; last row wins). errorMessage is JSON with
                    skippedCount, skipped[] (code, sheetRow, evaluationId, reason; for superseded_by_later_row also teacherId,
                    subject, grade, campus); codes blank_evaluation_id, blank_teacher_identifier, superseded_by_later_row;
                    optional skippedDetailsTruncated if over 500 entries.
                    sheetRow is 1-based (row 1 = header; first data row = 2).
                    """)
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<TeacherAssessmentUploadResponse>> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("districtId") Integer districtId,
            @RequestParam(value = "academicYearId", required = false) Integer academicYearId,
            @RequestParam(value = "scoreMultiplier", required = false) BigDecimal scoreMultiplier,
            @RequestParam(value = "uploadedBy", required = false) String uploadedBy) {

        accessScope.requireFeature(com.simplify.service.security.AccessScopeService.Feature.TTESS);
        accessScope.requireDistrictAdmin();
        districtId = accessScope.scopeDistrict(districtId);
        if (file.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, "File is required and must not be empty"));
        }
        String filename = file.getOriginalFilename();
        if (filename != null
                && !filename.toLowerCase().endsWith(".csv")
                && !filename.toLowerCase().endsWith(".xlsx")) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, "File must be CSV or Excel (.xlsx)"));
        }

        TeacherAssessmentUploadRequest request = new TeacherAssessmentUploadRequest();
        request.setDistrictId(districtId);
        request.setAcademicYearId(academicYearId);
        request.setScoreMultiplier(scoreMultiplier);
        request.setUploadedBy(uploadedBy);

        var validationError = uploadService.validateRequest(request);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }

        try {
            TeacherAssessmentUploadResponse response = uploadService.upload(file, request);
            if ("Failed".equals(response.getStatus())) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error(
                                400,
                                response.getErrorMessage() != null ? response.getErrorMessage() : "Upload failed",
                                response));
            }
            return ResponseEntity.ok(ApiResponse.success("Teacher assessment uploaded", response));
        } catch (IOException e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Upload failed: " + e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Upload failed: " + e.getMessage()));
        }
    }

    @Operation(
            summary = "Delete teacher assessment upload",
            description = "Deletes TeacherAssessmentRecords for this upload, then the upload row. Does not delete Teachers."
    )
    @DeleteMapping("/uploads/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteUpload(@PathVariable Integer id) {
        accessScope.requireFeature(com.simplify.service.security.AccessScopeService.Feature.TTESS);
        accessScope.requireDistrictAdmin();
        var upload = teacherAssessmentUploadRepository.findById(id).orElse(null);
        if (upload == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(404, "Teacher assessment upload not found"));
        }
        accessScope.scopeDistrict(upload.getDistrictId());
        try {
            uploadService.deleteUploadAndAssociatedData(id);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, e.getMessage()));
        }
        return ResponseEntity.ok(ApiResponse.success("Teacher assessment upload deleted", null));
    }
}
