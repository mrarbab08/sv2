package com.simplify.service.observation;

import com.simplify.dto.observation.*;
import com.simplify.entity.*;
import com.simplify.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** Create/read/update/delete for classroom observations, plus the teacher directory and templates. */
@Service
public class ObservationService {

    private static final String STATUS_DRAFT = "Draft";
    private static final String STATUS_SUBMITTED = "Submitted";

    private final ObservationTemplateRepository templateRepository;
    private final ObservationRepository observationRepository;
    private final ObservationRatingRepository ratingRepository;
    private final CampusRepository campusRepository;
    private final TeacherRepository teacherRepository;
    private final UserRepository userRepository;
    private final ObservationMapper mapper;

    @PersistenceContext
    private EntityManager em;

    public ObservationService(ObservationTemplateRepository templateRepository,
                              ObservationRepository observationRepository,
                              ObservationRatingRepository ratingRepository,
                              CampusRepository campusRepository,
                              TeacherRepository teacherRepository,
                              UserRepository userRepository,
                              ObservationMapper mapper) {
        this.templateRepository = templateRepository;
        this.observationRepository = observationRepository;
        this.ratingRepository = ratingRepository;
        this.campusRepository = campusRepository;
        this.teacherRepository = teacherRepository;
        this.userRepository = userRepository;
        this.mapper = mapper;
    }

    // ------------------------------------------------------------------ templates

    @Transactional(readOnly = true)
    public List<ObservationTemplateDto> listTemplates() {
        return templateRepository.findAllByOrderByNameAsc().stream().map(mapper::toTemplateDto).toList();
    }

    @Transactional(readOnly = true)
    public Optional<ObservationTemplateDto> getTemplate(Integer templateId) {
        return templateRepository.findByTemplateId(templateId).map(mapper::toTemplateDto);
    }

    // ------------------------------------------------------------------ teacher directory

    /**
     * Teachers from S-implify records, enriched with campus and the subject/grade seen in uploaded
     * growth data. Campus comes from TeacherCampusAssignments when present, otherwise from the
     * campus on the teacher's StudentGrowthRecords. No invented values.
     */
    @Transactional(readOnly = true)
    public List<ObservationTeacherDto> listTeachers(Integer districtId) {
        Map<Integer, Campus> campusById = campusRepository.findAll().stream()
                .collect(Collectors.toMap(Campus::getCampusId, c -> c, (a, b) -> a));
        Map<String, Campus> campusByCode = campusRepository.findAll().stream()
                .filter(c -> c.getCampusCode() != null)
                .collect(Collectors.toMap(c -> c.getCampusCode().trim().toLowerCase(), c -> c, (a, b) -> a));

        Map<Integer, Integer> assignedCampus = new HashMap<>();
        em.createNativeQuery("SELECT TeacherId, CampusId FROM dbo.TeacherCampusAssignments WHERE IsActive = 1")
                .getResultList().forEach(o -> {
                    Object[] r = (Object[]) o;
                    assignedCampus.put(((Number) r[0]).intValue(), ((Number) r[1]).intValue());
                });

        Map<Integer, TeacherContext> context = loadTeacherContext(districtId, campusByCode);
        Map<Integer, long[]> activity = loadTeacherActivity();

        List<ObservationTeacherDto> out = new ArrayList<>();
        for (Teacher t : teacherRepository.findAll()) {
            if (!Boolean.TRUE.equals(t.getIsActive())) {
                continue;
            }
            TeacherContext ctx = context.get(t.getTeacherId());
            Integer campusId = assignedCampus.get(t.getTeacherId());
            if (campusId == null && ctx != null) {
                campusId = ctx.campusId();
            }
            Campus campus = campusId == null ? null : campusById.get(campusId);
            long[] act = activity.getOrDefault(t.getTeacherId(), new long[2]);
            out.add(new ObservationTeacherDto(
                    t.getTeacherId(), t.getTeacherIdExternal(), teacherName(t),
                    campus == null ? null : campus.getCampusId(),
                    campus == null ? null : campus.getCampusCode(),
                    campus == null ? null : campus.getCampusName(),
                    ctx == null ? null : ctx.subjectCode(),
                    ctx == null ? null : ctx.gradeCode(),
                    (int) act[0],
                    act[1] == 0 ? null : LocalDate.ofEpochDay(act[1]).toString()));
        }
        out.sort(Comparator.comparing(ObservationTeacherDto::campusName, Comparator.nullsLast(String::compareToIgnoreCase))
                .thenComparing(ObservationTeacherDto::name, String::compareToIgnoreCase));
        return out;
    }

