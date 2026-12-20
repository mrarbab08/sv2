package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.ccmr.CCMRAcademyMonthlyGradRateDto;
import com.simplify.dto.ccmr.CCMRAcademyMonthlyGradRateRequest;
import com.simplify.dto.ccmr.CCMRDistrictMonthRateDto;
import com.simplify.dto.ccmr.CCMRDistrictMonthlyRatesRequest;
import com.simplify.dto.ccmr.CCMRAcademyStatsItemDto;
import com.simplify.dto.ccmr.CCMRAcademyStatsRequest;
import com.simplify.dto.ccmr.CCMRRecordItemDto;
import com.simplify.dto.ccmr.CCMRSheetUploadRequest;
import com.simplify.dto.ccmr.CCMRSheetUploadResponse;
import com.simplify.entity.CCMRSheetUpload;
import com.simplify.repository.CCMRSheetUploadRepository;
import com.simplify.service.ccmr.CCMRAcademyStatsService;
import com.simplify.service.ccmr.CCMRRecordQueryService;
import com.simplify.service.ccmr.CCMRSheetUploadService;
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
 * CCMR workbook upload and academy-level stats.
 */
@RestController
@RequestMapping("/api/ccmr")
@Tag(name = "CCMR", description = "College, Career, and Military Readiness sheet upload and stats")
public class CCMRSheetUploadController {

    private final CCMRSheetUploadService uploadService;
    private final CCMRAcademyStatsService academyStatsService;
    private final CCMRRecordQueryService recordQueryService;
    private final UploadListingService uploadListingService;
    private final CCMRSheetUploadRepository ccmrSheetUploadRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public CCMRSheetUploadController(
            CCMRSheetUploadService uploadService,
            CCMRAcademyStatsService academyStatsService,
            CCMRRecordQueryService recordQueryService,
            UploadListingService uploadListingService,
            CCMRSheetUploadRepository ccmrSheetUploadRepository,
            com.simplify.service.security.AccessScopeService accessScope) {
        this.uploadService = uploadService;
        this.academyStatsService = academyStatsService;
        this.recordQueryService = recordQueryService;
        this.uploadListingService = uploadListingService;
        this.ccmrSheetUploadRepository = ccmrSheetUploadRepository;
        this.accessScope = accessScope;
    }

    @Operation(
            summary = "List CCMR sheet uploads",
            description = "Optional filters: districtId, academicYearId; newest first."
    )
    @GetMapping("/uploads")
    public ResponseEntity<ApiResponse<List<CCMRSheetUpload>>> listUploads(
            @RequestParam(required = false) Integer districtId,
            @RequestParam(required = false) Integer academicYearId) {
        accessScope.requireDistrictAdmin();
        districtId = accessScope.scopeDistrict(districtId);
        List<CCMRSheetUpload> list = uploadListingService.listCcmrSheetUploads(districtId, academicYearId);
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get CCMR sheet upload by id")
    @GetMapping("/uploads/{id}")
    public ResponseEntity<ApiResponse<CCMRSheetUpload>> getUploadById(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        return ccmrSheetUploadRepository.findById(id)
                .map(entity -> {
                    accessScope.scopeDistrict(entity.getDistrictId());
                    return ResponseEntity.ok(ApiResponse.success(entity));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, "CCMR sheet upload not found")));
    }

