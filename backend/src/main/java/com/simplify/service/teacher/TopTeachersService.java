package com.simplify.service.teacher;

import com.simplify.dto.teacher.TopTeacherItemDto;
import com.simplify.dto.teacher.TopTeachersRequest;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CampusCategoryRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.TeacherAssessmentRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class TopTeachersService {

    private final TeacherAssessmentRecordRepository teacherAssessmentRecordRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final CampusCategoryRepository campusCategoryRepository;

    public TopTeachersService(
            TeacherAssessmentRecordRepository teacherAssessmentRecordRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            CampusCategoryRepository campusCategoryRepository) {
        this.teacherAssessmentRecordRepository = teacherAssessmentRecordRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.campusCategoryRepository = campusCategoryRepository;
    }

    public Optional<String> validateRequest(TopTeachersRequest request) {
        if (request.getDistrictId() == null || districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return Optional.of("District not found: " + request.getDistrictId());
        }
        if (request.getAcademicYearId() == null
                || academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
            return Optional.of("Academic year not found: " + request.getAcademicYearId());
        }
        String categoryCode = normalize(request.getCampusCategoryCode());
        if (categoryCode != null
                && campusCategoryRepository.findByCategoryCodeIgnoreCase(categoryCode).isEmpty()) {
            return Optional.of("Campus category not found for code: " + categoryCode);
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public List<TopTeacherItemDto> findTopTeachers(TopTeachersRequest request) {
        return findTopTeachers(request, null);
    }

    /**
     * @param campusCode when set, only assessment rows for that campus are ranked
     *                   (used to scope a Principal to their assigned campus)
     */
    @Transactional(readOnly = true)
    public List<TopTeacherItemDto> findTopTeachers(TopTeachersRequest request, String campusCode) {
        String categoryCode = normalize(request.getCampusCategoryCode());
        CodeFilterBind codeFilters = resolveCodeFilters(request.getGradeCode(), request.getSubjectCode());
        List<TeacherAssessmentRecordRepository.TopTeacherProjection> rows =
                teacherAssessmentRecordRepository.findTopTeachersByDistrictAndYear(
                        request.getDistrictId(),
                        request.getAcademicYearId(),
                        categoryCode,
                        codeFilters.filterGrades(),
                        codeFilters.gradeCodes(),
                        codeFilters.filterSubjects(),
                        codeFilters.subjectCodes(),
                        normalize(campusCode),
                        request.getTop());

        List<TopTeacherItemDto> out = new ArrayList<>(rows.size());
        int rank = 1;
        for (TeacherAssessmentRecordRepository.TopTeacherProjection row : rows) {
            TopTeacherItemDto item = new TopTeacherItemDto();
            item.setRank(rank++);
            item.setTeacherId(row.getTeacherId());
            item.setTeacherIdExternal(row.getTeacherIdExternal());
            item.setFirstName(emptyToNull(row.getFirstName()));
            item.setLastName(emptyToNull(row.getLastName()));
            item.setTeacherName(formatTeacherName(row));
            item.setSubject(emptyToNull(row.getSubject()));
            item.setAverageScore(toScaled(row.getAverageScore()));
            out.add(item);
        }
        return out;
    }

    private static String formatTeacherName(TeacherAssessmentRecordRepository.TopTeacherProjection row) {
        String last = emptyToNull(row.getLastName());
        String first = emptyToNull(row.getFirstName());
        if (last != null && first != null) {
            return last + ", " + first;
        }
        if (last != null) {
            return last;
        }
        if (first != null) {
            return first;
        }
        return row.getTeacherIdExternal();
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
            List<String> gradeCodes,
            int filterSubjects,
            List<String> subjectCodes) {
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