    private record TeacherContext(Integer campusId, String subjectCode, String gradeCode) { }

    private Map<Integer, TeacherContext> loadTeacherContext(Integer districtId, Map<String, Campus> campusByCode) {
        Map<String, Teacher> byExternal = teacherRepository.findAll().stream()
                .filter(t -> t.getTeacherIdExternal() != null)
                .collect(Collectors.toMap(t -> t.getTeacherIdExternal().trim(), t -> t, (a, b) -> a));
        Map<String, Map<String, long[]>> stats = new HashMap<>();
        em.createNativeQuery("""
                        SELECT s.TeacherId, s.CampusCode, s.SubjectCode, s.GradeCode, COUNT(*) AS n
                        FROM dbo.StudentGrowthRecords s
                        WHERE s.DistrictId = :districtId AND s.TeacherId IS NOT NULL
                        GROUP BY s.TeacherId, s.CampusCode, s.SubjectCode, s.GradeCode
                        """)
                .setParameter("districtId", districtId)
                .getResultList().forEach(o -> {
                    Object[] r = (Object[]) o;
                    String external = String.valueOf(r[0]).trim();
                    String campusCode = r[1] == null ? "" : String.valueOf(r[1]).trim().toLowerCase();
                    String subject = r[2] == null ? null : String.valueOf(r[2]).trim();
                    String grade = r[3] == null ? null : String.valueOf(r[3]).trim();
                    long n = ((Number) r[4]).longValue();
                    Map<String, long[]> m = stats.computeIfAbsent(external, k -> new HashMap<>());
                    long[] c = m.computeIfAbsent(campusCode + "\u0001" + subject + "\u0001" + grade, k -> new long[1]);
                    c[0] += n;
                });
        Map<Integer, TeacherContext> out = new HashMap<>();
        for (Map.Entry<String, Map<String, long[]>> e : stats.entrySet()) {
            Teacher teacher = byExternal.get(e.getKey());
            if (teacher == null) {
                continue;
            }
            String best = null;
            long bestN = -1;
            for (Map.Entry<String, long[]> c : e.getValue().entrySet()) {
                if (c.getValue()[0] > bestN) {
                    bestN = c.getValue()[0];
                    best = c.getKey();
                }
            }
            if (best == null) {
                continue;
            }
            String[] parts = best.split("\u0001", -1);
            Campus campus = campusByCode.get(parts[0]);
            out.put(teacher.getTeacherId(), new TeacherContext(
                    campus == null ? null : campus.getCampusId(),
                    parts[1].isEmpty() ? null : parts[1],
                    parts[2].isEmpty() ? null : parts[2]));
        }
        return out;
    }

    /** TeacherId -> [submitted observations, last observation epoch day]. */
    private Map<Integer, long[]> loadTeacherActivity() {
        Map<Integer, long[]> out = new HashMap<>();
        em.createNativeQuery("""
                        SELECT TeacherId, COUNT(*) AS n, MAX(ObservationDate) AS lastDate
                        FROM dbo.Observations WHERE Status = 'Submitted'
                        GROUP BY TeacherId
                        """)
                .getResultList().forEach(o -> {
                    Object[] r = (Object[]) o;
                    long last = r[2] == null ? 0 : ((Date) r[2]).toLocalDate().toEpochDay();
                    out.put(((Number) r[0]).intValue(), new long[] { ((Number) r[1]).longValue(), last });
                });
        return out;
    }

    public static String teacherName(Teacher t) {
        String first = t.getFirstName() == null ? "" : t.getFirstName().trim();
        String last = t.getLastName() == null ? "" : t.getLastName().trim();
        String name = (first + " " + last).trim();
        return name.isEmpty() ? "Teacher " + t.getTeacherId() : name;
    }

    // ------------------------------------------------------------------ observations

