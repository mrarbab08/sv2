package com.simplify.service.growth;

import com.simplify.dto.growth.TopStudentItemDto;
import com.simplify.dto.growth.TopStudentsRequest;
import com.simplify.repository.AcademicYearRepository;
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
public class TopStudentsService {

    private final GrowthMetricsRepository growthMetricsRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final CampusRepository campusRepository;

    public TopStudentsService(
            GrowthMetricsRepository growthMetricsRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            DistrictQuarterRepository districtQuarterRepository,
            CampusRepository campusRepository) {
        this.growthMetricsRepository = growthMetricsRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtQuarterRepository = districtQuarterRepository;
        this.campusRepository = campusRepository;
    }

    public Optional<String> validateRequest(TopStudentsRequest request, String[] outCanonicalQuarterCode) {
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

        String campusCode = normalize(request.getCampusCode());
        if (campusCode == null) {
            return Optional.of("campusCode is required");
        }
        if (campusRepository.findByDistrictIdAndCampusCodeIgnoreCase(request.getDistrictId(), campusCode).isEmpty()) {
            return Optional.of("Campus not found in district: " + campusCode);
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public List<TopStudentItemDto> findTopStudents(TopStudentsRequest request, String canonicalQuarterCode) {
        CodeFilterBind codeFilters = resolveCodeFilters(request.getGradeCode(), request.getSubjectCode());
        List<GrowthMetricsRepository.TopStudentProjection> rows = growthMetricsRepository.findTopStudents(
                request.getDistrictId(),
                request.getAcademicYearId(),
                canonicalQuarterCode,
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

        List<TopStudentItemDto> out = new ArrayList<>(rows.size());
        for (GrowthMetricsRepository.TopStudentProjection row : rows) {
            TopStudentItemDto item = new TopStudentItemDto();
            item.setCampusName(emptyToNull(row.getCampusName()));
            item.setStudentName(emptyToNull(row.getStudentName()));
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
