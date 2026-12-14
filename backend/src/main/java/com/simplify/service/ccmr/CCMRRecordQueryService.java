package com.simplify.service.ccmr;

import com.simplify.dto.ccmr.CCMRRecordItemDto;
import com.simplify.entity.CCMRRecord;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CCMRRecordRepository;
import com.simplify.repository.DistrictAcademyRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.StudentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class CCMRRecordQueryService {

    private final CCMRRecordRepository recordRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictAcademyRepository districtAcademyRepository;
    private final StudentRepository studentRepository;

    public CCMRRecordQueryService(
            CCMRRecordRepository recordRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            DistrictAcademyRepository districtAcademyRepository,
            StudentRepository studentRepository) {
        this.recordRepository = recordRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtAcademyRepository = districtAcademyRepository;
        this.studentRepository = studentRepository;
    }

    public Optional<String> validateListRequest(
            Integer districtId,
            Integer academicYearId,
            String calendarMonth,
            String academyCode) {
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
        String month = calendarMonth != null ? calendarMonth.trim() : "";
        if (month.isEmpty()) {
            return Optional.of("calendarMonth is required");
        }
        String academy = academyCode != null ? academyCode.trim() : "";
        if (!academy.isEmpty()
                && districtAcademyRepository.findByDistrictIdAndAcademyCodeIgnoreCase(districtId, academy).isEmpty()) {
            return Optional.of("Academy not found for district: " + academy);
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public List<CCMRRecordItemDto> listRecords(
            Integer districtId,
            Integer academicYearId,
            String calendarMonth,
            String academyCode) {
        String month = calendarMonth.trim();
        String academy = academyCode != null ? academyCode.trim() : "";
        List<CCMRRecord> rows = academy.isEmpty()
                ? recordRepository
                        .findByDistrictIdAndAcademicYearIdAndCalendarMonthIgnoreCaseOrderByAcademyCodeAscLastNameAscFirstNameAscLocalIdAsc(
                                districtId, academicYearId, month)
                : recordRepository
                        .findByDistrictIdAndAcademicYearIdAndCalendarMonthAndAcademyCodeIgnoreCaseOrderByLastNameAscFirstNameAscLocalIdAsc(
                                districtId, academicYearId, month, academy);
        Map<String, CampusGrade> campusGradeByLocalId = loadCampusGradeByLocalId(districtId, rows);
        return rows.stream()
                .map(record -> toItemDto(record, campusGradeByLocalId.get(record.getLocalId())))
                .toList();
    }

    private Map<String, CampusGrade> loadCampusGradeByLocalId(Integer districtId, List<CCMRRecord> rows) {
        if (rows.isEmpty()) {
            return Map.of();
        }
        List<String> localIds = rows.stream()
                .map(record -> record.getLocalId())
                .distinct()
                .toList();
        List<Object[]> campusGradeRows =
                studentRepository.findPrimaryCampusAndGradeByDistrictAndLocalIdIn(districtId, localIds);
        Map<String, CampusGrade> out = HashMap.newHashMap(campusGradeRows.size());
        for (Object[] row : campusGradeRows) {
            String localId = row[0] != null ? row[0].toString() : null;
            if (localId == null) {
                continue;
            }
            String campusCode = row[1] != null ? row[1].toString() : null;
            String campusName = row[2] != null ? row[2].toString() : null;
            String gradeCode = row[3] != null ? row[3].toString() : null;
            out.put(localId, new CampusGrade(campusCode, campusName, gradeCode));
        }
        return out;
    }

    private static CCMRRecordItemDto toItemDto(CCMRRecord record, CampusGrade campusGrade) {
        CCMRRecordItemDto dto = new CCMRRecordItemDto();
        dto.setFirstName(record.getFirstName());
        dto.setLastName(record.getLastName());
        dto.setLocalId(record.getLocalId());
        dto.setAcademyCode(record.getAcademyCode());
        if (campusGrade != null) {
            dto.setCampusCode(campusGrade.campusCode());
            dto.setCampusName(campusGrade.campusName());
            dto.setGradeCode(campusGrade.gradeCode());
        }
        dto.setDateEntered(record.getDateEntered());
        dto.setCredits(record.getCredits());
        dto.setCcmrMet(record.getCcmrMet());
        dto.setPlanA(record.getPlanA());
        dto.setPlanB(record.getPlanB());
        return dto;
    }

    private record CampusGrade(String campusCode, String campusName, String gradeCode) {}
}
