package com.simplify.controller;

import com.simplify.dto.ApiResponse;
import com.simplify.dto.campus.CampusCategoryGrowthMetricsResponse;
import com.simplify.dto.campus.CampusGrowthMetricsRequest;
import com.simplify.dto.campus.CampusGrowthMetricsResponse;
import com.simplify.dto.campus.CampusTeacherGrowthMetricsRequest;
import com.simplify.dto.campus.CampusTeacherStudentGrowthMetricsRequest;
import com.simplify.dto.campus.CategoryAccountabilityGradeDto;
import com.simplify.dto.campus.GrowthOverallMetricsResponse;
import com.simplify.dto.campus.TeacherGrowthMetricsResponse;
import com.simplify.dto.campus.TeacherStudentGrowthMetricsResponse;
import com.simplify.dto.growth.TopClassroomsRequest;
import com.simplify.dto.growth.TopStudentItemDto;
import com.simplify.dto.growth.TopStudentsRequest;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CampusCategoryRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.GrowthMetricsRepository;
import com.simplify.repository.TeacherRepository;
import com.simplify.service.growth.AccountabilityGradeService;
import com.simplify.service.growth.TopClassroomsService;
import com.simplify.service.growth.TopStudentsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/growth")
@Tag(name = "Growth Metrics", description = "Growth-specific campus metrics APIs")
public class GrowthMetricsController {

    @org.springframework.beans.factory.annotation.Autowired
    private com.simplify.service.security.AccessScopeService accessScope;

    private final GrowthMetricsRepository growthMetricsRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final CampusRepository campusRepository;
    private final CampusCategoryRepository campusCategoryRepository;
    private final TeacherRepository teacherRepository;
    private final TopClassroomsService topClassroomsService;
    private final TopStudentsService topStudentsService;
    private final AccountabilityGradeService accountabilityGradeService;

    public GrowthMetricsController(GrowthMetricsRepository growthMetricsRepository,
                                   DistrictRepository districtRepository,
                                   AcademicYearRepository academicYearRepository,
                                   DistrictQuarterRepository districtQuarterRepository,
                                   CampusRepository campusRepository,
                                   CampusCategoryRepository campusCategoryRepository,
                                   TeacherRepository teacherRepository,
                                   TopClassroomsService topClassroomsService,
                                   TopStudentsService topStudentsService,
                                   AccountabilityGradeService accountabilityGradeService) {
        this.growthMetricsRepository = growthMetricsRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtQuarterRepository = districtQuarterRepository;
        this.campusRepository = campusRepository;
        this.campusCategoryRepository = campusCategoryRepository;
        this.teacherRepository = teacherRepository;
        this.topClassroomsService = topClassroomsService;
        this.topStudentsService = topStudentsService;
        this.accountabilityGradeService = accountabilityGradeService;
    }