    @Transactional(readOnly = true)
    public List<ObservationDto> list(Integer districtId, Integer academicYearId, String quarterCode,
                                     Integer campusId, Integer teacherId, String status, LocalDate from, LocalDate to) {
        List<Observation> rows = observationRepository
                .findByDistrictIdAndAcademicYearIdAndQuarterCodeOrderByObservationDateDescObservationIdDesc(
                        districtId, academicYearId, quarterCode);
        String wanted = status == null || status.isBlank() ? null : status.trim();
        List<Observation> filtered = rows.stream()
                .filter(o -> campusId == null || campusId.equals(o.getCampusId()))
                .filter(o -> teacherId == null || teacherId.equals(o.getTeacherId()))
                .filter(o -> wanted == null || wanted.equalsIgnoreCase(o.getStatus()))
                .filter(o -> from == null || !o.getObservationDate().isBefore(from))
                .filter(o -> to == null || !o.getObservationDate().isAfter(to))
                .toList();
        return toDtos(filtered, lookups());
    }

    @Transactional(readOnly = true)
    public Optional<ObservationDto> get(Integer observationId) {
        return observationRepository.findById(observationId)
                .map(o -> toDto(o, lookups(), ratingRepository.findByObservationId(observationId)));
    }

    @Transactional
    public ObservationDto create(ObservationRequest request) {
        validate(request, true);
        Observation o = new Observation();
        applyRequest(o, request);
        if (o.getCampusId() == null && o.getTeacherId() != null) {
            o.setCampusId(campusForTeacher(o.getTeacherId()));
        }
        if (o.getGradeCode() == null && o.getTeacherId() != null) {
            Teacher t = teacherRepository.findById(o.getTeacherId()).orElse(null);
            if (t != null) {
                TeacherContext ctx = loadTeacherContext(o.getDistrictId(), campusByCode()).get(t.getTeacherId());
                if (ctx != null) {
                    o.setGradeCode(ctx.gradeCode());
                    if (o.getSubject() == null) {
                        o.setSubject(ctx.subjectCode());
                    }
                }
            }
        }
        if (STATUS_SUBMITTED.equals(o.getStatus()) && o.getPreviousActionStep() == null) {
            o.setPreviousActionStep(lastActionStep(o.getTeacherId(), null));
        }
        Observation saved = observationRepository.save(o);
        List<ObservationRating> ratings = buildRatings(saved, request);
        ratingRepository.saveAll(ratings);
        return get(saved.getObservationId()).orElseThrow();
    }

    @Transactional
    public ObservationDto update(Integer observationId, ObservationRequest request) {
        validate(request, false);
        Observation existing = observationRepository.findById(observationId)
                .orElseThrow(() -> new IllegalArgumentException("Observation not found: " + observationId));
        applyRequest(existing, request);
        if (STATUS_SUBMITTED.equals(existing.getStatus()) && existing.getSubmittedAt() == null) {
            existing.setSubmittedAt(Instant.now());
        }
        if (STATUS_SUBMITTED.equals(existing.getStatus()) && existing.getPreviousActionStep() == null) {
            existing.setPreviousActionStep(lastActionStep(existing.getTeacherId(), observationId));
        }
        observationRepository.save(existing);
        ratingRepository.deleteByObservationId(observationId);
        ratingRepository.flush();
        ratingRepository.saveAll(buildRatings(existing, request));
        return get(observationId).orElseThrow();
    }

    @Transactional
    public void delete(Integer observationId) {
        if (!observationRepository.existsById(observationId)) {
            throw new IllegalArgumentException("Observation not found: " + observationId);
        }
        ratingRepository.deleteByObservationId(observationId);
        observationRepository.deleteById(observationId);
    }

    private void validate(ObservationRequest r, boolean requireContext) {
        if (requireContext) {
            if (r.getDistrictId() == null) throw new IllegalArgumentException("districtId is required");
            if (r.getAcademicYearId() == null) throw new IllegalArgumentException("academicYearId is required");
            if (r.getQuarterCode() == null || r.getQuarterCode().isBlank()) throw new IllegalArgumentException("quarterCode is required");
        }
        if (r.getTeacherId() == null) throw new IllegalArgumentException("teacherId is required");
        if (r.getObserverUserId() == null) throw new IllegalArgumentException("observerUserId is required");
        if (r.getTemplateId() == null) throw new IllegalArgumentException("templateId is required");
        if (r.getObservationDate() == null) throw new IllegalArgumentException("observationDate is required");
    }

