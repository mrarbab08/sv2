package com.simplify.service.attendance;

import com.simplify.dto.attendance.CampusDailyAttendanceItemDto;
import com.simplify.dto.attendance.CampusWiseAttendanceStatDto;
import com.simplify.dto.attendance.DistrictAttendanceSummaryDto;
import com.simplify.dto.attendance.LowestAdaCampusSnapshotDto;
import com.simplify.dto.attendance.MonthlyAttendanceStatDto;
import com.simplify.entity.AcademicYear;
import com.simplify.entity.CampusDailyAttendance;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CampusDailyAttendanceRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class CampusAttendanceStatsService {

    private final CampusDailyAttendanceRepository dailyAttendanceRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final CampusRepository campusRepository;

    public CampusAttendanceStatsService(
            CampusDailyAttendanceRepository dailyAttendanceRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            CampusRepository campusRepository) {
        this.dailyAttendanceRepository = dailyAttendanceRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.campusRepository = campusRepository;
    }

    public Optional<String> validateMonthlyStatsRequest(Integer districtId, Integer academicYearId) {
        return validateMonthlyStatsRequest(districtId, academicYearId, null);
    }

    public Optional<String> validateMonthlyStatsRequest(
            Integer districtId, Integer academicYearId, Integer campusId) {
        if (districtId == null || !districtRepository.existsById(districtId)) {
            return Optional.of("District not found: " + districtId);
        }
        if (academicYearId == null || academicYearRepository.findById(academicYearId).isEmpty()) {
            return Optional.of("Academic year not found: " + academicYearId);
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

    public Optional<String> validateLowestAdaThreeDaysRequest(
            Integer districtId, Integer academicYearId, String monthRaw, String campusCodeRaw) {
        Optional<String> base = validateMonthlyStatsRequest(districtId, academicYearId);
        if (base.isPresent()) {
            return base;
        }
        try {
            parseMonth(monthRaw);
        } catch (RuntimeException e) {
            return Optional.of("Invalid month: use a full English month name, e.g. January or january");
        }
        if (campusCodeRaw != null && !campusCodeRaw.isBlank()) {
            String code = campusCodeRaw.trim();
            if (campusRepository.findByDistrictIdAndCampusCodeIgnoreCase(districtId, code).isEmpty()) {
                return Optional.of("Campus not found in district for code: " + code);
            }
        }
        return Optional.empty();
    }

    public Optional<String> validateDailyRecordsRequest(
            Integer districtId, Integer academicYearId, String campusCode) {
        Optional<String> base = validateMonthlyStatsRequest(districtId, academicYearId);
        if (base.isPresent()) {
            return base;
        }
        String campusFilter = normalizeOptionalFilter(campusCode);
        if (campusFilter == null) {
            return Optional.of("campusCode is required");
        }
        if (campusRepository.findByDistrictIdAndCampusCodeIgnoreCase(districtId, campusFilter).isEmpty()) {
            return Optional.of("Campus not found for district: " + campusFilter);
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public List<CampusDailyAttendanceItemDto> listDailyRecords(
            Integer districtId, Integer academicYearId, String campusCode) {
        List<CampusDailyAttendance> rows = dailyAttendanceRepository.findByDistrictYearAndCampusCodeOrderByAttendanceDateAsc(
                districtId, academicYearId, campusCode.trim());
        return rows.stream().map(CampusAttendanceStatsService::toDailyItemDto).toList();
    }

    private static CampusDailyAttendanceItemDto toDailyItemDto(CampusDailyAttendance row) {
        CampusDailyAttendanceItemDto dto = new CampusDailyAttendanceItemDto();
        dto.setAttendanceDate(row.getAttendanceDate());
        dto.setCampusAda(row.getCampusAda());
        dto.setEnrollment(row.getEnrollment());
        dto.setAbsentCount(row.getAbsentCount());
        dto.setEstimatedMissed(row.getEstimatedMissed());
        dto.setAbsGoal(row.getAbsGoal());
        dto.setStudentsAbsent(row.getStudentsAbsent());
        return dto;
    }

    private static String normalizeOptionalFilter(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Returns campus code when {@code campusId} is set; otherwise {@code null} (district-wide). */
    private String resolveCampusCodeFilter(Integer districtId, Integer campusId) {
        if (campusId == null) {
            return null;
        }
        return campusRepository.findById(campusId)
                .filter(c -> districtId.equals(c.getDistrictId()))
                .map(c -> c.getCampusCode().trim())
                .orElseThrow(() -> new IllegalStateException("Campus not found or not in district: " + campusId));
    }

    /**
     * Returns up to <strong>three</strong> {@code CampusDailyAttendance} rows for the district and academic year
     * whose {@code AttendanceDate} falls in the requested <strong>calendar month only</strong> (1–12; year ignored),
     * with the lowest {@code CampusADA} (ties: later {@code AttendanceDate}, then {@code CampusCode}).
     * When {@code campusCode} is non-blank, only that campus (case-insensitive) is considered.
     */
    public List<LowestAdaCampusSnapshotDto> getLowestAdaThreeDays(
            Integer districtId, Integer academicYearId, String monthRaw, String campusCodeRaw) {
        Month month = parseMonth(monthRaw);
        int calendarMonth = month.getValue();
        String campusFilter =
                campusCodeRaw == null || campusCodeRaw.isBlank() ? null : campusCodeRaw.trim();
        List<CampusDailyAttendance> rows;
        if (campusFilter == null) {
            rows = dailyAttendanceRepository.findByDistrictYearAndCalendarMonthOrderByLowestCampusAda(
                    districtId, academicYearId, calendarMonth);
        } else {
            rows = dailyAttendanceRepository.findByDistrictYearAndCalendarMonthAndCampusCodeOrderByLowestCampusAda(
                    districtId, academicYearId, calendarMonth, campusFilter);
        }
        List<LowestAdaCampusSnapshotDto> out = new ArrayList<>(rows.size());
        for (CampusDailyAttendance row : rows) {
            LowestAdaCampusSnapshotDto dto = new LowestAdaCampusSnapshotDto();
            dto.setCampusCode(row.getCampusCode());
            dto.setEnrollment(row.getEnrollment());
            dto.setNoOfStudentAbsent(row.getAbsentCount());
            dto.setCampusAdaPct(row.getCampusAda().setScale(2, RoundingMode.HALF_UP));
            dto.setLowestAdaDayWeekday(
                    row.getAttendanceDate().getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.US));
            out.add(dto);
        }
        return out;
    }

    private static Month parseMonth(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("month is blank");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        return Month.valueOf(normalized);
    }

    public List<MonthlyAttendanceStatDto> getMonthlyStats(
            Integer districtId, Integer academicYearId, Integer campusId) {
        AcademicYear year = academicYearRepository.findById(academicYearId).orElseThrow();
        LocalDate start = year.getStartDate();
        LocalDate end = year.getEndDate();
        String campusCode = resolveCampusCodeFilter(districtId, campusId);
        List<Object[]> rows = dailyAttendanceRepository.summarizeFinanceAndAdaByMonth(
                districtId, academicYearId, start, end, campusCode);
        List<MonthlyAttendanceStatDto> out = new ArrayList<>(rows.size());
        for (Object[] tuple : rows) {
            out.add(mapMonthlyRow(tuple));
        }
        return out;
    }

    /**
     * {@link DistrictAttendanceSummaryDto#getAllAda()} uses the same monthly average ADA as monthly-stats
     * (average of {@code CampusADA} across all daily rows in each calendar month).
     */
    public DistrictAttendanceSummaryDto getDistrictAttendanceSummary(
            Integer districtId, Integer academicYearId, Integer campusId) {
        AcademicYear year = academicYearRepository.findById(academicYearId).orElseThrow();
        LocalDate start = year.getStartDate();
        LocalDate end = year.getEndDate();
        String campusCode = resolveCampusCodeFilter(districtId, campusId);
        List<Object[]> monthlyRows = dailyAttendanceRepository.summarizeFinanceAndAdaByMonth(
                districtId, academicYearId, start, end, campusCode);
        List<Double> allAda = new ArrayList<>(monthlyRows.size());
        for (Object[] tuple : monthlyRows) {
            allAda.add(toBigDecimal(tuple[3]).doubleValue());
        }
        DistrictAttendanceSummaryDto dto = new DistrictAttendanceSummaryDto();
        dto.setAllAda(allAda);
        List<Object[]> roll = dailyAttendanceRepository.summarizeDistrictWideRollups(
                districtId, academicYearId, start, end, campusCode);
        if (roll.isEmpty() || roll.get(0) == null) {
            dto.setNoStudentAbsents(0L);
            dto.setTotalStudents(0L);
            dto.setAverageAdaPct(0.0);
            return dto;
        }
        Object[] t = roll.get(0);
        dto.setNoStudentAbsents((long) Math.round(((Number) t[0]).doubleValue()));
        if (t[1] != null) {
            dto.setAverageAdaPct(toBigDecimal(t[1]).setScale(2, RoundingMode.HALF_UP).doubleValue());
        } else {
            dto.setAverageAdaPct(0.0);
        }
        dto.setTotalStudents((long) Math.round(((Number) t[2]).doubleValue()));
        return dto;
    }

    /**
     * One row per {@code CampusCode}: total absent students (sum of {@code AbsentCount}), sum of estimated missed
     * dollars, and average campus ADA % across all daily rows in the academic year window.
     * {@code campusName} in the DTO is set to {@code CampusCode} to match sheet-style labels (e.g. 9K, NMS).
     */
    public List<CampusWiseAttendanceStatDto> getCampusWiseStats(
            Integer districtId, Integer academicYearId, Integer campusId) {
        AcademicYear year = academicYearRepository.findById(academicYearId).orElseThrow();
        LocalDate start = year.getStartDate();
        LocalDate end = year.getEndDate();
        String campusCode = resolveCampusCodeFilter(districtId, campusId);
        List<Object[]> rows = dailyAttendanceRepository.summarizeAbsentFinanceAndAdaByCampus(
                districtId, academicYearId, start, end, campusCode);
        List<CampusWiseAttendanceStatDto> out = new ArrayList<>(rows.size());
        for (Object[] tuple : rows) {
            out.add(mapCampusRow(tuple));
        }
        return out;
    }

    /**
     * Map keys: {@link com.simplify.entity.CampusCategory#getCategoryName()} with spaces and punctuation
     * removed and uppercased (e.g. {@code HIGH SCHOOL} → {@code HIGHSCHOOL}).
     * Values: chronological list of average {@code CampusADA} per calendar month (JSON numbers, no month labels).
     */
    public Map<String, List<Double>> getCampusCategoryWiseMonthlyAda(
            Integer districtId, Integer academicYearId, Integer campusId) {
        AcademicYear year = academicYearRepository.findById(academicYearId).orElseThrow();
        LocalDate start = year.getStartDate();
        LocalDate end = year.getEndDate();
        String campusCode = resolveCampusCodeFilter(districtId, campusId);
        List<Object[]> rows = dailyAttendanceRepository.summarizeAverageAdaByCampusCategoryAndMonth(
                districtId, academicYearId, start, end, campusCode);
        Map<String, List<Double>> out = new LinkedHashMap<>();
        for (Object[] tuple : rows) {
            String categoryName = tuple[0] == null ? "" : ((String) tuple[0]).trim();
            String mapKey = categoryNameToCompactKey(categoryName);
            double avgAda = toBigDecimal(tuple[3]).doubleValue();
            out.computeIfAbsent(mapKey, k -> new ArrayList<>()).add(avgAda);
        }
        return out;
    }

    /** e.g. "High School" / "HIGH SCHOOL" → {@code HIGHSCHOOL}. */
    private static String categoryNameToCompactKey(String categoryName) {
        if (categoryName == null || categoryName.isBlank()) {
            return "UNKNOWN";
        }
        return categoryName.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }

    private static CampusWiseAttendanceStatDto mapCampusRow(Object[] tuple) {
        String campusCode = (String) tuple[0];
        long absentSum = ((Number) tuple[1]).longValue();
        BigDecimal finance = toBigDecimal(tuple[2]).setScale(2, RoundingMode.HALF_UP);
        BigDecimal avgAda = null;
        if (tuple[3] != null) {
            avgAda = toBigDecimal(tuple[3]).setScale(2, RoundingMode.HALF_UP);
        }
        CampusWiseAttendanceStatDto dto = new CampusWiseAttendanceStatDto();
        dto.setNumberStudentAbsent(absentSum);
        dto.setCampusName(campusCode);
        dto.setEstimatedMissedFinance(finance);
        dto.setAverageAdaPct(avgAda);
        return dto;
    }

    private static MonthlyAttendanceStatDto mapMonthlyRow(Object[] tuple) {
        int y = ((Number) tuple[0]).intValue();
        int m = ((Number) tuple[1]).intValue();
        String monthName = LocalDate.of(y, m, 1).getMonth().getDisplayName(TextStyle.FULL, Locale.US);
        BigDecimal finance = toBigDecimal(tuple[2]).setScale(2, RoundingMode.HALF_UP);
        BigDecimal avgAda = null;
        if (tuple[3] != null) {
            avgAda = toBigDecimal(tuple[3]).setScale(2, RoundingMode.HALF_UP);
        }
        MonthlyAttendanceStatDto dto = new MonthlyAttendanceStatDto();
        dto.setMonth(monthName);
        dto.setEstimatedMissedFinance(finance);
        dto.setAverageAdaPct(avgAda);
        return dto;
    }

    private static BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        if (value instanceof Double d) {
            return BigDecimal.valueOf(d);
        }
        if (value instanceof Float f) {
            return BigDecimal.valueOf(f.doubleValue());
        }
        if (value instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        return new BigDecimal(value.toString());
    }
}
