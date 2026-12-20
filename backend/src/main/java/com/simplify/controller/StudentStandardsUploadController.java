package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.standards.StudentStandardsAverageItemDto;
import com.simplify.dto.standards.StudentStandardsAverageRequest;
import com.simplify.dto.standards.StudentStandardsStudentScoreDto;
import com.simplify.dto.standards.StudentStandardsStudentScoresRequest;
import com.simplify.dto.standards.StudentStandardsUploadRequest;
import com.simplify.dto.standards.StudentStandardsUploadResponse;
import com.simplify.entity.StudentStandardsUpload;
import com.simplify.repository.StudentStandardsUploadRepository;
import com.simplify.service.standards.StudentStandardsStatsService;
import com.simplify.service.standards.StudentStandardsUploadService;
import com.simplify.service.upload.UploadListingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/**
 * Student standards sheet upload: LocalId, GradeCode, SubjectCode plus dynamic standard columns.
 */
@RestController
@RequestMapping("/api/student-standards")
@Tag(name = "Student Standards", description = "Upload and query per-student standard scores (district, year, quarter)")
public class StudentStandardsUploadController {

    private final StudentStandardsUploadService uploadService;
    private final StudentStandardsStatsService statsService;
    private final UploadListingService uploadListingService;
    private final StudentStandardsUploadRepository studentStandardsUploadRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public StudentStandardsUploadController(
            StudentStandardsUploadService uploadService,
            StudentStandardsStatsService statsService,
            UploadListingService uploadListingService,
            StudentStandardsUploadRepository studentStandardsUploadRepository,
            com.simplify.service.security.AccessScopeService accessScope) {
        this.uploadService = uploadService;
        this.statsService = statsService;
        this.uploadListingService = uploadListingService;
        this.studentStandardsUploadRepository = studentStandardsUploadRepository;
        this.accessScope = accessScope;
    }

