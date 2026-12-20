package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.mobility.StudentQuarterMobilityRequest;
import com.simplify.dto.mobility.StudentQuarterMobilityResponse;
import com.simplify.service.mobility.StudentMobilityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/student-mobility")
@Tag(name = "Student Mobility", description = "Incoming / outgoing / total students vs previous quarter")
public class StudentMobilityController {

    private final StudentMobilityService studentMobilityService;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public StudentMobilityController(StudentMobilityService studentMobilityService,
                                     com.simplify.service.security.AccessScopeService accessScope) {
        this.studentMobilityService = studentMobilityService;
        this.accessScope = accessScope;
    }

    @Operation(
            summary = "Compare students to previous quarter",
            description = """
                    Returns totalStudents (distinct LocalIds in the requested quarter from StudentGrowthRecords),
                    plus incomingStudents / outgoingStudents / retainedStudents / netChange vs the previous
                    district quarter (by DistrictQuarters.SortOrder) in the same academic year.
                    Optional campusCode scopes the comparison to one campus.
                    When the requested quarter is the first (no previous), comparisonAvailable is false and
                    mobility counts are null; totalStudents is still returned.
                    """)
    @PostMapping("/quarter-comparison")
    public ResponseEntity<ApiResponse<StudentQuarterMobilityResponse>> quarterComparison(
            @Valid @RequestBody StudentQuarterMobilityRequest request) {
        accessScope.requireNotTeacher();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        request.setCampusCode(accessScope.scopeCampusCode(request.getCampusCode()));
        try {
            return ResponseEntity.ok(ApiResponse.success(
                    studentMobilityService.compareToPreviousQuarter(request)));
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body(ApiResponse.error(e.getStatusCode().value(), e.getReason()));
        }
    }
}
