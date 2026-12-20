package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.subject.DistrictSubjectItemDto;
import com.simplify.dto.subject.DistrictSubjectSyncRequest;
import com.simplify.dto.subject.DistrictSubjectSyncResultDto;
import com.simplify.service.subject.DistrictSubjectService;
import com.simplify.service.subject.InvalidSubjectIdsException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/district-subjects")
@Tag(name = "District Subjects", description = "Associate subjects from the global catalog with a district")
public class DistrictSubjectController {

    private final DistrictSubjectService districtSubjectService;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public DistrictSubjectController(DistrictSubjectService districtSubjectService,
                                     com.simplify.service.security.AccessScopeService accessScope) {
        this.districtSubjectService = districtSubjectService;
        this.accessScope = accessScope;
    }

    @Operation(
            summary = "List district subject associations",
            description = """
                    Returns subjects linked to the given district from dbo.DistrictSubjects,
                    ordered by subject name. Use activeOnly=true to return only active links
                    where both the link and the catalog subject are active.
                    """)
    @GetMapping
    public ResponseEntity<ApiResponse<List<DistrictSubjectItemDto>>> list(
            @RequestParam Integer districtId,
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {
        districtId = accessScope.scopeDistrict(districtId);
        List<DistrictSubjectItemDto> items = districtSubjectService.listForDistrict(districtId, activeOnly);
        if (items == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(404, "District not found: " + districtId));
        }
        return ResponseEntity.ok(ApiResponse.success(items));
    }

    @Operation(
            summary = "Sync district subjects",
            description = """
                    Replaces the district's subject associations with the provided subjectIds list.
                    Adds missing links, removes links not in the list, and reactivates inactive links
                    that are included again. Pass an empty subjectIds array to remove all associations.
                    """)
    @PutMapping("/sync")
    public ResponseEntity<?> sync(
            @Valid @RequestBody DistrictSubjectSyncRequest request) {
        accessScope.requireDistrictAdmin();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        try {
            DistrictSubjectSyncResultDto result = districtSubjectService.sync(request);
            return ResponseEntity.ok(ApiResponse.success("District subjects synced", result));
        } catch (InvalidSubjectIdsException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "One or more subject IDs were not found",
                            Map.of("missingSubjectIds", ex.getMissingSubjectIds())));
        } catch (IllegalArgumentException ex) {
            String message = ex.getMessage();
            if (message != null && message.startsWith("District not found:")) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error(404, message));
            }
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, message != null ? message : "Invalid request"));
        }
    }
}
