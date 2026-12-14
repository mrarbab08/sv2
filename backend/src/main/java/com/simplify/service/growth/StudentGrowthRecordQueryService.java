package com.simplify.service.growth;

import com.simplify.dto.growth.QuarterScoreProgressionItemDto;
import com.simplify.dto.growth.StudentGrowthRecordByTeacherRequest;
import com.simplify.dto.growth.StudentGrowthRecordItemDto;
import com.simplify.dto.growth.StudentGrowthRecordListResponse;
import com.simplify.dto.growth.StudentGrowthRecordPageResponse;
import com.simplify.entity.StudentGrowthRecord;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.StudentGrowthRecordRepository;
import com.simplify.repository.TeacherRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

@Service
public class StudentGrowthRecordQueryService {

    public static final int MAX_PAGE_LIMIT = 100;

    private final StudentGrowthRecordRepository growthRecordRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final CampusRepository campusRepository;
    private final TeacherRepository teacherRepository;

    public StudentGrowthRecordQueryService(
            StudentGrowthRecordRepository growthRecordRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            DistrictQuarterRepository districtQuarterRepository,
            CampusRepository campusRepository,
            TeacherRepository teacherRepository) {
        this.growthRecordRepository = growthRecordRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtQuarterRepository = districtQuarterRepository;
        this.campusRepository = campusRepository;
        this.teacherRepository = teacherRepository;
    }

