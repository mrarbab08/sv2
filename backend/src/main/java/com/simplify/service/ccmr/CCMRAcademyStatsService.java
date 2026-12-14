package com.simplify.service.ccmr;

import com.simplify.dto.ccmr.CCMRAcademyMonthlyGradRateDto;
import com.simplify.dto.ccmr.CCMRAcademyMonthlyGradRateRequest;
import com.simplify.dto.ccmr.CCMRAcademyMonthGradRateDto;
import com.simplify.dto.ccmr.CCMRAcademyStatsItemDto;
import com.simplify.dto.ccmr.CCMRAcademyStatsRequest;
import com.simplify.dto.ccmr.CCMRDistrictMonthRateDto;
import com.simplify.dto.ccmr.CCMRDistrictMonthlyRatesRequest;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CCMRRecordRepository;
import com.simplify.repository.DistrictRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Month;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class CCMRAcademyStatsService {

    private final CCMRRecordRepository recordRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;

    public CCMRAcademyStatsService(
            CCMRRecordRepository recordRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository) {
        this.recordRepository = recordRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
    }

    public Optional<String> validateRequest(CCMRAcademyStatsRequest request) {
        if (request.getDistrictId() == null || districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return Optional.of("District not found: " + request.getDistrictId());
        }
        if (request.getAcademicYearId() == null || academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
            return Optional.of("Academic year not found: " + request.getAcademicYearId());
        }
        String month = request.getCalendarMonth();
        if (month == null || month.isBlank()) {
            return Optional.of("calendarMonth is required");
        }
        return validateCreditThresholds(
                request.getNotLikelyCredits(),
                request.getOnTrackCredits(),
                request.getLikelyCreditsMin(),
                request.getLikelyCreditsMax());
    }

    public Optional<String> validateMonthlyGradRateRequest(CCMRAcademyMonthlyGradRateRequest request) {
        if (request.getDistrictId() == null || districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return Optional.of("District not found: " + request.getDistrictId());
        }
        if (request.getAcademicYearId() == null || academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
            return Optional.of("Academic year not found: " + request.getAcademicYearId());
        }
        return validateCreditThresholds(
                request.getNotLikelyCredits(),
                request.getOnTrackCredits(),
                request.getLikelyCreditsMin(),
                request.getLikelyCreditsMax());
    }

    private Optional<String> validateCreditThresholds(
            BigDecimal notLikely,
            BigDecimal onTrack,
            BigDecimal likelyMin,
            BigDecimal likelyMax) {
        if (notLikely == null || onTrack == null || likelyMin == null || likelyMax == null) {
            return Optional.of("Credit thresholds (notLikelyCredits, onTrackCredits, likelyCreditsMin, likelyCreditsMax) are required");
        }
        if (likelyMin.compareTo(likelyMax) > 0) {
            return Optional.of("likelyCreditsMin must be less than or equal to likelyCreditsMax");
        }
        return Optional.empty();
    }

    public Optional<String> validateDistrictMonthlyRatesRequest(CCMRDistrictMonthlyRatesRequest request) {
        if (request.getDistrictId() == null || districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return Optional.of("District not found: " + request.getDistrictId());
        }
        if (request.getAcademicYearId() == null || academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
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

    public List<CCMRDistrictMonthRateDto> getDistrictMonthlyRates(CCMRDistrictMonthlyRatesRequest request) {
        List<Object[]> rows;
        String calendarMonth = request.getCalendarMonth();
        if (calendarMonth != null && !calendarMonth.isBlank()) {
            rows = recordRepository.findDistrictMonthlyRatesByDistrictYearAndMonth(
                    request.getDistrictId(),
                    request.getAcademicYearId(),
                    calendarMonth.trim(),
                    request.getNotLikelyCredits());
        } else {
            rows = recordRepository.findDistrictMonthlyRatesByDistrictYear(
                    request.getDistrictId(),
                    request.getAcademicYearId(),
                    request.getNotLikelyCredits());
        }

        List<CCMRDistrictMonthRateDto> out = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            CCMRDistrictMonthRateDto item = new CCMRDistrictMonthRateDto();
            item.setMonth(row[0] != null ? row[0].toString() : null);
            item.setGradeRate(toScaled(row[1]));
            item.setCcmrRate(toScaled(row[2]));
            out.add(item);
        }
        out.sort(Comparator.comparingInt(CCMRAcademyStatsService::monthSortKey));
        return out;
    }

    private static int monthSortKey(CCMRDistrictMonthRateDto dto) {
        String month = dto.getMonth();
        if (month == null || month.isBlank()) {
            return Integer.MAX_VALUE;
        }
        try {
            return Month.valueOf(month.trim().toUpperCase()).getValue();
        } catch (IllegalArgumentException e) {
            return Integer.MAX_VALUE - 1;
        }
    }

    public List<CCMRAcademyMonthlyGradRateDto> getAcademyMonthlyGradRates(CCMRAcademyMonthlyGradRateRequest request) {
        List<Object[]> rows = recordRepository.findAcademyGradRateByDistrictYearAllMonths(
                request.getDistrictId(),
                request.getAcademicYearId(),
                request.getNotLikelyCredits());

        Map<String, CCMRAcademyMonthlyGradRateDto> bySchool = new LinkedHashMap<>();
        for (Object[] row : rows) {
            String school = row[0] != null ? row[0].toString() : null;
            if (school == null) {
                continue;
            }
            CCMRAcademyMonthlyGradRateDto academy = bySchool.computeIfAbsent(school, s -> {
                CCMRAcademyMonthlyGradRateDto dto = new CCMRAcademyMonthlyGradRateDto();
                dto.setSchool(s);
                return dto;
            });
            CCMRAcademyMonthGradRateDto monthDto = new CCMRAcademyMonthGradRateDto();
            monthDto.setCalendarMonth(row[1] != null ? row[1].toString() : null);
            monthDto.setGradRate(toScaled(row[2]));
            monthDto.setCcmrRate(toScaled(row[3]));
            academy.getMonths().add(monthDto);
        }
        return new ArrayList<>(bySchool.values());
    }

    public List<CCMRAcademyStatsItemDto> getAcademyStats(CCMRAcademyStatsRequest request) {
        String calendarMonth = request.getCalendarMonth().trim();
        List<Object[]> rows = recordRepository.findAcademyStatsByDistrictYearMonth(
                request.getDistrictId(),
                request.getAcademicYearId(),
                calendarMonth,
                request.getNotLikelyCredits(),
                request.getOnTrackCredits(),
                request.getLikelyCreditsMin(),
                request.getLikelyCreditsMax());

        List<CCMRAcademyStatsItemDto> out = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            CCMRAcademyStatsItemDto item = new CCMRAcademyStatsItemDto();
            item.setSchool(row[0] != null ? row[0].toString() : null);
            item.setTotalStudent(toScaled(row[1]));
            item.setGradRate(toScaled(row[2]));
            item.setCcmr(toScaled(row[3]));
            item.setOnTrack(toScaled(row[4]));
            item.setLikely(toScaled(row[5]));
            item.setNotLikely(toScaled(row[6]));
            out.add(item);
        }
        return out;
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
