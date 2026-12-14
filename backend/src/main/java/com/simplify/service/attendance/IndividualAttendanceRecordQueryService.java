package com.simplify.service.attendance;

import com.simplify.dto.attendance.IndividualAttendanceRecordItemDto;
import com.simplify.entity.DistrictQuarter;
import com.simplify.entity.IndividualAttendanceRecord;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.IndividualAttendanceRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
public class IndividualAttendanceRecordQueryService {

    private final IndividualAttendanceRecordRepository recordRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final CampusRepository campusRepository;

    public IndividualAttendanceRecordQueryService(
            IndividualAttendanceRecordRepository recordRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            DistrictQuarterRepository districtQuarterRepository,
            CampusRepository campusRepository) {
        this.recordRepository = recordRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtQuarterRepository = districtQuarterRepository;
        this.campusRepository = campusRepository;
    }

    public Optional<String> validateListRequest(
            Integer districtId,
            Integer academicYearId,
            String quarterCode,
            String campusCode,
            BigDecimal piaMin,
            BigDecimal piaMax) {
        if (districtId == null || districtRepository.findById(districtId).isEmpty()) {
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
            return Optional.of("District quarter not found for code: " + quarterRaw);
        }
        String campusFilter = normalizeOptionalFilter(campusCode);
        if (campusFilter != null
                && campusRepository.findByDistrictIdAndCampusCodeIgnoreCase(districtId, campusFilter).isEmpty()) {
            return Optional.of("Campus not found for district: " + campusFilter);
        }
        if (piaMin != null && piaMax != null && piaMin.compareTo(piaMax) > 0) {
            return Optional.of("piaMin must be less than or equal to piaMax");
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public List<IndividualAttendanceRecordItemDto> listRecords(
            Integer districtId,
            Integer academicYearId,
            String quarterCode,
            String campusCode,
            BigDecimal piaMin,
            BigDecimal piaMax) {
        String resolvedQuarter = resolveQuarterCode(districtId, academicYearId, quarterCode);
        List<IndividualAttendanceRecord> rows =
                recordRepository.findByDistrictYearQuarterAndPiaRangeOrderByName(
                        districtId,
                        academicYearId,
                        resolvedQuarter,
                        normalizeOptionalFilter(campusCode),
                        piaMin,
                        piaMax);
        return rows.stream().map(IndividualAttendanceRecordQueryService::toItemDto).toList();
    }

    private String resolveQuarterCode(Integer districtId, Integer academicYearId, String quarterCode) {
        String trimmed = quarterCode != null ? quarterCode.trim() : "";
        Optional<DistrictQuarter> match =
                districtQuarterRepository.findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                        districtId, academicYearId, trimmed);
        if (match.isEmpty()) {
            return trimmed;
        }
        return match.get().getQuarterCode();
    }

    private static IndividualAttendanceRecordItemDto toItemDto(IndividualAttendanceRecord record) {
        IndividualAttendanceRecordItemDto dto = new IndividualAttendanceRecordItemDto();
        dto.setLocalId(record.getLocalId());
        dto.setFirstName(record.getFirstName());
        dto.setLastName(record.getLastName());
        dto.setTotalDaysMembership(record.getTotalDaysMembership());
        dto.setTotalDaysAbsent(record.getTotalDaysAbsent());
        dto.setTotalPia(record.getTotalPia());
        return dto;
    }

    private static String normalizeOptionalFilter(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