    @Operation(summary = "Get campus growth metrics",
            description = "Returns growth metrics for each campus for a given district, academic year, and quarter code (e.g. BOY, MOY). "
                    + "componentScore includes rows that have a Quarter Score even when STAAR is missing; "
                    + "growth still requires both STAAR and Quarter Score. "
                    + "Optional grade and subject accept arrays (e.g. [\"4\",\"5\"], [\"ENG1\",\"ENG2\"]) and filter with SQL IN. "
                    + "Optional campusCategoryId limits results to campuses in that category.")
    @PostMapping("/campus-metrics")
    public ResponseEntity<ApiResponse<List<CampusGrowthMetricsResponse>>> getGrowthMetrics(
            @Valid @RequestBody CampusGrowthMetricsRequest request) {
        String[] quarterHolder = new String[1];
        ResponseEntity<ApiResponse<List<CampusGrowthMetricsResponse>>> validationError = validateRequest(request, quarterHolder);
        if (validationError != null) {
            return validationError;
        }

        accessScope.requireNotTeacher();
        Integer districtId = accessScope.scopeDistrict(request.getDistrictId());
        Integer academicYearId = request.getAcademicYearId();
        String quarterCode = quarterHolder[0];
        Integer campusCategoryId = request.getCampusCategoryId();

        ResponseEntity<ApiResponse<List<CampusGrowthMetricsResponse>>> categoryError =
                validateCampusCategoryId(campusCategoryId);
        if (categoryError != null) {
            return categoryError;
        }

        CodeFilterBind codeFilters = resolveCodeFilters(request.getGrade(), request.getSubject());

        List<CampusGrowthMetricsResponse> response = growthMetricsRepository
                .findGrowthMetricsByDistrictYearAndQuarter(
                        districtId,
                        academicYearId,
                        quarterCode,
                        codeFilters.filterGrades(),
                        codeFilters.grades(),
                        codeFilters.filterSubjects(),
                        codeFilters.subjects(),
                        request.getSpecialEducation(),
                        request.getEconomicDisadvantage(),
                        normalize(request.getEmergentBilingual()),
                        normalize(request.getEthnicity()),
                        normalize(request.getTestLanguage()),
                        campusCategoryId)
                .stream()
                .map(item -> {
                    CampusGrowthMetricsResponse dto = new CampusGrowthMetricsResponse();
                    dto.setCampusId(item.getCampusId());
                    dto.setCampusCode(item.getCampusCode());
                    dto.setCampusName(item.getCampusName());
                    dto.setComponentScore(item.getComponentScore());
                    dto.setGrowth(item.getGrowth());
                    return dto;
                })
                .toList();

        Integer principalCampusId = accessScope.principalCampusIdOrNull();
        if (principalCampusId != null) {
            response = response.stream()
                    .filter(row -> principalCampusId.equals(row.getCampusId()))
                    .toList();
        }

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @Operation(summary = "Get campus category growth metrics",
            description = "Returns component score and growth grouped by campus category for a given district, academic year, and quarter code. "
                    + "componentScore includes rows that have a Quarter Score even when STAAR is missing; "
                    + "growth still requires both STAAR and Quarter Score. "
                    + "Optional grade and subject accept arrays (e.g. [\"4\",\"5\"], [\"ENG1\",\"ENG2\"]) and filter with SQL IN.")
    @PostMapping("/campus-category-metrics")
    public ResponseEntity<ApiResponse<List<CampusCategoryGrowthMetricsResponse>>> getCampusCategoryGrowthMetrics(
            @Valid @RequestBody CampusGrowthMetricsRequest request) {
        String[] quarterHolder = new String[1];
        ResponseEntity<ApiResponse<List<CampusCategoryGrowthMetricsResponse>>> validationError = validateRequest(request, quarterHolder);
        if (validationError != null) {
            return validationError;
        }

        accessScope.requireNotTeacher();
        Integer districtId = accessScope.scopeDistrict(request.getDistrictId());
        Integer academicYearId = request.getAcademicYearId();
        String quarterCode = quarterHolder[0];
        String principalCampus = accessScope.scopeCampusCode(null);

        CodeFilterBind codeFilters = resolveCodeFilters(request.getGrade(), request.getSubject());

        List<CampusCategoryGrowthMetricsResponse> response = growthMetricsRepository
                .findCategoryGrowthMetricsByDistrictYearAndQuarter(
                        districtId,
                        academicYearId,
                        quarterCode,
                        codeFilters.filterGrades(),
                        codeFilters.grades(),
                        codeFilters.filterSubjects(),
                        codeFilters.subjects(),
                        request.getSpecialEducation(),
                        request.getEconomicDisadvantage(),
                        normalize(request.getEmergentBilingual()),
                        normalize(request.getEthnicity()),
                        normalize(request.getTestLanguage()),
                        principalCampus)
                .stream()
                .map(item -> {
                    CampusCategoryGrowthMetricsResponse dto = new CampusCategoryGrowthMetricsResponse();
                    dto.setCampusCategoryId(item.getCampusCategoryId());
                    dto.setCampusCategoryName(item.getCampusCategoryName());
                    dto.setComponentScore(item.getComponentScore());
                    dto.setGrowth(item.getGrowth());
                    return dto;
                })
                .toList();

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @Operation(summary = "Get district overall growth metrics",
            description = "Returns app, meet, master (percentages), CS, growth, and A–F letter grades "
                    + "for the latest upload in the district/year/quarter, with optional demographic filters. "
                    + "CS, app, meet, and master include rows that have a Quarter Score even when STAAR is missing; "
                    + "growth still requires both STAAR and Quarter Score. "
                    + "Optional grade and subject accept arrays (e.g. [\"4\",\"5\"], [\"ENG1\",\"ENG2\"]) and filter with SQL IN. "
                    + "Optional campusCategoryId scopes aggregates to campuses in that category; optional campusCode scopes to one campus; "
                    + "optional teacherId scopes to StudentGrowthRecords for that teacher in the upload. "
                    + "When campusCode or campusCategoryId is set, csGrade/growthGrade use that category's AccountabilityCutPoints. "
                    + "When neither is set, csGrade/growthGrade stay null and gradesByCategory lists CS/growth and A–F per campus category.")
    @PostMapping("/overall-metrics")
    public ResponseEntity<ApiResponse<GrowthOverallMetricsResponse>> getOverallGrowthMetrics(
            @Valid @RequestBody CampusGrowthMetricsRequest request) {
        String[] quarterHolder = new String[1];
        ResponseEntity<ApiResponse<GrowthOverallMetricsResponse>> validationError = validateRequest(request, quarterHolder);
        if (validationError != null) {
            return validationError;
        }

        accessScope.requireNotTeacher();
        Integer districtId = accessScope.scopeDistrict(request.getDistrictId());
        Integer academicYearId = request.getAcademicYearId();
        String quarterCode = quarterHolder[0];
        // A Principal only ever sees their own campus; other roles keep the request as sent.
        request.setCampusCode(accessScope.scopeCampusCode(request.getCampusCode()));
        String campusCodeFilter = normalize(request.getCampusCode());
        Integer campusCategoryId = request.getCampusCategoryId();
        Integer teacherId = request.getTeacherId();

        ResponseEntity<ApiResponse<GrowthOverallMetricsResponse>> scopeError =
                validateOverallMetricsScope(districtId, campusCodeFilter, campusCategoryId, teacherId);
        if (scopeError != null) {
            return scopeError;
        }

        CodeFilterBind codeFilters = resolveCodeFilters(request.getGrade(), request.getSubject());

        Optional<GrowthMetricsRepository.DistrictOverallGrowthProjection> row = growthMetricsRepository
                .findDistrictOverallGrowthMetrics(
                        districtId,
                        academicYearId,
                        quarterCode,
                        codeFilters.filterGrades(),
                        codeFilters.grades(),
                        codeFilters.filterSubjects(),
                        codeFilters.subjects(),
                        request.getSpecialEducation(),
                        request.getEconomicDisadvantage(),
                        normalize(request.getEmergentBilingual()),
                        normalize(request.getEthnicity()),
                        normalize(request.getTestLanguage()),
                        campusCodeFilter,
                        campusCategoryId,
                        teacherId)
                .stream()
                .findFirst();

        GrowthOverallMetricsResponse dto = new GrowthOverallMetricsResponse();
        row.ifPresent(p -> {
            dto.setApp(p.getApp());
            dto.setMeet(p.getMeet());
            dto.setMaster(p.getMaster());
            dto.setCs(p.getCs());
            dto.setGrowth(p.getGrowth());
        });

        Optional<Integer> gradeCategoryId = accountabilityGradeService.resolveCampusCategoryId(
                districtId, campusCodeFilter, campusCategoryId);
        if (gradeCategoryId.isPresent()) {
            Integer categoryId = gradeCategoryId.get();
            dto.setCsGrade(accountabilityGradeService.resolveCsGrade(
                    districtId, categoryId, academicYearId, dto.getCs()));
            dto.setGrowthGrade(accountabilityGradeService.resolveGrowthGrade(
                    districtId, categoryId, academicYearId, dto.getGrowth()));
        } else {
            dto.setGradesByCategory(buildGradesByCategory(
                    districtId,
                    academicYearId,
                    quarterCode,
                    codeFilters,
                    request));
        }

        return ResponseEntity.ok(ApiResponse.success(dto));
    }

    private List<CategoryAccountabilityGradeDto> buildGradesByCategory(
            Integer districtId,
            Integer academicYearId,
            String quarterCode,
            CodeFilterBind codeFilters,
            CampusGrowthMetricsRequest request) {
        return growthMetricsRepository
                .findCategoryGrowthMetricsByDistrictYearAndQuarter(
                        districtId,
                        academicYearId,
                        quarterCode,
                        codeFilters.filterGrades(),
                        codeFilters.grades(),
                        codeFilters.filterSubjects(),
                        codeFilters.subjects(),
                        request.getSpecialEducation(),
                        request.getEconomicDisadvantage(),
                        normalize(request.getEmergentBilingual()),
                        normalize(request.getEthnicity()),
                        normalize(request.getTestLanguage()),
                        normalize(request.getCampusCode()))
                .stream()
                .filter(item -> item.getComponentScore() != null || item.getGrowth() != null)
                .map(item -> {
                    CategoryAccountabilityGradeDto gradeDto = new CategoryAccountabilityGradeDto();
                    gradeDto.setCampusCategoryId(item.getCampusCategoryId());
                    gradeDto.setCategoryCode(item.getCategoryCode());
                    gradeDto.setCategoryName(item.getCampusCategoryName());
                    gradeDto.setCs(item.getComponentScore());
                    gradeDto.setGrowth(item.getGrowth());
                    gradeDto.setCsGrade(accountabilityGradeService.resolveCsGrade(
                            districtId, item.getCampusCategoryId(), academicYearId, item.getComponentScore()));
                    gradeDto.setGrowthGrade(accountabilityGradeService.resolveGrowthGrade(
                            districtId, item.getCampusCategoryId(), academicYearId, item.getGrowth()));
                    return gradeDto;
                })
                .toList();
    }

    @Operation(summary = "Get teacher growth metrics for a campus",
            description = "Returns component score and growth per teacher for the latest growth upload in the district/year/quarter, scoped to one campus. "
                    + "Optional grade and subject accept arrays (e.g. [\"4\",\"5\"], [\"ENG1\",\"ENG2\"]) and filter with SQL IN. "
                    + "Optional specialEducation, economicDisadvantage, emergentBilingual, ethnicity, and testLanguage filter growth rows like other growth APIs.")
    @PostMapping("/campus-teacher-metrics")
    public ResponseEntity<ApiResponse<List<TeacherGrowthMetricsResponse>>> getCampusTeacherGrowthMetrics(
            @Valid @RequestBody CampusTeacherGrowthMetricsRequest request) {
        String[] quarterHolder = new String[1];
        ResponseEntity<ApiResponse<List<TeacherGrowthMetricsResponse>>> ctxError =
                validateGrowthMetricsContext(
                        request.getDistrictId(), request.getAcademicYearId(), request.getQuarterCode(), quarterHolder);
        if (ctxError != null) {
            return ctxError;
        }
        accessScope.requireNotTeacher();
        Integer districtId = accessScope.scopeDistrict(request.getDistrictId());
        String quarterCode = quarterHolder[0];
        String campusCode = normalize(request.getCampusCode());
        campusCode = accessScope.scopeCampusCode(campusCode);
        if (campusRepository.findByDistrictIdAndCampusCode(districtId, campusCode).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "Campus not found in district: " + campusCode));
        }

        CodeFilterBind codeFilters = resolveCodeFilters(request.getGrade(), request.getSubject());

        List<TeacherGrowthMetricsResponse> response = growthMetricsRepository
                .findTeacherGrowthMetricsByCampusAndUpload(
                        districtId,
                        request.getAcademicYearId(),
                        quarterCode,
                        campusCode,
                        codeFilters.filterGrades(),
                        codeFilters.grades(),
                        codeFilters.filterSubjects(),
                        codeFilters.subjects(),
                        request.getSpecialEducation(),
                        request.getEconomicDisadvantage(),
                        normalize(request.getEmergentBilingual()),
                        normalize(request.getEthnicity()),
                        normalize(request.getTestLanguage()))
                .stream()
                .map(item -> {
                    TeacherGrowthMetricsResponse dto = new TeacherGrowthMetricsResponse();
                    dto.setTeacherId(item.getTeacherId());
                    dto.setTeacherIdExternal(item.getTeacherIdExternal());
                    dto.setFirstName(item.getFirstName());
                    dto.setLastName(item.getLastName());
                    dto.setComponentScore(item.getComponentScore());
                    dto.setGrowth(item.getGrowth());
                    return dto;
                })
                .toList();

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @Operation(
            summary = "Get student growth metrics for a campus teacher",
            description = """
                    Same scope as campus-teacher-metrics (districtId, academicYearId, quarterCode, campusCode),
                    plus required teacherId (dbo.Teachers.TeacherId).
                    Returns one row per student (LocalId + grade + subject) taught by that teacher on the latest
                    growth upload, with campusName, studentName, grade, subjectCode, growth, and componentScore.
                    Optional grade and subject accept arrays (e.g. ["4","5"], ["ENG1","ENG2"]) and filter with SQL IN.
                    Optional specialEducation, economicDisadvantage, emergentBilingual, ethnicity,
                    and testLanguage filter growth rows like other growth APIs.
                    """
    )
    @PostMapping("/campus-teacher-student-metrics")
    public ResponseEntity<ApiResponse<List<TeacherStudentGrowthMetricsResponse>>> getCampusTeacherStudentGrowthMetrics(
            @Valid @RequestBody CampusTeacherStudentGrowthMetricsRequest request) {
        String[] quarterHolder = new String[1];
        ResponseEntity<ApiResponse<List<TeacherStudentGrowthMetricsResponse>>> ctxError =
                validateGrowthMetricsContext(
                        request.getDistrictId(), request.getAcademicYearId(), request.getQuarterCode(), quarterHolder);
        if (ctxError != null) {
            return ctxError;
        }
        accessScope.requireNotTeacher();
        Integer districtId = accessScope.scopeDistrict(request.getDistrictId());
        String quarterCode = quarterHolder[0];
        String campusCode = normalize(request.getCampusCode());
        campusCode = accessScope.scopeCampusCode(campusCode);
        if (campusRepository.findByDistrictIdAndCampusCode(districtId, campusCode).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "Campus not found in district: " + campusCode));
        }
        if (teacherRepository.findById(request.getTeacherId()).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "Teacher not found: " + request.getTeacherId()));
        }

        CodeFilterBind codeFilters = resolveCodeFilters(request.getGrade(), request.getSubject());

        List<TeacherStudentGrowthMetricsResponse> response = growthMetricsRepository
                .findStudentGrowthMetricsByCampusTeacherAndUpload(
                        districtId,
                        request.getAcademicYearId(),
                        quarterCode,
                        campusCode,
                        request.getTeacherId(),
                        codeFilters.filterGrades(),
                        codeFilters.grades(),
                        codeFilters.filterSubjects(),
                        codeFilters.subjects(),
                        request.getSpecialEducation(),
                        request.getEconomicDisadvantage(),
                        normalize(request.getEmergentBilingual()),
                        normalize(request.getEthnicity()),
                        normalize(request.getTestLanguage()))
                .stream()
                .map(item -> {
                    TeacherStudentGrowthMetricsResponse dto = new TeacherStudentGrowthMetricsResponse();
                    dto.setCampusName(item.getCampusName());
                    dto.setStudentName(item.getStudentName());
                    dto.setGrade(item.getGrade());
                    dto.setSubjectCode(item.getSubjectCode());
                    dto.setComponentScore(item.getComponentScore());
                    dto.setGrowth(item.getGrowth());
                    return dto;
                })
                .toList();

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @Operation(
            summary = "Top classrooms by growth",
            description = """
                    JSON body: districtId, academicYearId, and quarterCode (required).
                    Optional top (default 5, max 100), campusCategoryCode (category-wide), campusCode (single campus).
                    Optional gradeCode and subjectCode accept arrays (e.g. [\"4\",\"5\"], [\"ENG1\",\"ENG2\"]) and filter with SQL IN.
                    Optional specialEducation, economicDisadvantage, emergentBilingual, ethnicity, and testLanguage
                    filter growth rows like other growth APIs.
                    Send campusCategoryCode to scope by category; send campusCode to scope to one campus (both may be sent;
                    campus must belong to the category). Omit both for district-wide results.
                    A classroom is one teacher + campus + grade + subject on the latest growth upload
                    for that district, year, and quarter. Ranked by average growth (%).
                    Returns teacherId, teacherIdExternal, firstName, lastName, grade, componentScore, and growth.
                    """
    )
    @PostMapping("/top-classrooms")
    public ResponseEntity<ApiResponse<List<TeacherGrowthMetricsResponse>>> getTopClassrooms(
            @Valid @RequestBody TopClassroomsRequest request) {
        accessScope.requireNotTeacher();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        request.setCampusCode(accessScope.scopeCampusCode(request.getCampusCode()));
        String[] quarterHolder = new String[1];
        Optional<String> validationError = topClassroomsService.validateRequest(request, quarterHolder);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        List<TeacherGrowthMetricsResponse> data =
                topClassroomsService.findTopClassrooms(request, quarterHolder[0]);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(
            summary = "Top students by growth",
            description = """
                    JSON body: districtId, academicYearId, quarterCode, and campusCode (required).
                    Optional top (default 5, max 100).
                    Optional gradeCode and subjectCode accept arrays (e.g. [\"4\",\"5\"], [\"ENG1\",\"ENG2\"]) and filter with SQL IN.
                    Optional specialEducation, economicDisadvantage, emergentBilingual, ethnicity, and testLanguage filter growth rows
                    like other growth APIs.
                    Returns campusName, studentName, grade, growth, and componentScore for each student,
                    ranked by average growth (%) on the latest growth upload for the scope.
                    """
    )
    @PostMapping("/top-students")
    public ResponseEntity<ApiResponse<List<TopStudentItemDto>>> getTopStudents(
            @Valid @RequestBody TopStudentsRequest request) {
        accessScope.requireNotTeacher();
        request.setDistrictId(accessScope.scopeDistrict(request.getDistrictId()));
        request.setCampusCode(accessScope.scopeCampusCode(request.getCampusCode()));
        String[] quarterHolder = new String[1];
        Optional<String> validationError = topStudentsService.validateRequest(request, quarterHolder);
        if (validationError.isPresent()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(400, validationError.get()));
        }
        List<TopStudentItemDto> data = topStudentsService.findTopStudents(request, quarterHolder[0]);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    private <T> ResponseEntity<ApiResponse<T>> validateRequest(
            CampusGrowthMetricsRequest request, String[] outCanonicalQuarterCode) {
        return validateGrowthMetricsContext(
                request.getDistrictId(), request.getAcademicYearId(), request.getQuarterCode(), outCanonicalQuarterCode);
    }

    /**
     * Validates district, academic year, and quarter code for the district. On success, sets
     * {@code outCanonicalQuarterCode[0]} to the quarter code as stored in the database.
     */
    private <T> ResponseEntity<ApiResponse<T>> validateGrowthMetricsContext(
            Integer districtId, Integer academicYearId, String quarterCodeRaw, String[] outCanonicalQuarterCode) {
        if (districtRepository.findById(districtId).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "District not found: " + districtId));
        }
        if (academicYearRepository.findById(academicYearId).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "Academic year not found: " + academicYearId));
        }
        String qc = normalize(quarterCodeRaw);
        if (qc == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "Quarter code is required"));
        }
        var districtQuarter = districtQuarterRepository.findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                districtId, academicYearId, qc);
        if (districtQuarter.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "District quarter not found for code: " + qc));
        }
        outCanonicalQuarterCode[0] = districtQuarter.get().getQuarterCode();
        return null;
    }

    private <T> ResponseEntity<ApiResponse<T>> validateCampusCategoryId(Integer campusCategoryId) {
        if (campusCategoryId != null && campusCategoryRepository.findById(campusCategoryId).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "Campus category not found: " + campusCategoryId));
        }
        return null;
    }

    private <T> ResponseEntity<ApiResponse<T>> validateOverallMetricsScope(
            Integer districtId, String campusCode, Integer campusCategoryId, Integer teacherId) {
        if (teacherId != null && teacherRepository.findById(teacherId).isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error(400, "Teacher not found: " + teacherId));
        }
        ResponseEntity<ApiResponse<T>> categoryErr = validateCampusCategoryId(campusCategoryId);
        if (categoryErr != null) {
            return categoryErr;
        }
        if (campusCode != null) {
            var campusOpt = campusRepository.findByDistrictIdAndCampusCode(districtId, campusCode);
            if (campusOpt.isEmpty()) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(ApiResponse.error(400, "Campus not found in district: " + campusCode));
            }
            if (campusCategoryId != null
                    && !campusCategoryId.equals(campusOpt.get().getCampusCategoryId())) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(ApiResponse.error(
                                400,
                                "Campus " + campusCode + " is not in campus category " + campusCategoryId));
            }
        }
        return null;
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record CodeFilterBind(
            int filterGrades,
            List<String> grades,
            int filterSubjects,
            List<String> subjects) {
    }

    private static CodeFilterBind resolveCodeFilters(List<String> grade, List<String> subject) {
        List<String> grades = normalizeCodes(grade);
        List<String> subjects = normalizeCodes(subject);
        int filterGrades = grades != null ? 1 : 0;
        int filterSubjects = subjects != null ? 1 : 0;
        return new CodeFilterBind(
                filterGrades,
                filterGrades == 1 ? grades : List.of(""),
                filterSubjects,
                filterSubjects == 1 ? subjects : List.of(""));
    }

    private static List<String> normalizeCodes(List<String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        List<String> out = values.stream()
                .filter(v -> v != null && !v.trim().isEmpty())
                .map(v -> v.trim())
                .distinct()
                .toList();
        return out.isEmpty() ? null : out;
    }
}