    private void applyRequest(Observation o, ObservationRequest r) {
        if (r.getDistrictId() != null) o.setDistrictId(r.getDistrictId());
        if (r.getAcademicYearId() != null) o.setAcademicYearId(r.getAcademicYearId());
        if (r.getQuarterCode() != null) o.setQuarterCode(r.getQuarterCode().trim());
        if (r.getCampusId() != null) o.setCampusId(r.getCampusId());
        o.setTeacherId(r.getTeacherId());
        o.setObserverUserId(r.getObserverUserId());
        o.setTemplateId(r.getTemplateId());
        o.setSubject(r.getSubject() == null ? null : r.getSubject().trim());
        o.setGradeCode(r.getGradeCode() == null ? null : r.getGradeCode().trim());
        o.setObservationDate(r.getObservationDate());
        o.setNotes(r.getNotes());
        o.setPraise(r.getPraise());
        o.setAreaOfGrowth(r.getAreaOfGrowth());
        o.setNextActionStep(r.getNextActionStep());
        if (r.getPreviousActionStep() != null) o.setPreviousActionStep(r.getPreviousActionStep());
        String status = r.getStatus() == null ? STATUS_DRAFT : r.getStatus().trim();
        o.setStatus(STATUS_SUBMITTED.equalsIgnoreCase(status) ? STATUS_SUBMITTED : STATUS_DRAFT);
        if (STATUS_SUBMITTED.equals(o.getStatus())) {
            if (isBlank(o.getPraise()) || isBlank(o.getAreaOfGrowth()) || isBlank(o.getNextActionStep())) {
                throw new IllegalArgumentException("Praise, area of growth and next action step are required to submit");
            }
            if (o.getSubmittedAt() == null) o.setSubmittedAt(Instant.now());
        }
        o.setUpdatedBy(o.getUpdatedBy() == null ? "portal" : o.getUpdatedBy());
    }

    private List<ObservationRating> buildRatings(Observation o, ObservationRequest r) {
        ObservationTemplate template = templateRepository.findByTemplateId(o.getTemplateId())
                .orElseThrow(() -> new IllegalArgumentException("Template not found: " + o.getTemplateId()));
        Map<Integer, ObservationTemplateQuestion> questionById = new HashMap<>();
        Map<Integer, String> domainByQuestion = new HashMap<>();
        for (ObservationTemplateSection s : template.getSections()) {
            for (ObservationTemplateQuestion q : s.getQuestions()) {
                questionById.put(q.getQuestionId(), q);
                domainByQuestion.put(q.getQuestionId(), s.getDomainCode());
            }
        }
        List<ObservationRating> out = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        if (r.getRatings() != null) {
            for (ObservationRequest.RatingRequest rr : r.getRatings()) {
                if (rr.getQuestionId() == null || !questionById.containsKey(rr.getQuestionId())) {
                    continue;
                }
                if (rr.getRating() != null && (rr.getRating() < 1 || rr.getRating() > 4)) {
                    throw new IllegalArgumentException("Rating must be 1-4 or N/A for question " + rr.getQuestionId());
                }
                if (!seen.add(rr.getQuestionId())) {
                    continue;
                }
                ObservationTemplateQuestion q = questionById.get(rr.getQuestionId());
                ObservationRating entity = new ObservationRating();
                entity.setObservationId(o.getObservationId());
                entity.setQuestionId(q.getQuestionId());
                entity.setDomainCode(domainByQuestion.get(q.getQuestionId()));
                entity.setIndicatorName(q.getName());
                entity.setRating(rr.getRating());
                entity.setComment(trimMax(rr.getComment(), 1000));
                out.add(entity);
            }
        }
        if (STATUS_SUBMITTED.equals(o.getStatus())) {
            for (ObservationTemplateQuestion q : questionById.values()) {
                if (Boolean.TRUE.equals(q.getIsRequired()) && !Boolean.FALSE.equals(q.getIsActive()) && !seen.contains(q.getQuestionId())) {
                    throw new IllegalArgumentException("All required indicators must be rated (or marked N/A) to submit: " + q.getName());
                }
            }
        }
        return out;
    }

