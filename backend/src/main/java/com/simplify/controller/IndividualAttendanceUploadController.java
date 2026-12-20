package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.attendance.IndividualAttendanceRecordItemDto;
import com.simplify.dto.attendance.IndividualAttendanceUploadRequest;
import com.simplify.dto.attendance.IndividualAttendanceUploadResponse;
import com.simplify.dto.attendance.IndividualCampusAttendanceStatsDto;
import com.simplify.dto.attendance.IndividualStudentAttendanceStatsDto;
import com.simplify.dto.attendance.IndividualStudentAttendanceStatsRequest;
import com.simplify.entity.IndividualAttendanceUpload;
import com.simplify.repository.IndividualAttendanceUploadRepository;
import com.simplify.service.attendance.IndividualAttendanceRecordQueryService;
import com.simplify.service.attendance.IndividualAttendanceStatsService;
import com.simplify.service.attendance.IndividualAttendanceUploadService;
import com.simplify.service.upload.UploadListingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

/**
 * Individual attendance sheet: one row per student. Only rows whose Local ID matches a {@code Students.LocalId}
 * in the same district are persisted to {@code IndividualAttendanceRecords}.
 */
@RestController
@RequestMapping("/api/individual-attendance")
@Tag(name = "Individual Attendance", description = "Upload per-student attendance (district, year, quarter)")
public class IndividualAttendanceUploadController {

    private final IndividualAttendanceUploadService uploadService;
    private final IndividualAttendanceStatsService statsService;
    private final IndividualAttendanceRecordQueryService recordQueryService;
    private final UploadListingService uploadListingService;
    private final IndividualAttendanceUploadRepository individualAttendanceUploadRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public IndividualAttendanceUploadController(
            IndividualAttendanceUploadService uploadService,
            IndividualAttendanceStatsService statsService,
            IndividualAttendanceRecordQueryService recordQueryService,
            UploadListingService uploadListingService,
            IndividualAttendanceUploadRepository individualAttendanceUploadRepository,
            com.simplify.service.security.AccessScopeService accessScope) {
        this.uploadService = uploadService;
        this.statsService = statsService;
        this.recordQueryService = recordQueryService;
        this.uploadListingService = uploadListingService;
        this.individualAttendanceUploadRepository = individualAttendanceUploadRepository;
        this.accessScope = accessScope;
    }

