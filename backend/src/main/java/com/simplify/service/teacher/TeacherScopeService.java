package com.simplify.service.teacher;

import com.simplify.dto.teacher.TeacherScopeRequest;
import com.simplify.dto.teacher.TeacherSummaryDto;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.StudentGrowthRecordRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class TeacherScopeService {

    private final StudentGrowthRecordRepository growthRecordRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final CampusRepository campusRepository;

    public TeacherScopeService(
            StudentGrowthRecordRepository growthRecordRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            DistrictQuarterRepository districtQuarterRepository,
            CampusRepository campusRepository) {
        this.growthRecordRepository = growthRecordRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtQuarterRepository = districtQuarterRepository;
        this.campusRepository = campusRepository;
    }

    public Optional<String> validateRequest(TeacherScopeRequest request) {
        if (request.getDistrictId() == null || districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return Optional.of("District not found: " + request.getDistrictId());
        }
        if (request.getAcademicYearId() == null || academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
            return Optional.of("Academic year not found: " + request.getAcademicYearId());
        }
        String campusRaw = request.getCampusCode() != null ? request.getCampusCode().trim() : "";
        if (campusRaw.isEmpty()) {
            return Optional.of("campusCode is required");
        }
        if (campusRepository.findByDistrictIdAndCampusCodeIgnoreCase(request.getDistrictId(), campusRaw).isEmpty()) {
            return Optional.of("Campus not found for district: " + campusRaw);
        }
        String quarterFilter = normalizeOptionalFilter(request.getQuarterCode());
        if (quarterFilter != null
                && districtQuarterRepository.findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                        request.getDistrictId(), request.getAcademicYearId(), quarterFilter).isEmpty()) {
            return Optional.of("District quarter not found for code: " + quarterFilter);
        }
        return Optional.empty();
    }

    public Optional<String> validateCampusRequest(Integer districtId, String campusCode) {
        if (districtId == null || districtRepository.findById(districtId).isEmpty()) {
            return Optional.of("District not found: " + districtId);
        }
        String campusRaw = campusCode != null ? campusCode.trim() : "";
        if (campusRaw.isEmpty()) {
            return Optional.of("campusCode is required");
        }
        if (campusRepository.findByDistrictIdAndCampusCodeIgnoreCase(districtId, campusRaw).isEmpty()) {
            return Optional.of("Campus not found for district: " + campusRaw);
        }
        return Optional.empty();
    }

    public List<TeacherSummaryDto> findTeachersByCampus(Integer districtId, String campusCode) {
        List<Object[]> rows = growthRecordRepository.findTeacherSummariesByCampus(
                districtId,
                campusCode.trim());
        return mapTeacherSummaryRows(rows);
    }

    public List<TeacherSummaryDto> findTeachersByScope(TeacherScopeRequest request) {
        String quarterFilter = normalizeOptionalFilter(request.getQuarterCode());
        String resolvedQuarter = quarterFilter != null
                ? resolveQuarterCode(request.getDistrictId(), request.getAcademicYearId(), quarterFilter)
                : null;
        List<Object[]> rows = growthRecordRepository.findTeacherSummariesByScope(
                request.getDistrictId(),
                request.getAcademicYearId(),
                request.getCampusCode().trim(),
                normalizeOptionalFilter(request.getGradeCode()),
                normalizeOptionalFilter(request.getSubjectCode()),
                resolvedQuarter);

        return mapTeacherSummaryRows(rows);
    }

    private String resolveQuarterCode(Integer districtId, Integer academicYearId, String quarterCode) {
        String raw = quarterCode != null ? quarterCode.trim() : "";
        return districtQuarterRepository
                .findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(districtId, academicYearId, raw)
                .map(dq -> dq.getQuarterCode())
                .orElse(raw);
    }

    private static List<TeacherSummaryDto> mapTeacherSummaryRows(List<Object[]> rows) {
        List<TeacherSummaryDto> out = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            Integer teacherId = row[0] != null ? ((Number) row[0]).intValue() : null;
            String teacherIdExternal = row[1] != null ? row[1].toString().trim() : "";
            String firstName = row[2] != null ? row[2].toString().trim() : "";
            String lastName = row[3] != null ? row[3].toString().trim() : "";
            if (teacherIdExternal.isEmpty()) {
                continue;
            }
            TeacherSummaryDto dto = new TeacherSummaryDto();
            dto.setTeacherId(teacherId);
            dto.setTeacherIdExternal(teacherIdExternal);
            dto.setFirstName(firstName);
            dto.setLastName(lastName);
            out.add(dto);
        }
        return out;
    }

    private static String normalizeOptionalFilter(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
