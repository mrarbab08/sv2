package com.simplify.dto.observation;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Teacher profile payload: cumulative score, domain/indicator detail, history and growth. */
public record TeacherObservationAnalyticsDto(
        Integer teacherId,
        String teacherName,
        String campusCode,
        String campusName,
        String subject,
        String gradeCode,
        Integer observations,
        Integer ratings,
        Double average,
        Double pct,
        Map<String, ObservationScoreDto.DomainScoreDto> domains,
        List<ObservationScoreDto.IndicatorScoreDto> indicators,
        Map<String, Integer> distribution,
        List<ObservationDto> history,
        List<ObservationAnalyticsDto.TrendPointDto> trend,
        Double previousAverage,
        Double growthDelta) {
}
