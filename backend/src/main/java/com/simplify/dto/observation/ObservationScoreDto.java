package com.simplify.dto.observation;

import java.util.List;
import java.util.Map;

/**
 * Aggregated rating score over a set of observations. Avg is on the 1-4 rubric scale,
 * pct is avg/4*100. N/A ratings are counted in the distribution but never in avg.
 */
public record ObservationScoreDto(
        Double average,
        Double pct,
        Integer ratings,
        Integer observations,
        Map<String, DomainScoreDto> domains,
        List<IndicatorScoreDto> indicators,
        Map<String, Integer> distribution) {

    public record DomainScoreDto(Double avg, Double pct, Integer n) {
    }

    public record IndicatorScoreDto(String name, String domainCode, Double avg, Integer n) {
    }
}
