package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.attendance.CampusAttendanceUploadResponse;
import com.simplify.dto.attendance.CampusDailyAttendanceItemDto;
import com.simplify.dto.attendance.CampusWiseAttendanceStatDto;
import com.simplify.dto.attendance.DistrictAttendanceSummaryDto;
import com.simplify.dto.attendance.LowestAdaCampusSnapshotDto;
import com.simplify.dto.attendance.LowestAdaThreeDaysRequest;
import com.simplify.dto.attendance.MonthlyAttendanceStatDto;
import com.simplify.dto.attendance.MonthlyAttendanceStatsRequest;
import com.simplify.entity.CampusAttendanceUpload;
import com.simplify.repository.CampusAttendanceUploadRepository;
import com.simplify.service.attendance.CampusAttendanceImportService;
import com.simplify.service.attendance.CampusAttendanceStatsService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Weekly district campus attendance workbook: multiple worksheets, each named with a {@code CampusCode}.
 * Row 6 = headers, row 7+ = daily rows per campus.
 */
@RestController
@RequestMapping("/api/campus-attendance")
@Tag(name = "Campus Attendance", description = "Upload (Rule 5), district summary, monthly stats, campus category ADA, campus-wise stats, lowest ADA")
public class CampusAttendanceUploadController {

    private final CampusAttendanceImportService importService;
    private final CampusAttendanceStatsService statsService;
    private final UploadListingService uploadListingService;
    private final CampusAttendanceUploadRepository campusAttendanceUploadRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public CampusAttendanceUploadController(
            CampusAttendanceImportService importService,
            CampusAttendanceStatsService statsService,
            UploadListingService uploadListingService,
            CampusAttendanceUploadRepository campusAttendanceUploadRepository,
            com.simplify.service.security.AccessScopeService accessScope) {
        this.importService = importService;
        this.statsService = statsService;
        this.uploadListingService = uploadListingService;
        this.campusAttendanceUploadRepository = campusAttendanceUploadRepository;
        this.accessScope = accessScope;
    }

