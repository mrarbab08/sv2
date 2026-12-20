package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.entity.State;
import com.simplify.repository.StateRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/states")
@Tag(name = "States", description = "USA states reference data")
public class StateController {

    private final StateRepository stateRepository;
    private final com.simplify.service.security.AccessScopeService accessScope;

    public StateController(StateRepository stateRepository,
                           com.simplify.service.security.AccessScopeService accessScope) {
        this.stateRepository = stateRepository;
        this.accessScope = accessScope;
    }

    @Operation(summary = "List states", description = "Get all states, optionally active only, ordered by state code.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<State>>> list(
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {
        List<State> list = activeOnly
                ? stateRepository.findByIsActiveTrueOrderByStateCodeAsc()
                : stateRepository.findAllByOrderByStateCodeAsc();
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    @Operation(summary = "Get state by ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<State>> getById(@PathVariable Integer id) {
        return stateRepository.findById(id)
                .map(s -> ResponseEntity.ok(ApiResponse.success(s)))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "State not found")));
    }

    @Operation(summary = "Create state")
    @PostMapping
    public ResponseEntity<ApiResponse<State>> create(@Valid @RequestBody StateRequest request) {
        accessScope.requireSuperAdmin();
        if (stateRepository.existsByStateCode(request.getStateCode())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "State code already exists: " + request.getStateCode()));
        }
        State state = new State();
        state.setStateCode(request.getStateCode());
        state.setStateName(request.getStateName());
        if (request.getIsActive() != null) state.setIsActive(request.getIsActive());
        if (request.getCreatedBy() != null && !request.getCreatedBy().isBlank())
            state.setCreatedBy(trimMax(request.getCreatedBy(), 50));
        if (request.getUpdatedBy() != null && !request.getUpdatedBy().isBlank())
            state.setUpdatedBy(trimMax(request.getUpdatedBy(), 50));
        state = stateRepository.save(state);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(201, "State created", state));
    }

    @Operation(summary = "Update state")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<State>> update(@PathVariable Integer id, @Valid @RequestBody StateRequest request) {
        accessScope.requireSuperAdmin();
        return stateRepository.findById(id)
                .map(state -> {
                    state.setStateCode(request.getStateCode());
                    state.setStateName(request.getStateName());
                    if (request.getIsActive() != null) state.setIsActive(request.getIsActive());
                    if (request.getCreatedBy() != null && !request.getCreatedBy().isBlank())
                        state.setCreatedBy(trimMax(request.getCreatedBy(), 50));
                    if (request.getUpdatedBy() != null && !request.getUpdatedBy().isBlank())
                        state.setUpdatedBy(trimMax(request.getUpdatedBy(), 50));
                    state = stateRepository.save(state);
                    return ResponseEntity.ok(ApiResponse.success("State updated", state));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(404, "State not found")));
    }

    private static String trimMax(String value, int max) {
        String t = value.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    public static class StateRequest {
        @NotBlank
        @Size(max = 2)
        private String stateCode;
        @NotBlank
        @Size(max = 100)
        private String stateName;
        private Boolean isActive = true;
        /** Optional. Who created this record. Max 50 chars. */
        private String createdBy;
        /** Optional. Who last updated this record. Max 50 chars. */
        private String updatedBy;

        public String getStateCode() { return stateCode; }
        public void setStateCode(String stateCode) { this.stateCode = stateCode; }
        public String getStateName() { return stateName; }
        public void setStateName(String stateName) { this.stateName = stateName; }
        public Boolean getIsActive() { return isActive; }
        public void setIsActive(Boolean isActive) { this.isActive = isActive; }
        public String getCreatedBy() { return createdBy; }
        public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
        public String getUpdatedBy() { return updatedBy; }
        public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    }
}
