package com.simplify.service.observation;

import com.simplify.dto.observation.*;
import com.simplify.entity.Campus;
import com.simplify.entity.Observation;
import com.simplify.entity.ObservationRating;
import com.simplify.repository.ObservationRatingRepository;
import com.simplify.repository.ObservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

/** Aggregates classroom observations for the dashboard, reports and teacher profile. */
@Service
public class ObservationAnalyticsService {

    private static final String SUBMITTED = "Submitted";

    private final ObservationRepository observationRepository;
    private final ObservationRatingRepository ratingRepository;
    private final ObservationService observationService;

    public ObservationAnalyticsService(ObservationRepository observationRepository,
                                       ObservationRatingRepository ratingRepository,
                                       ObservationService observationService) {
        this.observationRepository = observationRepository;
        this.ratingRepository = ratingRepository;
        this.observationService = observationService;
    }

    @Transactional(readOnly = true)
    public ObservationAnalyticsDto summary(Integer districtId, Integer academicYearId, String quarterCode,
                                           Integer campusId, LocalDate from, LocalDate to) {
        ObservationService.ObservationLookups lookups = observationService.lookups();
        List<ObservationTeacherDto> directory = observationService.listTeachers(districtId);
        Map<Integer, List<ObservationTeacherDto>> directoryByCampus = directory.stream()
                .filter(t -> t.campusId() != null)
                .collect(Collectors.groupingBy(ObservationTeacherDto::campusId));

        List<Observation> submitted = submitted(
                observationRepository.findByDistrictIdAndAcademicYearIdAndQuarterCodeOrderByObservationDateDescObservationIdDesc(
                        districtId, academicYearId, quarterCode),
                campusId, from, to);
        Map<Integer, List<ObservationRating>> ratingsByObs = ratings(submitted);
        List<ObservationRating> allRatings = ratingsByObs.values().stream().flatMap(List::stream).toList();
        ObservationScoreDto score = observationService.score(allRatings);

        int teachersTotal = campusId == null
                ? directory.size()
                : directoryByCampus.getOrDefault(campusId, List.of()).size();
        int teachersObserved = (int) submitted.stream().map(Observation::getTeacherId).distinct().count();

        List<ObservationAnalyticsDto.CampusStatDto> campuses = new ArrayList<>();
        for (Campus c : lookups.campuses().values()) {
            List<Observation> own = submitted.stream()
                    .filter(o -> c.getCampusId().equals(o.getCampusId())).toList();
            if (own.isEmpty()) {
                continue;
            }
            List<ObservationRating> rs = ratingsByObs.entrySet().stream()
                    .filter(e -> own.stream().anyMatch(o -> o.getObservationId().equals(e.getKey())))
                    .flatMap(e -> e.getValue().stream()).toList();
            ObservationScoreDto s = observationService.score(rs);
            campuses.add(new ObservationAnalyticsDto.CampusStatDto(
                    c.getCampusId(), c.getCampusCode(), c.getCampusName(), own.size(),
                    (int) own.stream().map(Observation::getTeacherId).distinct().count(),
                    directoryByCampus.getOrDefault(c.getCampusId(), List.of()).size(),
                    s.average(), s.pct()));
        }
        campuses.sort(Comparator.comparing(ObservationAnalyticsDto.CampusStatDto::pct,
                Comparator.nullsLast(Comparator.reverseOrder())));

        List<ObservationAnalyticsDto.TeacherStatDto> teachers = new ArrayList<>();
        Map<Integer, List<Observation>> byTeacher = submitted.stream()
                .collect(Collectors.groupingBy(Observation::getTeacherId));
        for (Map.Entry<Integer, List<Observation>> e : byTeacher.entrySet()) {
            Observation first = e.getValue().get(0);
            List<ObservationRating> rs = e.getValue().stream()
                    .flatMap(o -> ratingsByObs.getOrDefault(o.getObservationId(), List.of()).stream()).toList();
            ObservationScoreDto s = observationService.score(rs);
            Campus c = first.getCampusId() == null ? null : lookups.campuses().get(first.getCampusId());
            teachers.add(new ObservationAnalyticsDto.TeacherStatDto(
                    e.getKey(), observationService.toDto(first, lookups,
                            ratingsByObs.getOrDefault(first.getObservationId(), List.of())).teacherName(),
                    c == null ? null : c.getCampusCode(), c == null ? null : c.getCampusName(),
                    e.getValue().size(), s.average(), s.pct(),
                    e.getValue().stream().map(Observation::getObservationDate).max(LocalDate::compareTo).orElse(null)));
        }
        teachers.sort(Comparator.comparing(ObservationAnalyticsDto.TeacherStatDto::pct,
                Comparator.nullsLast(Comparator.reverseOrder())));

        List<ObservationAnalyticsDto.TrendPointDto> trend = trend(submitted, ratingsByObs);
        List<ObservationDto> recent = observationService.toDtos(submitted.stream().limit(8).toList(), lookups);

        return new ObservationAnalyticsDto(
                submitted.size(), teachersObserved, teachersTotal, score.ratings(),
                score.average(), score.pct(), score.domains(), score.indicators(), score.distribution(),
                campuses, teachers, trend, recent);
    }