    @Operation(
            summary = "List campus attendance uploads",
            description = "Optional filters: districtId, academicYearId; newest first."
    )
    @GetMapping("/uploads")
    public ResponseEntity<ApiResponse<List<CampusAttendanceUpload>>> listUploads(
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false) Integer academicYearId) {
        accessScope.requireDistrictAdmin();
        districtId = accessScope.scopeDistrict(districtId);
        List<CampusAttendanceUpload> list =
                uploadListingService.listCampusAttendanceUploads(districtId, academicYearId);
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get campus attendance upload by id")
    @GetMapping("/uploads/{id}")
    public ResponseEntity<ApiResponse<CampusAttendanceUpload>> getUploadById(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        return campusAttendanceUploadRepository.findById(id)
                .map(entity -> {
                    accessScope.scopeDistrict(entity.getDistrictId());
                    return ResponseEntity.ok(ApiResponse.success(entity));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "Campus attendance upload not found")));
    }

    @Operation(
            summary = "List daily campus attendance records",
            description = """
                    Query params: districtId, academicYearId, and campusCode (required).
                    Returns dbo.CampusDailyAttendance rows for that campus ordered by attendanceDate ascending.
                    Each item includes attendanceDate, campusAda, enrollment, absentCount, estimatedMissed,
                    absGoal, and studentsAbsent.
                    """
    )
    @GetMapping("/records")
    public ResponseEntity<ApiResponse<List<CampusDailyAttendanceItemDto>>> listDailyRecords(
            @RequestParam Integer districtId,
            @RequestParam Integer academicYearId,
            @RequestParam String campusCode) {
        accessScope.requireNotTeacher();
        districtId = accessScope.scopeDistrict(districtId);
        campusCode = accessScope.scopeCampusCode(campusCode);
        var err = statsService.validateDailyRecordsRequest(districtId, academicYearId, campusCode);
        if (err.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, err.get()));
        }
        List<CampusDailyAttendanceItemDto> data =
                statsService.listDailyRecords(districtId, academicYearId, campusCode);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Monthly campus attendance stats (POST)",
            description = """
                    JSON body: districtId, academicYearId; optional campusId — when set, aggregates only that campus.
                    Aggregates dbo.CampusDailyAttendance for the district and academic year:
                    sums EstimatedMissed per calendar month (within the academic year start/end dates),
                    and averages CampusADA per month. Months with no rows are omitted.
                    """
    )
    @PostMapping(value = "/monthly-stats", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<List<MonthlyAttendanceStatDto>>> postMonthlyStats(
            @Valid @RequestBody MonthlyAttendanceStatsRequest request) {

        accessScope.requireNotTeacher();
        Integer districtId = accessScope.scopeDistrict(request.getDistrictId());
        Integer academicYearId = request.getAcademicYearId();
        Integer campusId = accessScope.scopeCampus(request.getCampusId());
        var err = statsService.validateMonthlyStatsRequest(districtId, academicYearId, campusId);
        if (err.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, err.get()));
        }
        List<MonthlyAttendanceStatDto> data = statsService.getMonthlyStats(districtId, academicYearId, campusId);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "ADA attendance summary (POST)",
            description = """
                    JSON body: districtId, academicYearId; optional campusId — when set, summary is for that campus only.
                    allAda: chronological average CampusADA per calendar month (same basis as monthly-stats).
                    totalStudents: average Enrollment over all campus-day rows in that window (rounded).
                    noStudentAbsents: average AbsentCount over those rows (rounded).
                    averageAdaPct: mean CampusADA over all rows, rounded to 2 decimal places.
                    """
    )
    @PostMapping(value = "/ada-summary", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<DistrictAttendanceSummaryDto>> postDistrictAttendanceSummary(
            @Valid @RequestBody MonthlyAttendanceStatsRequest request) {

        accessScope.requireNotTeacher();
        Integer districtId = accessScope.scopeDistrict(request.getDistrictId());
        Integer academicYearId = request.getAcademicYearId();
        Integer campusId = accessScope.scopeCampus(request.getCampusId());
        var err = statsService.validateMonthlyStatsRequest(districtId, academicYearId, campusId);
        if (err.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, err.get()));
        }
        DistrictAttendanceSummaryDto data =
                statsService.getDistrictAttendanceSummary(districtId, academicYearId, campusId);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Campus-wise attendance stats (POST)",
            description = """
                    JSON body: districtId, academicYearId; optional campusId — when set, returns stats for that campus only.
                    Per campus code within the academic year: sum of AbsentCount as numberStudentAbsent,
                    sum of EstimatedMissed as estimatedMissedFinance, average CampusADA as averageAdaPct.
                    campusName is the campus code (e.g. 9K, NMS) to match sheet-style labels.
                    """
    )
    @PostMapping(value = "/campus-wise-stats", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<List<CampusWiseAttendanceStatDto>>> postCampusWiseStats(
            @Valid @RequestBody MonthlyAttendanceStatsRequest request) {

        accessScope.requireNotTeacher();
        Integer districtId = accessScope.scopeDistrict(request.getDistrictId());
        Integer academicYearId = request.getAcademicYearId();
        Integer campusId = accessScope.scopeCampus(request.getCampusId());
        var err = statsService.validateMonthlyStatsRequest(districtId, academicYearId, campusId);
        if (err.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, err.get()));
        }
        List<CampusWiseAttendanceStatDto> data =
                statsService.getCampusWiseStats(districtId, academicYearId, campusId);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Campus category monthly average ADA (POST)",
            description = """
                    JSON body: districtId, academicYearId; optional campusId — when set, only that campus's rows are included.
                    Averages CampusDailyAttendance.CampusADA per calendar month within the academic year,
                    grouped by campus category (via dbo.Campuses matched on district and campus code, case-insensitive).
                    Response data is a map: keys are category display names compacted (e.g. HIGH SCHOOL → HIGHSCHOOL);
                    each value is a chronological array of average ADA numbers for that category (one entry per month
                    that has data). Categories with no matching rows are omitted.
                    """
    )
    @PostMapping(value = "/campus-category-ada", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<Map<String, List<Double>>>> postCampusCategoryMonthlyAda(
            @Valid @RequestBody MonthlyAttendanceStatsRequest request) {

        accessScope.requireNotTeacher();
        Integer districtId = accessScope.scopeDistrict(request.getDistrictId());
        Integer academicYearId = request.getAcademicYearId();
        Integer campusId = accessScope.scopeCampus(request.getCampusId());
        var err = statsService.validateMonthlyStatsRequest(districtId, academicYearId, campusId);
        if (err.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, err.get()));
        }
        Map<String, List<Double>> data =
                statsService.getCampusCategoryWiseMonthlyAda(districtId, academicYearId, campusId);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Three lowest CampusADA rows in a month (POST)",
            description = """
                    JSON body: districtId, academicYearId, month (English name, e.g. january or January);
                    optional campusCode — when present, only that campus (case-insensitive) is included.
                    Month is matched by calendar month number only (AttendanceDate month = January … December);
                    academic year start/end dates are not applied to this query.
                    Returns up to three dbo.CampusDailyAttendance rows with the lowest CampusADA (non-null only;
                    ties: later AttendanceDate, then CampusCode).
                    Each item: campusCode, enrollment, campusAdaPct, noOfStudentAbsent (AbsentCount), lowestAdaDayWeekday.
                    """
    )
    @PostMapping(value = "/lowest-ada-three-days", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<List<LowestAdaCampusSnapshotDto>>> postLowestAdaThreeDays(
            @Valid @RequestBody LowestAdaThreeDaysRequest request) {

        accessScope.requireNotTeacher();
        Integer districtId = accessScope.scopeDistrict(request.getDistrictId());
        Integer academicYearId = request.getAcademicYearId();
        request.setCampusCode(accessScope.scopeCampusCode(request.getCampusCode()));
        var err = statsService.validateLowestAdaThreeDaysRequest(
                districtId, academicYearId, request.getMonth(), request.getCampusCode());
        if (err.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, err.get()));
        }
        List<LowestAdaCampusSnapshotDto> data = statsService.getLowestAdaThreeDays(
                districtId, academicYearId, request.getMonth(), request.getCampusCode());
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Upload campus daily attendance Excel",
            description = """
                    Accepts .xlsx with one sheet per campus (sheet name = CampusCode for that district).
                    Header row is Excel row 6; data starts at row 7.
                    districtGoal defaults to 95 (0–100, percent) if omitted; AbsGoal = enrollment − enrollment×(districtGoal/100).
                    estimatedDollarsPerStudent defaults to 55.00 if omitted; EstimatedMissed = AbsentCount × that value.
                    StudentsAbsent = AbsGoal − AbsentCount (not read from the sheet).
                    Rows whose district, academic year, campus code, and attendance date already exist are skipped (nothing is deleted).
                    """
    )
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<CampusAttendanceUploadResponse>> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("districtId") Integer districtId,
            @RequestParam("academicYearId") Integer academicYearId,
            @RequestParam(value = "districtGoal", defaultValue = "95") BigDecimal districtGoal,
            @RequestParam(value = "estimatedDollarsPerStudent", defaultValue = "55.00") BigDecimal estimatedDollarsPerStudent,
            @RequestParam(value = "uploadedBy", required = false) String uploadedBy) {

        accessScope.requireDistrictAdmin();
        districtId = accessScope.scopeDistrict(districtId);
        if (file.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, "File is required and must not be empty"));
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase().endsWith(".xlsx")) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, "File must be Excel (.xlsx)"));
        }

        var validationError = importService.validateRequest(districtId, academicYearId, districtGoal, estimatedDollarsPerStudent);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, validationError.get()));
        }

        try {
            CampusAttendanceUploadResponse response = importService.importWorkbook(
                    file, districtId, academicYearId, districtGoal, estimatedDollarsPerStudent, uploadedBy);
            if ("Failed".equals(response.getStatus())) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error(400, response.getErrorMessage() != null ? response.getErrorMessage() : "Upload failed", response));
            }
            return ResponseEntity.ok(ApiResponse.success("Campus attendance imported", response));
        } catch (IOException e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Upload failed: " + e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Upload failed: " + e.getMessage()));
        }
    }

    @Operation(
            summary = "Delete campus attendance upload",
            description = "Deletes CampusDailyAttendance rows for this upload, then the upload row. Does not affect other modules."
    )
    @DeleteMapping("/uploads/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteUpload(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        var upload = campusAttendanceUploadRepository.findById(id).orElse(null);
        if (upload == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(404, "Campus attendance upload not found"));
        }
        accessScope.scopeDistrict(upload.getDistrictId());
        try {
            importService.deleteUploadAndAssociatedData(id);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, e.getMessage()));
        }
        return ResponseEntity.ok(ApiResponse.success("Campus attendance upload deleted", null));
    }
}
