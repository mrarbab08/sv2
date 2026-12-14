package com.simplify.service.observation;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simplify.dto.observation.ObservationDto;
import com.simplify.dto.observation.ObservationScoreDto;
import com.simplify.dto.observation.ObservationTemplateDto;
import com.simplify.entity.Observation;
import com.simplify.entity.ObservationRating;
import com.simplify.entity.ObservationTemplate;
import com.simplify.entity.ObservationTemplateQuestion;
import com.simplify.entity.ObservationTemplateSection;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Shared mapping + scoring for classroom observations (one rule set for every page). */
@Component
public class ObservationMapper {

    private static final List<String> DOMAIN_ORDER = List.of("LE", "ID", "MR");

    private final ObjectMapper objectMapper = new ObjectMapper();

    // ------------------------------------------------------------------ templates

    public ObservationTemplateDto toTemplateDto(ObservationTemplate t) {
        List<String> grades = t.getGradesCsv() == null
                ? List.of()
                : Arrays.stream(t.getGradesCsv().split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        return new ObservationTemplateDto(
                t.getTemplateId(), t.getTemplateKey(), t.getName(), t.getShortName(), t.getSubject(),
                t.getLessonType(), grades, t.getSource(), t.getStatus(), t.getVersion(),
                t.getSections().stream().map(this::toSectionDto).toList());
    }

    private ObservationTemplateDto.SectionDto toSectionDto(ObservationTemplateSection s) {
        return new ObservationTemplateDto.SectionDto(
                s.getSectionId(), s.getSectionKey(), s.getDomainCode(), s.getName(), s.getAlignment(),
                s.getGuidingQuestion(), s.getQuestions().stream().map(this::toQuestionDto).toList());
    }

    private ObservationTemplateDto.QuestionDto toQuestionDto(ObservationTemplateQuestion q) {
        return new ObservationTemplateDto.QuestionDto(
                q.getQuestionId(), q.getQuestionKey(), q.getName(), q.getPrompt(), q.getHelpText(),
                Boolean.TRUE.equals(q.getIsRequired()), !Boolean.FALSE.equals(q.getIsActive()), parseLevels(q.getRubricJson()));
    }

    private List<ObservationTemplateDto.RubricLevelDto> parseLevels(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<ObservationTemplateDto.RubricLevelDto>>() { });
        } catch (Exception e) {
            return List.of();
        }
    }

    // ------------------------------------------------------------------ scoring

    /**
     * Section/domain avg = mean of applicable ratings; % = avg / 4 × 100; overall = mean of all
     * applicable ratings. N/A (null rating) is counted in the distribution but never in averages.
     */
    public ObservationScoreDto score(Collection<ObservationRating> ratings) {
        Map<String, int[]> dom = new LinkedHashMap<>();
        for (String d : DOMAIN_ORDER) {
            dom.put(d, new int[2]);
        }
        Map<String, int[]> ind = new LinkedHashMap<>();
        Map<String, String> indDomain = new HashMap<>();
        Map<String, Integer> dist = new LinkedHashMap<>();
        dist.put("1", 0);
        dist.put("2", 0);
        dist.put("3", 0);
        dist.put("4", 0);
        dist.put("na", 0);
        Set<Integer> countedObservations = new HashSet<>();
        int sum = 0;
        int n = 0;
        for (ObservationRating r : ratings) {
            Integer v = r.getRating();
            if (v == null) {
                dist.merge("na", 1, Integer::sum);
                continue;
            }
            if (v < 1 || v > 4) {
                continue;
            }
            sum += v;
            n++;
            dist.merge(String.valueOf(v), 1, Integer::sum);
            int[] d = dom.computeIfAbsent(r.getDomainCode(), k -> new int[2]);
            d[0] += v;
            d[1]++;
            int[] i = ind.computeIfAbsent(r.getIndicatorName(), k -> new int[2]);
            i[0] += v;
            i[1]++;
            indDomain.put(r.getIndicatorName(), r.getDomainCode());
            if (r.getObservationId() != null) {
                countedObservations.add(r.getObservationId());
            }
        }
        Double avg = n == 0 ? null : round(sum / (double) n, 2);
        Double pct = n == 0 ? null : round(100.0 * sum / (double) n / 4.0, 1);
        Map<String, ObservationScoreDto.DomainScoreDto> domains = new LinkedHashMap<>();
        for (Map.Entry<String, int[]> e : dom.entrySet()) {
            int s = e.getValue()[0];
            int c = e.getValue()[1];
            domains.put(e.getKey(), new ObservationScoreDto.DomainScoreDto(
                    c == 0 ? null : round(s / (double) c, 2),
                    c == 0 ? null : round(100.0 * s / (double) c / 4.0, 1),
                    c));
        }
        List<ObservationScoreDto.IndicatorScoreDto> indicators = new ArrayList<>();
        for (Map.Entry<String, int[]> e : ind.entrySet()) {
            int c = e.getValue()[1];
            indicators.add(new ObservationScoreDto.IndicatorScoreDto(
                    e.getKey(), indDomain.get(e.getKey()),
                    c == 0 ? null : round(e.getValue()[0] / (double) c, 2), c));
        }
        indicators.sort(Comparator.comparing(ObservationScoreDto.IndicatorScoreDto::avg,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return new ObservationScoreDto(avg, pct, n, countedObservations.size(), domains, indicators, dist);
    }

    // ------------------------------------------------------------------ observations

    public ObservationDto toDto(Observation o, ObservationTemplate template, String campusName,
                                String teacherName, String observerName, List<ObservationRating> ratings) {
        List<ObservationDto.RatingDto> ratingDtos = ratings.stream()
                .map(r -> new ObservationDto.RatingDto(r.getQuestionId(), r.getIndicatorName(), r.getDomainCode(),
                        r.getIndicatorName(), r.getRating(), r.getComment()))
                .toList();
        return new ObservationDto(
                o.getObservationId(), o.getDistrictId(), o.getAcademicYearId(), o.getQuarterCode(),
                o.getCampusId(), campusName, o.getTeacherId(), teacherName, o.getObserverUserId(), observerName,
                o.getTemplateId(), template == null ? null : template.getName(),
                template == null ? null : template.getShortName(), o.getTemplateVersion(),
                o.getSubject(), o.getGradeCode(), o.getObservationDate(), o.getStatus(),
                o.getNotes(), o.getPraise(), o.getAreaOfGrowth(), o.getNextActionStep(), o.getPreviousActionStep(),
                o.getSubmittedAt(), o.getCreatedAt(), o.getUpdatedAt(), score(ratings), ratingDtos);
    }

    public static Double round(double v, int scale) {
        return BigDecimal.valueOf(v).setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }
}
