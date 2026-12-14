package com.simplify.service.attendance;

import com.simplify.dto.attendance.IndividualCampusAttendanceStatsDto;
import com.simplify.dto.attendance.IndividualStudentAttendanceStatsDto;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.IndividualAttendanceRecordRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class IndividualAttendanceStatsService {

    private final IndividualAttendanceRecordRepository recordRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final CampusRepository campusRepository;

    public IndividualAttendanceStatsService(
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

    public Optional<String> validateRequest(Integer districtId, Integer academicYearId) {
        if (districtId == null || !districtRepository.existsById(districtId)) {
            return Optional.of("District not found: " + districtId);
        }
        if (academicYearId == null || academicYearRepository.findById(academicYearId).isEmpty()) {
            return Optional.of("Academic year not found: " + academicYearId);
        }
        return Optional.empty();
    }

    public Optional<String> validateStudentStatsRequest(
            Integer districtId, Integer academicYearId, String quarterCode) {
        return validateStudentStatsRequest(districtId, academicYearId, quarterCode, null);
    }

    public Optional<String> validateStudentStatsRequest(
            Integer districtId, Integer academicYearId, String quarterCode, Integer campusId) {
        Optional<String> base = validateRequest(districtId, academicYearId);
        if (base.isPresent()) {
            return base;
        }
        String quarterRaw = quarterCode != null ? quarterCode.trim() : "";
        if (quarterRaw.isEmpty()) {
            return Optional.of("quarterCode is required");
        }
        if (districtQuarterRepository.findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                districtId, academicYearId, quarterRaw).isEmpty()) {
            return Optional.of("District quarter not found for code: " + quarterRaw);
        }
        if (campusId != null) {
            var campus = campusRepository.findById(campusId);
            if (campus.isEmpty()) {
                return Optional.of("Campus not found: " + campusId);
            }
            if (!districtId.equals(campus.get().getDistrictId())) {
                return Optional.of("Campus " + campusId + " does not belong to district " + districtId);
            }
        }
        return Optional.empty();
    }

    /**
     * Bands and percentages for one quarter from {@link IndividualAttendanceRecordRepository#findStudentAttendanceScorePercentagesByQuarter}.
     */
    public IndividualStudentAttendanceStatsDto getStudentScoreBuckets(
            Integer districtId, Integer academicYearId, String quarterCode, Integer campusId) {
        String resolvedQuarter = districtQuarterRepository
                .findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                        districtId, academicYearId, quarterCode.trim())
                .map(q -> q.getQuarterCode())
                .orElse(quarterCode.trim());
        List<Object[]> rows = recordRepository.findStudentAttendanceScorePercentagesByQuarter(
                districtId, academicYearId, resolvedQuarter, campusId);
        IndividualStudentAttendanceStatsDto out = new IndividualStudentAttendanceStatsDto();
        if (rows.isEmpty()) {
            out.setTotalNumberOfStudents(0);
            out.setStudentsScoreRed(zeroPct());
            out.setStudentsScoreYellow(zeroPct());
            out.setStudentsScoreGreen(zeroPct());
            return out;
        }
        Object[] row = rows.get(0);
        out.setTotalNumberOfStudents(toLong(row[0]));
        out.setStudentsScoreRed(toPercent(row[1]));
        out.setStudentsScoreYellow(toPercent(row[2]));
        out.setStudentsScoreGreen(toPercent(row[3]));
        return out;
    }

    /**
     * Same bands as {@link #getStudentScoreBuckets(Integer, Integer, String)}; percentages computed in
     * {@link IndividualAttendanceRecordRepository#findStudentAttendanceScorePercentagesByCampusAndQuarter}.
     */
    public List<IndividualCampusAttendanceStatsDto> getStudentScoreBucketsByCampus(
            Integer districtId, Integer academicYearId, String quarterCode, Integer campusId) {
        String resolvedQuarter = districtQuarterRepository
                .findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                        districtId, academicYearId, quarterCode.trim())
                .map(q -> q.getQuarterCode())
                .orElse(quarterCode.trim());
        List<Object[]> rows = recordRepository.findStudentAttendanceScorePercentagesByCampusAndQuarter(
                districtId, academicYearId, resolvedQuarter, campusId);
        List<IndividualCampusAttendanceStatsDto> out = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            IndividualCampusAttendanceStatsDto d = new IndividualCampusAttendanceStatsDto();
            d.setCampusId(row[0] != null ? ((Number) row[0]).intValue() : null);
            d.setCampusCode(row[1] != null ? row[1].toString() : null);
            d.setCampusName(row[2] != null ? row[2].toString() : null);
            d.setTotalNumberOfStudents(toLong(row[3]));
            d.setStudentsScoreRed(toPercent(row[4]));
            d.setStudentsScoreYellow(toPercent(row[5]));
            d.setStudentsScoreGreen(toPercent(row[6]));
            out.add(d);
        }
        return out;
    }

    private static long toLong(Object v) {
        if (v == null) {
            return 0L;
        }
        return ((Number) v).longValue();
    }

    private static BigDecimal toPercent(Object v) {
        if (v == null) {
            return zeroPct();
        }
        if (v instanceof BigDecimal b) {
            return b.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(((Number) v).doubleValue()).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal zeroPct() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }
}
