package com.simplify.service.dashboard;

import com.simplify.dto.dashboard.DistrictOverallPercentagesRequest;
import com.simplify.dto.dashboard.DistrictOverallPercentagesResponse;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CCMRRecordRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.TeacherAssessmentRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Month;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class DistrictOverallPercentagesService {

    private final CCMRRecordRepository ccmrRecordRepository;
    private final TeacherAssessmentRecordRepository teacherAssessmentRecordRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;

    public DistrictOverallPercentagesService(
            CCMRRecordRepository ccmrRecordRepository,
            TeacherAssessmentRecordRepository teacherAssessmentRecordRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository) {
        this.ccmrRecordRepository = ccmrRecordRepository;
        this.teacherAssessmentRecordRepository = teacherAssessmentRecordRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
    }

    public Optional<String> validateRequest(DistrictOverallPercentagesRequest request) {
        if (request.getDistrictId() == null || districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return Optional.of("District not found: " + request.getDistrictId());
        }
        if (request.getAcademicYearId() == null
                || academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
            return Optional.of("Academic year not found: " + request.getAcademicYearId());
        }
        if (request.getNotLikelyCredits() == null) {
            return Optional.of("notLikelyCredits is required");
        }
        String month = request.getCalendarMonth();
        if (month != null && month.isBlank()) {
            return Optional.of("calendarMonth must not be blank when provided");
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public DistrictOverallPercentagesResponse getOverallPercentages(DistrictOverallPercentagesRequest request) {
        Integer districtId = request.getDistrictId();
        Integer academicYearId = request.getAcademicYearId();

        String calendarMonth = resolveCalendarMonth(districtId, academicYearId, request.getCalendarMonth());

        BigDecimal graduationRate = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal ccmrRate = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (calendarMonth != null) {
            List<Object[]> ccmrRows = ccmrRecordRepository.findDistrictOverallRatesByDistrictYearAndMonth(
                    districtId,
                    academicYearId,
                    calendarMonth,
                    request.getNotLikelyCredits(),
                    request.getCampusCode());
            if (!ccmrRows.isEmpty()) {
                Object[] row = ccmrRows.get(0);
                graduationRate = toScaled(row[0]);
                ccmrRate = toScaled(row[1]);
            }
        }

        BigDecimal teachers = toScaled(
                teacherAssessmentRecordRepository.findDistrictAverageTeacherScore(
                        districtId, academicYearId, request.getCampusCode()));

        DistrictOverallPercentagesResponse response = new DistrictOverallPercentagesResponse();
        response.setCcmrRate(ccmrRate);
        response.setGraduationRate(graduationRate);
        response.setTeachers(teachers);
        response.setCalendarMonth(calendarMonth);
        return response;
    }

    private String resolveCalendarMonth(Integer districtId, Integer academicYearId, String requestedMonth) {
        if (requestedMonth != null && !requestedMonth.isBlank()) {
            return requestedMonth.trim();
        }
        return ccmrRecordRepository.findDistinctCalendarMonthsByDistrictYear(districtId, academicYearId).stream()
                .max(Comparator.comparingInt(DistrictOverallPercentagesService::monthSortKey))
                .orElse(null);
    }

    private static int monthSortKey(String month) {
        if (month == null || month.isBlank()) {
            return Integer.MIN_VALUE;
        }
        try {
            return Month.valueOf(month.trim().toUpperCase()).getValue();
        } catch (IllegalArgumentException e) {
            return Integer.MIN_VALUE + 1;
        }
    }

    private static BigDecimal toScaled(Object value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(((Number) value).doubleValue()).setScale(2, RoundingMode.HALF_UP);
    }
}