    @Operation(
            summary = "List student standards uploads",
            description = "Optional filters: districtId, academicYearId, quarterCode; newest first."
    )
    @GetMapping("/uploads")
    public ResponseEntity<ApiResponse<List<StudentStandardsUpload>>> listUploads(
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false) Integer academicYearId,
            @RequestParam(required = false) String quarterCode) {
        accessScope.requireDistrictAdmin();
        districtId = accessScope.scopeDistrict(districtId);
        List<StudentStandardsUpload> list =
                uploadListingService.listStudentStandardsUploads(districtId, academicYearId, quarterCode);
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get student standards upload by id")
    @GetMapping("/uploads/{id}")
    public ResponseEntity<ApiResponse<StudentStandardsUpload>> getUploadById(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        return studentStandardsUploadRepository.findById(id)
                .map(entity -> {
                    accessScope.scopeDistrict(entity.getDistrictId());
                    return ResponseEntity.ok(ApiResponse.success(entity));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "Student standards upload not found")));
    }

    @Operation(
            summary = "Average standard score by StandardCode",
            description = """
                    JSON body: districtId, academicYearId, quarterCode, campusCode, gradeCode, subjectCode;
                    optional teacherId (dbo.Teachers.TeacherId) limits to that teacher's students via dbo.StudentGrowthRecords
                    for the same district, year, quarter, campus, grade, and subject. Omit teacherId for all teachers on that scope.
                    Returns one row per StandardCode with average score, computed from StandardsJson via OPENJSON.
                    Optional teacherId (dbo.Teachers.TeacherId) limits to that teacher's students via dbo.StudentGrowthRecords
                    for the same district, year, quarter, campus, grade, and subject. Omit teacherId for all teachers on that scope.
                    Ordered by column SortOrder from dbo.StudentStandardsColumns then StandardCode.
                    """
    )
    @PostMapping(value = "/standard-averages", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<List<StudentStandardsAverageItemDto>>> postStandardAverages(
            @Valid @RequestBody StudentStandardsAverageRequest request) {
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        request.setCampusCode(accessScope.scopeCampusCode(request.getCampusCode()));
        var scope = accessScope.current();
        if (scope.isTeacher()) {
            request.setTeacherId(scope.teacherId());
            if (request.getTeacherId() == null) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponse.error(403,
                        "Your teacher account is not linked to a teacher record."));
            }
        }
        var validationError = statsService.validateAverageRequest(request);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        List<StudentStandardsAverageItemDto> data = statsService.getStandardAverages(request);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Student standard scores",
            description = """
                    JSON body: districtId, academicYearId, quarterCode, campusCode, gradeCode, subjectCode;
                    optional teacherId (dbo.Teachers.TeacherId) limits to that teacher's students via TeacherIdExternal on dbo.StudentStandardsRecords.
                    Returns one object per student: studentName, score (average of numeric standard values, 2 decimals),
                    plus each StandardCode as a dynamic decimal property (e.g. 50.34).
                    Students are matched via dbo.Students on the given campus. Ordered by student name.
                    """
    )
    @PostMapping(value = "/student-scores", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<List<StudentStandardsStudentScoreDto>>> postStudentScores(
            @Valid @RequestBody StudentStandardsStudentScoresRequest request) {
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        request.setCampusCode(accessScope.scopeCampusCode(request.getCampusCode()));
        var scope = accessScope.current();
        if (scope.isTeacher()) {
            request.setTeacherId(scope.teacherId());
            if (request.getTeacherId() == null) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponse.error(403,
                        "Your teacher account is not linked to a teacher record."));
            }
        }
        var validationError = statsService.validateStudentScoresRequest(request);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        List<StudentStandardsStudentScoreDto> data = statsService.getStudentScores(request);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Upload student standards sheet",
            description = """
                    Multipart form: file (CSV or .xlsx), districtId, academicYearId, quarterCode (e.g. BOY, MOY).
                    Required columns: Local ID (or ID), Grade Code, Subject Code, plus dynamic standard headers
                    (e.g. 5.1.A [P], 5.1.B [P]). For .xlsx files, every visible worksheet/tab is uploaded
                    (each sheet must have its own header row); empty or invalid sheets are skipped.
                    Rows are kept only when Local ID matches dbo.Students.LocalId
                    for a campus in that district. Column headers are saved to dbo.StudentStandardsColumns;
                    each student's scores are stored as StandardsJson on one row in dbo.StudentStandardsRecords.
                    Re-upload upserts on (district, year, quarter, localId, gradeCode, subjectCode);
                    duplicate LocalId+Grade+Subject across sheets keep the first row.
                    Response recordCount = sheet data rows; insertedCount/updatedCount = student rows saved.
                    Optional uploadedBy (max 50 chars).
                    """
    )
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<StudentStandardsUploadResponse>> upload(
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

        StudentStandardsUploadRequest request = new StudentStandardsUploadRequest();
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
            StudentStandardsUploadResponse response = uploadService.upload(file, request);
            if ("Failed".equals(response.getStatus())) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error(
                                400,
                                response.getErrorMessage() != null ? response.getErrorMessage() : "Upload failed",
                                response));
            }
            return ResponseEntity.ok(ApiResponse.success("Student standards uploaded", response));
        } catch (IOException e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Upload failed: " + e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Upload failed: " + e.getMessage()));
        }
    }

    @Operation(
            summary = "Delete student standards upload",
            description = "Deletes StudentStandardsColumns and StudentStandardsRecords for this upload, then the upload row. Does not delete Students or Teachers."
    )
    @DeleteMapping("/uploads/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteUpload(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        var upload = studentStandardsUploadRepository.findById(id).orElse(null);
        if (upload == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(404, "Student standards upload not found"));
        }
        accessScope.scopeDistrict(upload.getDistrictId());
        try {
            uploadService.deleteUploadAndAssociatedData(id);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, e.getMessage()));
        }
        return ResponseEntity.ok(ApiResponse.success("Student standards upload deleted", null));
    }
}
