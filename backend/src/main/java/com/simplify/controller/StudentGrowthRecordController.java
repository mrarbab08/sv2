package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.growth.StudentGrowthRecordByTeacherRequest;
import com.simplify.dto.growth.StudentGrowthRecordListResponse;
import com.simplify.dto.growth.StudentGrowthRecordPageResponse;
import com.simplify.service.growth.StudentGrowthRecordQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/student-growth-records")
@Tag(name = "Student Growth Records", description = "Paginated list of dbo.StudentGrowthRecords")
public class StudentGrowthRecordController {

    private final StudentGrowthRecordQueryService queryService;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public StudentGrowthRecordController(StudentGrowthRecordQueryService queryService,
                                         com.simplify.service.security.AccessScopeService accessScope) {
        this.queryService = queryService;
        this.accessScope = accessScope;
    }

    @Operation(
            summary = "List student growth records (paginated)",
            description = """
                    Returns a page of rows from dbo.StudentGrowthRecords for districtId, academicYearId, and quarterCode.
                    Each record includes quarterScoreProgression: all consecutive quarter pairs for the district year
                    (ordered by dbo.DistrictQuarters.SortOrder), with earlier/later QuarterScore values when present.
                    Page quarterSequence lists district quarters in that order. Matched on localId, campusCode,
                    subjectCode, and testLang within the academic year.
                    Order: StudentGrowthRecordId ascending. Query params: offset (0-based row skip), limit (page size, max 100).
                    Optional filters: campusCode, gradeCode, subjectCode; teacherId (sheet Instructor ID, same as
                    dbo.StudentGrowthRecords.TeacherId / dbo.Teachers.TeacherIdExternal); specialEducation and
                    economicDisadvantage (boolean, dbo.Students); emergentBilingual, ethnicity (dbo.Students);
                    testLanguage (dbo.StudentGrowthRecords.TestLang). Same semantics as growth metrics APIs.
                    """
    )
    @GetMapping
    public ResponseEntity<ApiResponse<StudentGrowthRecordPageResponse>> list(
            @RequestParam Integer districtId,
            @RequestParam Integer academicYearId,
            @RequestParam String quarterCode,
            @RequestParam Integer offset,
            @RequestParam Integer limit,
            @RequestParam(required = false) String campusCode,
            @RequestParam(required = false) String gradeCode,
            @RequestParam(required = false) String subjectCode,
            @RequestParam(required = false) String teacherId,
            @RequestParam(required = false) Boolean specialEducation,
            @RequestParam(required = false) Boolean economicDisadvantage,
            @RequestParam(required = false) String emergentBilingual,
            @RequestParam(required = false) String ethnicity,
            @RequestParam(required = false) String testLanguage) {
        districtId = accessScope.scopeDistrict(districtId);
        campusCode = accessScope.scopeCampusCode(campusCode);
        var scope = accessScope.current();
        if (scope.isTeacher()) {
            // A teacher only ever reads their own students, whatever filter was sent.
            teacherId = scope.teacherExternalId();
            if (teacherId == null || teacherId.isBlank()) {
                return ResponseEntity.status(403).body(ApiResponse.error(403,
                        "Your teacher account is not linked to a teacher record."));
            }
        }
        var requestError = queryService.validateListRequest(districtId, academicYearId, quarterCode);
        if (requestError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, requestError.get()));
        }
        var filterError = queryService.validateOptionalFilters(districtId, campusCode);
        if (filterError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, filterError.get()));
        }
        var paginationError = queryService.validatePagination(offset, limit);
        if (paginationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, paginationError.get()));
        }
        StudentGrowthRecordPageResponse page = queryService.listRecords(
                districtId, academicYearId, quarterCode, offset, limit,
                campusCode, gradeCode, subjectCode, teacherId,
                specialEducation, economicDisadvantage, emergentBilingual, ethnicity, testLanguage);
        return ResponseEntity.ok(ApiResponse.success(page));
    }

    @Operation(
            summary = "List student growth records for a campus teacher (no pagination)",
            description = """
                    Returns all dbo.StudentGrowthRecords for districtId, academicYearId, quarterCode, campusCode,
                    and teacherId (dbo.Teachers.TeacherId, resolved to sheet TeacherId via TeacherIdExternal).
                    Same record shape and quarterScoreProgression as the paginated list endpoint.
                    Required: campusCode, teacherId.
                    Optional gradeCode and subjectCode accept arrays (e.g. ["4","5"], ["MATH","RLA"]) and filter with SQL IN.
                    Optional specialEducation, economicDisadvantage, emergentBilingual, ethnicity, and testLanguage
                    use the same semantics as other growth APIs.
                    """
    )
    @PostMapping("/by-teacher")
    public ResponseEntity<ApiResponse<StudentGrowthRecordListResponse>> listByTeacher(
            @Valid @RequestBody StudentGrowthRecordByTeacherRequest request) {
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        request.setCampusCode(accessScope.scopeCampusCode(request.getCampusCode()));
        accessScope.requireTeacherSelf(request.getTeacherId());
        var requestError = queryService.validateListRequest(
                request.getDistrictId(), request.getAcademicYearId(), request.getQuarterCode());
        if (requestError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, requestError.get()));
        }
        var scopeError = queryService.validateTeacherCampusScope(
                request.getDistrictId(), request.getCampusCode(), request.getTeacherId());
        if (scopeError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, scopeError.get()));
        }
        StudentGrowthRecordListResponse response = queryService.listRecordsForTeacher(request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
