package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.dashboard.DistrictOverallPercentagesRequest;
import com.simplify.dto.dashboard.DistrictOverallPercentagesResponse;
import com.simplify.service.dashboard.DistrictOverallPercentagesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@Tag(name = "Dashboard", description = "District-wide headline KPI percentages")
public class DashboardController {

    @org.springframework.beans.factory.annotation.Autowired
    private com.simplify.service.security.AccessScopeService accessScope;

    private final DistrictOverallPercentagesService overallPercentagesService;

    public DashboardController(DistrictOverallPercentagesService overallPercentagesService) {
        this.overallPercentagesService = overallPercentagesService;
    }

    @Operation(
            summary = "District overall percentages",
            description = """
                    Returns district-wide headline percentages for dashboard KPIs:
                    ccmrRate (% of CCMR students with CCMRMET = true),
                    graduationRate (% with credits >= notLikelyCredits),
                    and teachers (district average T-TESS AverageScore for the academic year).
                    All values are 0–100 with two decimal places.
                    Optional calendarMonth selects the CCMR month tab; when omitted, the latest month with CCMR data is used.
                    """
    )
    @PostMapping(value = "/overall-percentages", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<DistrictOverallPercentagesResponse>> getOverallPercentages(
            @Valid @RequestBody DistrictOverallPercentagesRequest request) {
        accessScope.requireNotTeacher();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        request.setCampusCode(accessScope.scopeCampusCode(request.getCampusCode()));
        var validationError = overallPercentagesService.validateRequest(request);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        DistrictOverallPercentagesResponse data = overallPercentagesService.getOverallPercentages(request);
        return ResponseEntity.ok(ApiResponse.success(data));
    }
}