    @Transactional(readOnly = true)
    public TeacherObservationAnalyticsDto teacher(Integer teacherId, Integer districtId,
                                                  Integer academicYearId, String quarterCode) {
        ObservationService.ObservationLookups lookups = observationService.lookups();
        List<Observation> rows = observationRepository
                .findByTeacherIdOrderByObservationDateDescObservationIdDesc(teacherId).stream()
                .filter(o -> SUBMITTED.equals(o.getStatus()))
                .filter(o -> districtId == null || districtId.equals(o.getDistrictId()))
                .filter(o -> academicYearId == null || academicYearId.equals(o.getAcademicYearId()))
                .filter(o -> quarterCode == null || quarterCode.equals(o.getQuarterCode()))
                .toList();
        Map<Integer, List<ObservationRating>> ratingsByObs = ratings(rows);
        ObservationScoreDto score = observationService.score(
                ratingsByObs.values().stream().flatMap(List::stream).toList());
        Observation first = rows.isEmpty() ? null : rows.get(0);
        ObservationTeacherDto info = first == null ? null : observationService.listTeachers(
                        first.getDistrictId()).stream()
                .filter(t -> t.teacherId().equals(teacherId)).findFirst().orElse(null);

        LocalDate today = LocalDate.now();
        LocalDate cutoff = today.minusDays(28);
        LocalDate prevCutoff = today.minusDays(56);
        Double recentAvg = average(rows.stream().filter(o -> !o.getObservationDate().isBefore(cutoff)).toList(), ratingsByObs);
        Double prevAvg = average(rows.stream()
                .filter(o -> o.getObservationDate().isBefore(cutoff) && !o.getObservationDate().isBefore(prevCutoff)).toList(), ratingsByObs);
        Double delta = recentAvg == null || prevAvg == null ? null : ObservationMapper.round(recentAvg - prevAvg, 2);

        return new TeacherObservationAnalyticsDto(
                teacherId,
                info == null ? null : info.name(),
                info == null ? null : info.campusCode(),
                info == null ? null : info.campusName(),
                info == null ? null : info.subject(),
                info == null ? null : info.gradeCode(),
                rows.size(), score.ratings(), score.average(), score.pct(),
                score.domains(), score.indicators(), score.distribution(),
                observationService.toDtos(rows, lookups), trend(rows, ratingsByObs),
                prevAvg, delta);
    }

    private Double average(List<Observation> rows, Map<Integer, List<ObservationRating>> ratingsByObs) {
        List<ObservationRating> rs = rows.stream()
                .flatMap(o -> ratingsByObs.getOrDefault(o.getObservationId(), List.of()).stream()).toList();
        return observationService.score(rs).average();
    }

    private List<Observation> submitted(List<Observation> rows, Integer campusId, LocalDate from, LocalDate to) {
        return rows.stream()
                .filter(o -> SUBMITTED.equals(o.getStatus()))
                .filter(o -> campusId == null || campusId.equals(o.getCampusId()))
                .filter(o -> from == null || !o.getObservationDate().isBefore(from))
                .filter(o -> to == null || !o.getObservationDate().isAfter(to))
                .toList();
    }

    private Map<Integer, List<ObservationRating>> ratings(List<Observation> rows) {
        if (rows.isEmpty()) {
            return Map.of();
        }
        return ratingRepository.findByObservationIdIn(rows.stream().map(Observation::getObservationId).toList())
                .stream().collect(Collectors.groupingBy(ObservationRating::getObservationId));
    }

    private List<ObservationAnalyticsDto.TrendPointDto> trend(List<Observation> rows,
                                                              Map<Integer, List<ObservationRating>> ratingsByObs) {
        Map<LocalDate, List<Observation>> byWeek = new TreeMap<>();
        for (Observation o : rows) {
            LocalDate week = o.getObservationDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            byWeek.computeIfAbsent(week, k -> new ArrayList<>()).add(o);
        }
        List<ObservationAnalyticsDto.TrendPointDto> out = new ArrayList<>();
        for (Map.Entry<LocalDate, List<Observation>> e : byWeek.entrySet()) {
            List<ObservationRating> rs = e.getValue().stream()
                    .flatMap(o -> ratingsByObs.getOrDefault(o.getObservationId(), List.of()).stream()).toList();
            ObservationScoreDto s = observationService.score(rs);
            out.add(new ObservationAnalyticsDto.TrendPointDto(e.getKey().toString(), s.average(), e.getValue().size(), s.ratings()));
        }
        return out;
    }
}