    @Operation(
            summary = "List CCMR student records",
            description = """
                    Returns CCMR rows from dbo.CCMRRecords for districtId, academicYearId, and calendarMonth
                    (worksheet tab name, e.g. January). Optional academyCode filters to one academy; omit it
                    to return all academies for that month. Each row includes academyCode, firstName, lastName,
                    localId, campusCode, campusName, gradeCode (from dbo.Students / dbo.Campuses), dateEntered, credits, ccmrMet (CCMRMET column),
                    planA, and planB. Order: AcademyCode, LastName, FirstName, LocalId when academy is omitted;
                    otherwise LastName, FirstName, LocalId.
                    """
    )
    @GetMapping("/records")
    public ResponseEntity<ApiResponse<List<CCMRRecordItemDto>>> listRecords(
            @RequestParam Integer districtId,
            @RequestParam Integer academicYearId,
            @RequestParam String calendarMonth,
            @RequestParam(required = false) String academyCode) {
        accessScope.requireNotTeacher();
        districtId = accessScope.scopeDistrict(districtId);
        var validationError = recordQueryService.validateListRequest(
                districtId, academicYearId, calendarMonth, academyCode);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        List<CCMRRecordItemDto> data = recordQueryService.listRecords(
                districtId, academicYearId, calendarMonth, academyCode);
        String principalCampus = accessScope.scopeCampusCode(null);
        if (principalCampus != null) {
            data = data.stream()
                    .filter(r -> r.getCampusCode() != null
                            && principalCampus.equalsIgnoreCase(r.getCampusCode().trim()))
                    .toList();
        }
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "CCMR stats by academy (school)",
            description = """
                    JSON body: districtId, academicYearId, calendarMonth (current month tab, e.g. January),
                    required credit thresholds: notLikelyCredits, onTrackCredits, likelyCreditsMin, likelyCreditsMax.
                    Returns one row per academy with totalStudent count and percentage buckets:
                    gradRate (credits >= notLikelyCredits), ccmr (count where CCMRMET true),
                    onTrack (credits >= onTrackCredits), likely (likelyCreditsMin <= credits <= likelyCreditsMax),
                    notLikely (credits < notLikelyCredits or null).
                    """
    )
    @PostMapping(value = "/academy-stats", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<List<CCMRAcademyStatsItemDto>>> postAcademyStats(
            @Valid @RequestBody CCMRAcademyStatsRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        var validationError = academyStatsService.validateRequest(request);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        List<CCMRAcademyStatsItemDto> data = academyStatsService.getAcademyStats(request);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "CCMR gradRate by academy for all months",
            description = """
                    JSON body: districtId, academicYearId, and credit thresholds (same as academy-stats except no calendarMonth).
                    Returns one object per academy; each contains months[] with calendarMonth, gradRate
                    (% with credits >= notLikelyCredits), and ccmrRate (% with CCMRMET = 1)
                    for every month tab in dbo.CCMRRecords for that year.
                    """
    )
    @PostMapping(value = "/academy-grad-rate-by-month", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<List<CCMRAcademyMonthlyGradRateDto>>> postAcademyGradRateByMonth(
            @Valid @RequestBody CCMRAcademyMonthlyGradRateRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        var validationError = academyStatsService.validateMonthlyGradRateRequest(request);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        List<CCMRAcademyMonthlyGradRateDto> data = academyStatsService.getAcademyMonthlyGradRates(request);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "District CCMR gradeRate and ccmrRate by month",
            description = """
                    JSON body: districtId, academicYearId, notLikelyCredits; optional calendarMonth (e.g. February).
                    Without calendarMonth: one row per month that has CCMR records for the year.
                    With calendarMonth: only that month (empty array if no records). Each row has gradeRate, month, ccmrRate.
                    """
    )
    @PostMapping(value = "/monthly-rates", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<List<CCMRDistrictMonthRateDto>>> postDistrictMonthlyRates(
            @Valid @RequestBody CCMRDistrictMonthlyRatesRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        var validationError = academyStatsService.validateDistrictMonthlyRatesRequest(request);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        List<CCMRDistrictMonthRateDto> data = academyStatsService.getDistrictMonthlyRates(request);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Upload CCMR workbook",
            description = """
                    Multipart form: file (.xlsx), districtId, academicYearId, optional uploadedBy.
                    Each worksheet is a month (sheet name → CalendarMonth). Header row 1; data from row 2.
                    Required column: Local ID. Optional: Academy, Credits, CCMR MET, Plan A/B, etc.
                    Rows are inserted only when Local ID exists in dbo.Students for the district and student grade is 9 or higher.
                    Invalid academy codes are skipped; skipped rows are stored as JSON in errorMessage.
                    Re-upload upserts on (district, year, localId, calendarMonth).
                    """
    )
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<CCMRSheetUploadResponse>> upload(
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
        if (filename == null || !filename.toLowerCase().endsWith(".xlsx")) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, "File must be Excel (.xlsx) with one tab per month"));
        }

        CCMRSheetUploadRequest request = new CCMRSheetUploadRequest();
        request.setDistrictId(districtId);
        request.setAcademicYearId(academicYearId);
        request.setUploadedBy(uploadedBy);

        var validationError = uploadService.validateRequest(request);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, validationError.get()));
        }

        try {
            CCMRSheetUploadResponse response = uploadService.upload(file, request);
            if ("Failed".equals(response.getStatus())) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error(
                                400,
                                response.getErrorMessage() != null ? response.getErrorMessage() : "Upload failed",
                                response));
            }
            return ResponseEntity.ok(ApiResponse.success("CCMR sheet uploaded", response));
        } catch (IOException e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Upload failed: " + e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Upload failed: " + e.getMessage()));
        }
    }

    @Operation(
            summary = "Delete CCMR sheet upload",
            description = "Deletes CCMRRecords for this upload, then the upload row. Does not delete Students or other sheets."
    )
    @DeleteMapping("/uploads/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteUpload(@PathVariable Integer id) {
        accessScope.requireDistrictAdmin();
        var upload = ccmrSheetUploadRepository.findById(id).orElse(null);
        if (upload == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(404, "CCMR sheet upload not found"));
        }
        accessScope.scopeDistrict(upload.getDistrictId());
        try {
            uploadService.deleteUploadAndAssociatedData(id);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, e.getMessage()));
        }
        return ResponseEntity.ok(ApiResponse.success("CCMR sheet upload deleted", null));
    }
}
