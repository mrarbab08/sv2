package com.simplify.service.growth;

import com.simplify.dto.campus.TeacherGrowthMetricsResponse;
import com.simplify.dto.growth.TopClassroomsRequest;
import com.simplify.entity.Campus;
import com.simplify.entity.CampusCategory;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CampusCategoryRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.GrowthMetricsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class TopClassroomsService {

    private final GrowthMetricsRepository growthMetricsRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final CampusCategoryRepository campusCategoryRepository;
    private final CampusRepository campusRepository;

    public TopClassroomsService(
            GrowthMetricsRepository growthMetricsRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            DistrictQuarterRepository districtQuarterRepository,
            CampusCategoryRepository campusCategoryRepository,
            CampusRepository campusRepository) {
        this.growthMetricsRepository = growthMetricsRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtQuarterRepository = districtQuarterRepository;
        this.campusCategoryRepository = campusCategoryRepository;
        this.campusRepository = campusRepository;
    }

    public Optional<String> validateRequest(TopClassroomsRequest request, String[] outCanonicalQuarterCode) {
        if (request.getDistrictId() == null || districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return Optional.of("District not found: " + request.getDistrictId());
        }
        if (request.getAcademicYearId() == null
                || academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
            return Optional.of("Academic year not found: " + request.getAcademicYearId());
        }
        String qc = normalize(request.getQuarterCode());
        if (qc == null) {
            return Optional.of("Quarter code is required");
        }
        var districtQuarter = districtQuarterRepository.findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                request.getDistrictId(), request.getAcademicYearId(), qc);
        if (districtQuarter.isEmpty()) {
            return Optional.of("District quarter not found for code: " + qc);
        }
        outCanonicalQuarterCode[0] = districtQuarter.get().getQuarterCode();

        Optional<CampusCategory> category = Optional.empty();
        String categoryCode = normalize(request.getCampusCategoryCode());
        if (categoryCode != null) {
            category = campusCategoryRepository.findByCategoryCodeIgnoreCase(categoryCode);
            if (category.isEmpty()) {
                return Optional.of("Campus category not found for code: " + categoryCode);
            }
        }

        String campusCode = normalize(request.getCampusCode());
        if (campusCode != null) {
            Optional<Campus> campus = campusRepository.findByDistrictIdAndCampusCodeIgnoreCase(
                    request.getDistrictId(), campusCode);
            if (campus.isEmpty()) {
                return Optional.of("Campus not found in district: " + campusCode);
            }
            if (category.isPresent()
                    && !category.get().getCampusCategoryId().equals(campus.get().getCampusCategoryId())) {
                return Optional.of("Campus " + campusCode + " is not in campus category " + categoryCode);
            }
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public List<TeacherGrowthMetricsResponse> findTopClassrooms(
            TopClassroomsRequest request, String canonicalQuarterCode) {
        CodeFilterBind codeFilters = resolveCodeFilters(request.getGradeCode(), request.getSubjectCode());
        List<GrowthMetricsRepository.TopClassroomProjection> rows = growthMetricsRepository.findTopClassrooms(
                request.getDistrictId(),
                request.getAcademicYearId(),
                canonicalQuarterCode,
                normalize(request.getCampusCategoryCode()),
                normalize(request.getCampusCode()),
                codeFilters.filterGrades(),
                codeFilters.grades(),
                codeFilters.filterSubjects(),
                codeFilters.subjects(),
                request.getSpecialEducation(),
                request.getEconomicDisadvantage(),
                normalize(request.getEmergentBilingual()),
                normalize(request.getEthnicity()),
                normalize(request.getTestLanguage()),
                request.getTop());

        List<TeacherGrowthMetricsResponse> out = new ArrayList<>(rows.size());
        for (GrowthMetricsRepository.TopClassroomProjection row : rows) {
            TeacherGrowthMetricsResponse item = new TeacherGrowthMetricsResponse();
            item.setTeacherId(row.getTeacherId());
            item.setTeacherIdExternal(row.getTeacherIdExternal());
            item.setFirstName(emptyToNull(row.getFirstName()));
            item.setLastName(emptyToNull(row.getLastName()));
            item.setGrade(emptyToNull(row.getGrade()));
            item.setComponentScore(toScaled(row.getComponentScore()));
            item.setGrowth(toScaled(row.getGrowth()));
            out.add(item);
        }
        return out;
    }

    private static String emptyToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static BigDecimal toScaled(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private record CodeFilterBind(
            int filterGrades,
            List<String> grades,
            int filterSubjects,
            List<String> subjects) {
    }

    private static CodeFilterBind resolveCodeFilters(List<String> gradeCodes, List<String> subjectCodes) {
        List<String> grades = normalizeCodes(gradeCodes);
        List<String> subjects = normalizeCodes(subjectCodes);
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