    public Optional<String> validateListRequest(Integer districtId, Integer academicYearId, String quarterCode) {
        if (districtId == null) {
            return Optional.of("districtId is required");
        }
        if (districtRepository.findById(districtId).isEmpty()) {
            return Optional.of("District not found: " + districtId);
        }
        if (academicYearId == null) {
            return Optional.of("academicYearId is required");
        }
        if (academicYearRepository.findById(academicYearId).isEmpty()) {
            return Optional.of("Academic year not found: " + academicYearId);
        }
        String quarterRaw = quarterCode != null ? quarterCode.trim() : "";
        if (quarterRaw.isEmpty()) {
            return Optional.of("quarterCode is required");
        }
        if (districtQuarterRepository.findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                districtId, academicYearId, quarterRaw).isEmpty()) {
            return Optional.of("Quarter not found for district: " + quarterRaw);
        }
        return Optional.empty();
    }

    public Optional<String> validateOptionalFilters(Integer districtId, String campusCode) {
        String campus = normalizeOptionalFilter(campusCode);
        if (campus != null
                && campusRepository.findByDistrictIdAndCampusCodeIgnoreCase(districtId, campus).isEmpty()) {
            return Optional.of("Campus not found for district: " + campus);
        }
        return Optional.empty();
    }

    public Optional<String> validateTeacherCampusScope(
            Integer districtId, String campusCode, Integer teacherId) {
        String campus = normalizeOptionalFilter(campusCode);
        if (campus == null) {
            return Optional.of("campusCode is required");
        }
        if (campusRepository.findByDistrictIdAndCampusCodeIgnoreCase(districtId, campus).isEmpty()) {
            return Optional.of("Campus not found for district: " + campus);
        }
        if (teacherId == null) {
            return Optional.of("teacherId is required");
        }
        if (teacherRepository.findById(teacherId).isEmpty()) {
            return Optional.of("Teacher not found: " + teacherId);
        }
        return Optional.empty();
    }

    public Optional<String> validatePagination(Integer offset, Integer limit) {
        if (offset == null) {
            return Optional.of("offset is required");
        }
        if (limit == null) {
            return Optional.of("limit is required");
        }
        if (offset < 0) {
            return Optional.of("offset must be >= 0");
        }
        if (limit < 1) {
            return Optional.of("limit must be at least 1");
        }
        if (limit > MAX_PAGE_LIMIT) {
            return Optional.of("limit must not exceed " + MAX_PAGE_LIMIT);
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public StudentGrowthRecordPageResponse listRecords(
            Integer districtId,
            Integer academicYearId,
            String quarterCode,
            int offset,
            int limit,
            String campusCode,
            String gradeCode,
            String subjectCode,
            String teacherId,
            Boolean specialEducation,
            Boolean economicDisadvantage,
            String emergentBilingual,
            String ethnicity,
            String testLanguage) {
        String normalizedQuarter = quarterCode.trim();
        String campusFilter = normalizeOptionalFilter(campusCode);
        String gradeFilter = normalizeOptionalFilter(gradeCode);
        String subjectFilter = normalizeOptionalFilter(subjectCode);
        String teacherFilter = normalizeOptionalFilter(teacherId);
        String emergentBilingualFilter = normalizeOptionalFilter(emergentBilingual);
        String ethnicityFilter = normalizeOptionalFilter(ethnicity);
        String testLanguageFilter = normalizeOptionalFilter(testLanguage);
        long totalCount = growthRecordRepository.countByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                districtId,
                academicYearId,
                normalizedQuarter,
                campusFilter,
                gradeFilter,
                subjectFilter,
                teacherFilter,
                specialEducation,
                economicDisadvantage,
                emergentBilingualFilter,
                ethnicityFilter,
                testLanguageFilter);
        List<StudentGrowthRecord> rows = growthRecordRepository.findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                districtId,
                academicYearId,
                normalizedQuarter,
                campusFilter,
                gradeFilter,
                subjectFilter,
                teacherFilter,
                specialEducation,
                economicDisadvantage,
                emergentBilingualFilter,
                ethnicityFilter,
                testLanguageFilter,
                offset,
                limit);

        StudentGrowthRecordPageResponse page = new StudentGrowthRecordPageResponse();
        page.setRecords(mapRecordsToItems(districtId, academicYearId, rows));
        page.setTotalCount(totalCount);
        page.setOffset(offset);
        page.setLimit(limit);
        page.setDistrictId(districtId);
        page.setAcademicYearId(academicYearId);
        page.setQuarterCode(normalizedQuarter);
        page.setQuarterSequence(loadQuarterSequence(districtId, academicYearId));
        return page;
    }

    @Transactional(readOnly = true)
    public StudentGrowthRecordListResponse listRecordsForTeacher(StudentGrowthRecordByTeacherRequest request) {
        String normalizedQuarter = request.getQuarterCode().trim();
        String campusCode = normalizeOptionalFilter(request.getCampusCode());
        CodeFilterBind codeFilters = resolveCodeFilters(request.getGradeCode(), request.getSubjectCode());
        String emergentBilingualFilter = normalizeOptionalFilter(request.getEmergentBilingual());
        String ethnicityFilter = normalizeOptionalFilter(request.getEthnicity());
        String testLanguageFilter = normalizeOptionalFilter(request.getTestLanguage());

        List<StudentGrowthRecord> rows = growthRecordRepository.findAllByDistrictYearQuarterCampusAndTeacher(
                request.getDistrictId(),
                request.getAcademicYearId(),
                normalizedQuarter,
                campusCode,
                request.getTeacherId(),
                codeFilters.filterGrades(),
                codeFilters.grades(),
                codeFilters.filterSubjects(),
                codeFilters.subjects(),
                request.getSpecialEducation(),
                request.getEconomicDisadvantage(),
                emergentBilingualFilter,
                ethnicityFilter,
                testLanguageFilter);

        StudentGrowthRecordListResponse response = new StudentGrowthRecordListResponse();
        response.setRecords(mapRecordsToItems(request.getDistrictId(), request.getAcademicYearId(), rows));
        response.setDistrictId(request.getDistrictId());
        response.setAcademicYearId(request.getAcademicYearId());
        response.setQuarterCode(normalizedQuarter);
        response.setQuarterSequence(loadQuarterSequence(request.getDistrictId(), request.getAcademicYearId()));
        return response;
    }

    private List<StudentGrowthRecordItemDto> mapRecordsToItems(
            Integer districtId, Integer academicYearId, List<StudentGrowthRecord> rows) {
        Map<Integer, DisplayNames> namesByRecordId = loadDisplayNames(rows);
        List<String> quarterSequence = loadQuarterSequence(districtId, academicYearId);
        Map<StudentSubjectKey, Map<String, BigDecimal>> scoresByStudentSubjectKey =
                loadQuarterScoresByStudentSubjectKey(districtId, academicYearId, rows, quarterSequence);
        return rows.stream()
                .map(record -> toItemDto(
                        record,
                        namesByRecordId.get(record.getStudentGrowthRecordId()),
                        buildQuarterScoreProgression(
                                quarterSequence,
                                scoresByStudentSubjectKey.get(studentSubjectKey(record)))))
                .toList();
    }

    private List<String> loadQuarterSequence(Integer districtId, Integer academicYearId) {
        return districtQuarterRepository
                .findByDistrictIdAndAcademicYearIdOrderBySortOrderAscDistrictQuarterIdAsc(districtId, academicYearId)
                .stream()
                .map(quarter -> quarter.getQuarterCode())
                .toList();
    }

    private Map<StudentSubjectKey, Map<String, BigDecimal>> loadQuarterScoresByStudentSubjectKey(
            Integer districtId,
            Integer academicYearId,
            List<StudentGrowthRecord> rows,
            List<String> quarterSequence) {
        if (rows.isEmpty() || quarterSequence.isEmpty()) {
            return Map.of();
        }
        List<String> localIds = rows.stream()
                .map(row -> row.getLocalId())
                .distinct()
                .toList();
        List<Object[]> scoreRows = growthRecordRepository.findQuarterScoresByDistrictYearAndLocalIdIn(
                districtId, academicYearId, localIds);
        Map<String, String> canonicalQuarterByUpper = new HashMap<>();
        for (String quarterCode : quarterSequence) {
            canonicalQuarterByUpper.put(quarterCode.toUpperCase(Locale.ROOT), quarterCode);
        }
        Map<StudentSubjectKey, Map<String, BigDecimal>> out = new HashMap<>();
        for (Object[] row : scoreRows) {
            String localId = row[0] != null ? row[0].toString() : null;
            String campusCode = row[1] != null ? row[1].toString() : null;
            String subjectCode = row[2] != null ? row[2].toString() : null;
            String testLang = row[3] != null ? row[3].toString() : null;
            String quarterCodeRaw = row[4] != null ? row[4].toString().trim() : null;
            if (localId == null || campusCode == null || subjectCode == null || quarterCodeRaw == null) {
                continue;
            }
            String canonicalQuarter =
                    canonicalQuarterByUpper.get(quarterCodeRaw.toUpperCase(Locale.ROOT));
            if (canonicalQuarter == null) {
                continue;
            }
            BigDecimal quarterScore = row[5] instanceof BigDecimal b
                    ? b
                    : row[5] != null ? new BigDecimal(row[5].toString()) : null;
            StudentSubjectKey key = new StudentSubjectKey(localId, campusCode, subjectCode, testLang);
            out.computeIfAbsent(key, ignored -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER))
                    .putIfAbsent(canonicalQuarter, quarterScore);
        }
        return out;
    }

    private static List<QuarterScoreProgressionItemDto> buildQuarterScoreProgression(
            List<String> quarterSequence, Map<String, BigDecimal> scoresByQuarter) {
        if (quarterSequence.size() < 2) {
            return List.of();
        }
        List<QuarterScoreProgressionItemDto> out = new ArrayList<>(quarterSequence.size() - 1);
        for (int i = 1; i < quarterSequence.size(); i++) {
            String earlierQuarterCode = quarterSequence.get(i - 1);
            String laterQuarterCode = quarterSequence.get(i);
            QuarterScoreProgressionItemDto item = new QuarterScoreProgressionItemDto();
            item.setEarlierQuarterCode(earlierQuarterCode);
            item.setLaterQuarterCode(laterQuarterCode);
            if (scoresByQuarter != null) {
                item.setEarlierQuarterScore(scoresByQuarter.get(earlierQuarterCode));
                item.setLaterQuarterScore(scoresByQuarter.get(laterQuarterCode));
            }
            out.add(item);
        }
        return out;
    }

    private static StudentSubjectKey studentSubjectKey(StudentGrowthRecord record) {
        return new StudentSubjectKey(
                record.getLocalId(),
                record.getCampusCode(),
                record.getSubjectCode(),
                record.getTestLang());
    }

    private Map<Integer, DisplayNames> loadDisplayNames(List<StudentGrowthRecord> rows) {
        if (rows.isEmpty()) {
            return Map.of();
        }
        List<Integer> recordIds = rows.stream()
                .map(row -> row.getStudentGrowthRecordId())
                .toList();
        List<Object[]> nameRows = growthRecordRepository.findDisplayNamesByStudentGrowthRecordIdIn(recordIds);
        Map<Integer, DisplayNames> out = HashMap.newHashMap(nameRows.size());
        for (Object[] row : nameRows) {
            Integer recordId = row[0] != null ? ((Number) row[0]).intValue() : null;
            if (recordId == null) {
                continue;
            }
            String studentName = row[1] != null ? row[1].toString() : null;
            String teacherName = row[2] != null ? row[2].toString() : null;
            out.put(recordId, new DisplayNames(studentName, teacherName));
        }
        return out;
    }

    private static StudentGrowthRecordItemDto toItemDto(
            StudentGrowthRecord record,
            DisplayNames displayNames,
            List<QuarterScoreProgressionItemDto> quarterScoreProgression) {
        StudentGrowthRecordItemDto dto = new StudentGrowthRecordItemDto();
        dto.setStudentGrowthRecordId(record.getStudentGrowthRecordId());
        dto.setGrowthSheetUploadId(record.getGrowthSheetUploadId());
        dto.setAcademicYearId(record.getAcademicYearId());
        dto.setQuarterCode(record.getQuarterCode());
        dto.setLocalId(record.getLocalId());
        if (displayNames != null) {
            dto.setStudentName(displayNames.studentName());
            dto.setTeacherName(displayNames.teacherName());
        } else {
            dto.setStudentName(record.getLocalId());
            dto.setTeacherName(record.getTeacherId());
        }
        dto.setDistrictId(record.getDistrictId());
        dto.setCampusCode(record.getCampusCode());
        dto.setGradeCode(record.getGradeCode());
        dto.setSubjectCode(record.getSubjectCode());
        dto.setTeacherId(record.getTeacherId());
        dto.setTestLang(record.getTestLang());
        dto.setStaar(record.getStaar());
        dto.setStaarPerLevel(record.getStaarPerLevel());
        dto.setQuarterScore(record.getQuarterScore());
        dto.setQuarterPerLevel(record.getQuarterPerLevel());
        dto.setDelta(record.getDelta());
        dto.setGrowth(record.getGrowth());
        dto.setHb1416(record.getHb1416());
        dto.setHb1416Delta(record.getHb1416Delta());
        dto.setTotalGrowthForQuarter(record.getTotalGrowthForQuarter());
        dto.setApp(record.getApp());
        dto.setMeets(record.getMeets());
        dto.setMasters(record.getMasters());
        dto.setCs(record.getCs());
        dto.setQuarterScoreProgression(quarterScoreProgression);
        dto.setCreatedAt(record.getCreatedAt());
        dto.setUpdatedAt(record.getUpdatedAt());
        dto.setCreatedBy(record.getCreatedBy());
        dto.setUpdatedBy(record.getUpdatedBy());
        return dto;
    }

    private static String normalizeOptionalFilter(String value) {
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

    private record DisplayNames(String studentName, String teacherName) {}

    private record StudentSubjectKey(String localId, String campusCode, String subjectCode, String testLang) {
        private StudentSubjectKey {
            localId = localId != null ? localId.trim() : null;
            campusCode = campusCode != null ? campusCode.trim() : null;
            subjectCode = subjectCode != null ? subjectCode.trim() : null;
            testLang = normalizeTestLang(testLang);
        }

        private static String normalizeTestLang(String value) {
            if (value == null) {
                return "";
            }
            String trimmed = value.trim();
            return trimmed.isEmpty() ? "" : trimmed;
        }
    }
}
