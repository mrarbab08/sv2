package com.simplify.dto.observation;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** District/campus dashboard payload for the Classroom Observation page. */
public record ObservationAnalyticsDto(
        Integer observations,
        Integer teachersObserved,
        Integer teachersTotal,
        Integer ratings,
        Double average,
        Double pct,
        Map<String, ObservationScoreDto.DomainScoreDto> domains,
        List<ObservationScoreDto.IndicatorScoreDto> indicators,
        Map<String, Integer> distribution,
        List<CampusStatDto> campuses,
        List<TeacherStatDto> teachers,
        List<TrendPointDto> trend,
        List<ObservationDto> recent) {

    public record CampusStatDto(Integer campusId, String campusCode, String campusName, Integer observations,
                                Integer teachersObserved, Integer teachersTotal, Double average, Double pct) {
    }

    public record TeacherStatDto(Integer teacherId, String name, String campusCode, String campusName,
                                 Integer observations, Double average, Double pct, LocalDate lastObservationDate) {
    }

    public record TrendPointDto(String periodStart, Double average, Integer observations, Integer ratings) {
    }
}