    private String lastActionStep(Integer teacherId, Integer excludeObservationId) {
        return observationRepository.findByTeacherIdOrderByObservationDateDescObservationIdDesc(teacherId).stream()
                .filter(o -> STATUS_SUBMITTED.equals(o.getStatus()))
                .filter(o -> excludeObservationId == null || !excludeObservationId.equals(o.getObservationId()))
                .map(Observation::getNextActionStep)
                .filter(s -> s != null && !s.isBlank())
                .findFirst().orElse(null);
    }

    private Integer campusForTeacher(Integer teacherId) {
        Map<String, Campus> byCode = campusByCode();
        TeacherContext ctx = null;
        Teacher t = teacherRepository.findById(teacherId).orElse(null);
        if (t != null) {
            ctx = loadTeacherContext(1, byCode).get(t.getTeacherId());
        }
        return ctx == null ? null : ctx.campusId();
    }

    private Map<String, Campus> campusByCode() {
        return campusRepository.findAll().stream()
                .filter(c -> c.getCampusCode() != null)
                .collect(Collectors.toMap(c -> c.getCampusCode().trim().toLowerCase(), c -> c, (a, b) -> a));
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String trimMax(String s, int max) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    // ------------------------------------------------------------------ shared helpers

    public record ObservationLookups(Map<Integer, Campus> campuses, Map<Integer, Teacher> teachers,
                                     Map<Integer, String> userNames,
                                     Map<Integer, ObservationTemplate> templates) { }

    @Transactional(readOnly = true)
    public ObservationLookups lookups() {
        Map<Integer, Campus> campuses = campusRepository.findAll().stream()
                .collect(Collectors.toMap(Campus::getCampusId, c -> c, (a, b) -> a));
        Map<Integer, Teacher> teachers = teacherRepository.findAll().stream()
                .collect(Collectors.toMap(Teacher::getTeacherId, t -> t, (a, b) -> a));
        Map<Integer, String> users = userRepository.findAll().stream()
                .collect(Collectors.toMap(User::getUserId, ObservationService::userName, (a, b) -> a));
        Map<Integer, ObservationTemplate> templates = templateRepository.findAll().stream()
                .collect(Collectors.toMap(ObservationTemplate::getTemplateId, t -> t, (a, b) -> a));
        return new ObservationLookups(campuses, teachers, users, templates);
    }

    private static String userName(User u) {
        if (u.getDisplayName() != null && !u.getDisplayName().isBlank()) return u.getDisplayName().trim();
        String name = ((u.getFirstName() == null ? "" : u.getFirstName()) + " " + (u.getLastName() == null ? "" : u.getLastName())).trim();
        return name.isEmpty() ? u.getEmail() : name;
    }

    public List<ObservationDto> toDtos(List<Observation> observations, ObservationLookups lookups) {
        if (observations.isEmpty()) return List.of();
        Map<Integer, List<ObservationRating>> ratings = ratingRepository
                .findByObservationIdIn(observations.stream().map(Observation::getObservationId).toList())
                .stream().collect(Collectors.groupingBy(ObservationRating::getObservationId));
        return observations.stream()
                .map(o -> toDto(o, lookups, ratings.getOrDefault(o.getObservationId(), List.of())))
                .toList();
    }

    public ObservationDto toDto(Observation o, ObservationLookups lookups, List<ObservationRating> ratings) {
        Campus campus = o.getCampusId() == null ? null : lookups.campuses().get(o.getCampusId());
        Teacher teacher = lookups.teachers().get(o.getTeacherId());
        ObservationTemplate template = lookups.templates().get(o.getTemplateId());
        return mapper.toDto(o, template,
                campus == null ? null : campus.getCampusName(),
                teacher == null ? null : teacherName(teacher),
                lookups.userNames().get(o.getObserverUserId()),
                ratings);
    }

    public ObservationScoreDto score(List<ObservationRating> ratings) {
        return mapper.score(ratings);
    }
}
