package com.simplify.service.standards;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simplify.dto.standards.StudentStandardsAverageItemDto;
import com.simplify.dto.standards.StudentStandardsAverageRequest;
import com.simplify.dto.standards.StudentStandardsStudentScoreDto;
import com.simplify.dto.standards.StudentStandardsStudentScoresRequest;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.StudentStandardsRecordRepository;
import com.simplify.repository.TeacherRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class StudentStandardsStatsService {

    private static final Logger log = LoggerFactory.getLogger(StudentStandardsStatsService.class);
    private static final int MAX_LEN_QUARTER_CODE = 20;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<LinkedHashMap<String, BigDecimal>> STANDARDS_JSON_TYPE =
            new TypeReference<>() {
            };

    private final StudentStandardsRecordRepository recordRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final CampusRepository campusRepository;
    private final TeacherRepository teacherRepository;

    public StudentStandardsStatsService(
            StudentStandardsRecordRepository recordRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            DistrictQuarterRepository districtQuarterRepository,
            CampusRepository campusRepository,
            TeacherRepository teacherRepository) {
        this.recordRepository = recordRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtQuarterRepository = districtQuarterRepository;
        this.campusRepository = campusRepository;
        this.teacherRepository = teacherRepository;
    }

    public Optional<String> validateAverageRequest(StudentStandardsAverageRequest request) {
        Optional<String> scopeError = validateScope(
                request.getDistrictId(),
                request.getAcademicYearId(),
                request.getQuarterCode(),
                request.getCampusCode(),
                request.getGradeCode(),
                request.getSubjectCode());
        if (scopeError.isPresent()) {
            return scopeError;
        }
        if (request.getTeacherId() != null && teacherRepository.findById(request.getTeacherId()).isEmpty()) {
            return Optional.of("Teacher not found: " + request.getTeacherId());
        }
        return Optional.empty();
    }

    public Optional<String> validateStudentScoresRequest(StudentStandardsStudentScoresRequest request) {
        Optional<String> scopeError = validateScope(
                request.getDistrictId(),
                request.getAcademicYearId(),
                request.getQuarterCode(),
                request.getCampusCode(),
                request.getGradeCode(),
                request.getSubjectCode());
        if (scopeError.isPresent()) {
            return scopeError;
        }
        if (request.getTeacherId() != null && teacherRepository.findById(request.getTeacherId()).isEmpty()) {
            return Optional.of("Teacher not found: " + request.getTeacherId());
        }
        return Optional.empty();
    }

    public List<StudentStandardsAverageItemDto> getStandardAverages(StudentStandardsAverageRequest request) {
        String quarterCode = resolveQuarterCode(
                request.getDistrictId(), request.getAcademicYearId(), request.getQuarterCode());
        List<Object[]> rows = recordRepository.findAverageByStandardCode(
                request.getDistrictId(),
                request.getAcademicYearId(),
                quarterCode,
                request.getCampusCode().trim(),
                request.getGradeCode().trim(),
                request.getSubjectCode().trim(),
                request.getTeacherId());

        List<StudentStandardsAverageItemDto> out = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            StudentStandardsAverageItemDto item = new StudentStandardsAverageItemDto();
            item.setStandardCode(row[0] != null ? row[0].toString() : null);
            item.setAverage(toScaled(row[1]));
            out.add(item);
        }
        return out;
    }

    public List<StudentStandardsStudentScoreDto> getStudentScores(StudentStandardsStudentScoresRequest request) {
        String quarterCode = resolveQuarterCode(
                request.getDistrictId(), request.getAcademicYearId(), request.getQuarterCode());
        List<Object[]> rows = recordRepository.findStudentStandardScoresByScope(
                request.getDistrictId(),
                request.getAcademicYearId(),
                quarterCode,
                request.getCampusCode().trim(),
                request.getGradeCode().trim(),
                request.getSubjectCode().trim(),
                request.getTeacherId());

        List<StudentStandardsStudentScoreDto> out = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            String studentName = row[0] != null ? row[0].toString() : "";
            String standardsJson = row[2] != null ? row[2].toString() : "{}";
            LinkedHashMap<String, BigDecimal> standards = parseStandardsJson(standardsJson);

            StudentStandardsStudentScoreDto dto = new StudentStandardsStudentScoreDto();
            dto.setStudentName(studentName);
            dto.setScore(averageOf(standards));
            dto.getStandards().putAll(standards);
            out.add(dto);
        }
        return out;
    }

    private LinkedHashMap<String, BigDecimal> parseStandardsJson(String standardsJson) {
        if (standardsJson == null || standardsJson.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            LinkedHashMap<String, BigDecimal> parsed = JSON.readValue(standardsJson, STANDARDS_JSON_TYPE);
            LinkedHashMap<String, BigDecimal> scaled = new LinkedHashMap<>(parsed.size());
            for (Map.Entry<String, BigDecimal> entry : parsed.entrySet()) {
                if (entry.getValue() != null) {
                    scaled.put(entry.getKey(), entry.getValue().setScale(2, RoundingMode.HALF_UP));
                }
            }
            return scaled;
        } catch (Exception e) {
            log.warn("Failed to parse StandardsJson: {}", standardsJson, e);
            return new LinkedHashMap<>();
        }
    }

    private static BigDecimal averageOf(Map<String, BigDecimal> standards) {
        if (standards == null || standards.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal sum = BigDecimal.ZERO;
        int count = 0;
        for (BigDecimal value : standards.values()) {
            if (value != null) {
                sum = sum.add(value);
                count++;
            }
        }
        if (count == 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return sum.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
    }

    private Optional<String> validateScope(
            Integer districtId,
            Integer academicYearId,
            String quarterCode,
            String campusCode,
            String gradeCode,
            String subjectCode) {
        if (districtId == null || districtRepository.findById(districtId).isEmpty()) {
            return Optional.of("District not found: " + districtId);
        }
        if (academicYearId == null || academicYearRepository.findById(academicYearId).isEmpty()) {
            return Optional.of("Academic year not found: " + academicYearId);
        }
        String quarterRaw = quarterCode != null ? quarterCode.trim() : "";
        if (quarterRaw.isEmpty()) {
            return Optional.of("quarterCode is required");
        }
        if (districtQuarterRepository.findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                districtId, academicYearId, quarterRaw).isEmpty()) {
            return Optional.of("District quarter not found for code: " + quarterRaw);
        }
        String campusRaw = campusCode != null ? campusCode.trim() : "";
        if (campusRaw.isEmpty()) {
            return Optional.of("campusCode is required");
        }
        if (campusRepository.findByDistrictIdAndCampusCodeIgnoreCase(districtId, campusRaw).isEmpty()) {
            return Optional.of("Campus not found for district: " + campusRaw);
        }
        if (gradeCode == null || gradeCode.isBlank()) {
            return Optional.of("gradeCode is required");
        }
        if (subjectCode == null || subjectCode.isBlank()) {
            return Optional.of("subjectCode is required");
        }
        return Optional.empty();
    }

    private String resolveQuarterCode(Integer districtId, Integer academicYearId, String quarterCode) {
        String raw = quarterCode != null ? quarterCode.trim() : "";
        String qc = raw.length() <= MAX_LEN_QUARTER_CODE ? raw : raw.substring(0, MAX_LEN_QUARTER_CODE);
        return districtQuarterRepository
                .findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(districtId, academicYearId, qc)
                .map(dq -> dq.getQuarterCode())
                .orElse(qc);
    }

    private static BigDecimal toScaled(Object v) {
        if (v == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (v instanceof BigDecimal b) {
            return b.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(((Number) v).doubleValue()).setScale(2, RoundingMode.HALF_UP);
    }
}
