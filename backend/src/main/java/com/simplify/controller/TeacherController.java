package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.teacher.TeacherScopeRequest;
import com.simplify.dto.teacher.TeacherSummaryDto;
import com.simplify.dto.teacher.TopTeacherItemDto;
import com.simplify.dto.teacher.TopTeachersRequest;
import com.simplify.service.teacher.TeacherScopeService;
import com.simplify.service.teacher.TopTeachersService;import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/teachers")
@Tag(name = "Teachers", description = "Teacher lookup, rankings, and scope queries")
public class TeacherController {

    @org.springframework.beans.factory.annotation.Autowired
    private com.simplify.service.security.AccessScopeService accessScope;

    private final TeacherScopeService teacherScopeService;
    private final TopTeachersService topTeachersService;

    public TeacherController(TeacherScopeService teacherScopeService, TopTeachersService topTeachersService) {
        this.teacherScopeService = teacherScopeService;
        this.topTeachersService = topTeachersService;
    }

    @Operation(
            summary = "List teachers for a campus",
            description = """
                    Query params: districtId, campusCode.
                    Returns distinct teachers from dbo.StudentGrowthRecords for that campus (all years and quarters).
                    Each item includes teacherId, teacherIdExternal (sheet Instructor ID), firstName, and lastName from dbo.Teachers when matched.
                    Ordered by teacher name.
                    """
    )
    @GetMapping("/by-campus")
    public ResponseEntity<ApiResponse<List<TeacherSummaryDto>>> findByCampus(
            @RequestParam Integer districtId,
            @RequestParam String campusCode) {
        accessScope.requireNotTeacher();
        districtId = accessScope.scopeDistrict(districtId);
        campusCode = accessScope.scopeCampusCode(campusCode);
        var validationError = teacherScopeService.validateCampusRequest(districtId, campusCode);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        List<TeacherSummaryDto> data = teacherScopeService.findTeachersByCampus(districtId, campusCode);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "List teachers for a class scope",
            description = """
                    JSON body: districtId, academicYearId, and campusCode (required).
                    Optional quarterCode, gradeCode, and subjectCode filter dbo.StudentGrowthRecords for that scope.
                    Returns distinct teachers with teacherId, teacherIdExternal (sheet Instructor ID),
                    firstName, and lastName from dbo.Teachers when matched.
                    Ordered by teacher name.
                    """
    )
    @PostMapping(value = "/by-scope", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<List<TeacherSummaryDto>>> findByScope(
            @Valid @RequestBody TeacherScopeRequest request) {
        accessScope.requireNotTeacher();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        request.setCampusCode(accessScope.scopeCampusCode(request.getCampusCode()));
        var validationError = teacherScopeService.validateRequest(request);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        List<TeacherSummaryDto> data = teacherScopeService.findTeachersByScope(request);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Top teachers by T-TESS average score",
            description = """
                    JSON body: districtId and academicYearId (required).
                    Optional top (default 5, max 100) controls how many teachers are returned.
                    Optional campusCategoryCode (e.g. ES, MS, ECA) limits results to teachers with assessment
                    records at campuses in that category.
                    Optional gradeCode and subjectCode accept arrays (e.g. [\"4\",\"5\"], [\"ENG1\",\"ENG2\"]) and filter with SQL IN.
                    Teachers are sourced only from dbo.TeacherAssessmentRecords, ranked by average AverageScore
                    per teacher and subject for the district and year.
                    Returns rank, teacher identifiers, name, subject (full name from dbo.Subjects when available), and averageScore.
                    """
    )
    @PostMapping(value = "/top", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<List<TopTeacherItemDto>>> findTopTeachers(
            @Valid @RequestBody TopTeachersRequest request) {
        accessScope.requireFeature(com.simplify.service.security.AccessScopeService.Feature.TTESS);
        accessScope.requireNotTeacher();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        String campusCode = accessScope.scopeCampusCode(null);
        var validationError = topTeachersService.validateRequest(request);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        List<TopTeacherItemDto> data = topTeachersService.findTopTeachers(request, campusCode);
        return ResponseEntity.ok(ApiResponse.success(data));
    }
}