    @Operation(
            summary = "List individual attendance uploads",
            description = "Optional filters: districtId, academicYearId, quarterCode; newest first."
    )
    @GetMapping("/uploads")
    public ResponseEntity<ApiResponse<List<IndividualAttendanceUpload>>> listUploads(
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false) Integer academicYearId,
            @RequestParam(required = false) String quarterCode) {
        accessScope.requireDistrictAdmin();
        districtId = accessScope.scopeDistrict(districtId);
        List<IndividualAttendanceUpload> list =
                uploadListingService.listIndividualAttendanceUploads(districtId, academicYearId, quarterCode);
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get individual attendance upload by id")
    @GetMapping("/uploads/{id}")
    public ResponseEntity<ApiResponse<IndividualAttendanceUpload>> getUploadById(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        return individualAttendanceUploadRepository.findById(id)
                .map(entity -> {
                    accessScope.scopeDistrict(entity.getDistrictId());
                    return ResponseEntity.ok(ApiResponse.success(entity));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "Individual attendance upload not found")));
    }

    @Operation(
            summary = "List individual attendance records",
            description = """
                    Query params: districtId, academicYearId, and quarterCode (required).
                    Optional campusCode limits rows to students at that campus (via dbo.Students / dbo.Campuses).
                    Optional piaMin and piaMax filter TotalPIA inclusively (either or both); rows with null TotalPIA
                    are excluded when either bound is set.
                    Returns localId, firstName, lastName, totalDaysMembership, totalDaysAbsent, and totalPia.
                    Order: LastName, FirstName, LocalId ascending.
                    """
    )
    @GetMapping("/records")
    public ResponseEntity<ApiResponse<List<IndividualAttendanceRecordItemDto>>> listRecords(
            @RequestParam Integer districtId,
            @RequestParam Integer academicYearId,
            @RequestParam String quarterCode,
            @RequestParam(required = false) String campusCode,
            @RequestParam(required = false) BigDecimal piaMin,
            @RequestParam(required = false) BigDecimal piaMax) {
        accessScope.requireNotTeacher();
        districtId = accessScope.scopeDistrict(districtId);
        campusCode = accessScope.scopeCampusCode(campusCode);
        var err = recordQueryService.validateListRequest(
                districtId, academicYearId, quarterCode, campusCode, piaMin, piaMax);
        if (err.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, err.get()));
        }
        List<IndividualAttendanceRecordItemDto> data = recordQueryService.listRecords(
                districtId, academicYearId, quarterCode, campusCode, piaMin, piaMax);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Individual student attendance score bands",
            description = """
                    JSON body: districtId, academicYearId, and quarterCode (required); optional campusId — when set,
                    rollup is limited to students at that campus.
                    Classifies each student by Total PIA for that quarter (from dbo.IndividualAttendanceRecords).
                    totalNumberOfStudents is the headcount; studentsScoreRed / Yellow / Green are percentages (0–100, two decimals)
                    of that total — red: PIA below 90%; yellow: 90–95% inclusive; green: above 95%.
                    """
    )
    @PostMapping(value = "/student-stats", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<IndividualStudentAttendanceStatsDto>> postStudentStats(
            @Valid @RequestBody IndividualStudentAttendanceStatsRequest request) {

        accessScope.requireNotTeacher();
        Integer districtId = accessScope.scopeDistrict(request.getDistrictId());
        Integer academicYearId = request.getAcademicYearId();
        Integer campusId = accessScope.scopeCampus(request.getCampusId());
        var err = statsService.validateStudentStatsRequest(
                districtId, academicYearId, request.getQuarterCode(), campusId);
        if (err.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, err.get()));
        }
        IndividualStudentAttendanceStatsDto data = statsService.getStudentScoreBuckets(
                districtId, academicYearId, request.getQuarterCode(), campusId);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Individual student attendance score bands by campus",
            description = """
                    JSON body: districtId, academicYearId, and quarterCode (required; same as /student-stats);
                    optional campusId — when set, returns stats for that campus only.
                    For each campus in the district that has individual-attendance rows for that quarter, returns campusId,
                    campusCode, campusName, totalNumberOfStudents, and studentsScoreRed / Yellow / Green (same band rules
                    as district rollup; denominators are per-campus student counts).
                    Campuses with no qualifying students are omitted.
                    """
    )
    @PostMapping(value = "/student-stats/by-campus", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<List<IndividualCampusAttendanceStatsDto>>> postStudentStatsByCampus(
            @Valid @RequestBody IndividualStudentAttendanceStatsRequest request) {

        accessScope.requireNotTeacher();
        Integer districtId = accessScope.scopeDistrict(request.getDistrictId());
        Integer academicYearId = request.getAcademicYearId();
        Integer campusId = accessScope.scopeCampus(request.getCampusId());
        var err = statsService.validateStudentStatsRequest(
                districtId, academicYearId, request.getQuarterCode(), campusId);
        if (err.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, err.get()));
        }
        List<IndividualCampusAttendanceStatsDto> data = statsService.getStudentScoreBucketsByCampus(
                districtId, academicYearId, request.getQuarterCode(), campusId);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Upload individual attendance sheet",
            description = """
                    Multipart form: file (CSV or .xlsx), districtId, academicYearId, quarterCode (e.g. BOY, MOY).
                    Rows are kept only when Local ID matches dbo.Students.LocalId for a campus in that district.
                    Duplicate Local IDs in the file use the first row; extra rows count toward skippedCount.
                    Response includes recordCount (total sheet rows), skippedCount, insertedCount, updatedCount (0 for this flow).
                    When rows are skipped, errorMessage may be JSON:
                    {"missed":[{"localId":"...","name":"...","reason":"..."}],"missedTruncated":0};
                    on total failure also a top-level "reason".
                    Per-row reasons include: Missing Local ID; Duplicate Local ID in file; Student not found in district.
                    Optional uploadedBy (max 50 chars).
                    """
    )
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<IndividualAttendanceUploadResponse>> upload(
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

        IndividualAttendanceUploadRequest request = new IndividualAttendanceUploadRequest();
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
            IndividualAttendanceUploadResponse response = uploadService.upload(file, request);
            if ("Failed".equals(response.getStatus())) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error(400, response.getErrorMessage() != null ? response.getErrorMessage() : "Upload failed", response));
            }
            return ResponseEntity.ok(ApiResponse.success("Individual attendance uploaded", response));
        } catch (IOException e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Upload failed: " + e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Upload failed: " + e.getMessage()));
        }
    }

    @Operation(
            summary = "Delete individual attendance upload",
            description = "Deletes IndividualAttendanceRecords for this upload, then the upload row. Does not delete Students."
    )
    @DeleteMapping("/uploads/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteUpload(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        var upload = individualAttendanceUploadRepository.findById(id).orElse(null);
        if (upload == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(404, "Individual attendance upload not found"));
        }
        accessScope.scopeDistrict(upload.getDistrictId());
        try {
            uploadService.deleteUploadAndAssociatedData(id);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, e.getMessage()));
        }
        return ResponseEntity.ok(ApiResponse.success("Individual attendance upload deleted", null));
    }
}
