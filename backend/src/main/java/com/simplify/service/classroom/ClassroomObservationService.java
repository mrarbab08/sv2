package com.simplify.service.classroom;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simplify.config.JwtAuthenticationDetails;
import com.simplify.entity.*;
import com.simplify.repository.*;
import com.simplify.service.user.CurrentUserService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Adapter between the embedded Classroom Observation page (V5 contract) and the
 * original S-implify SQL Server tables. All values come from real district data;
 * empty results are returned as empty collections, never as invented samples.
 */
@Service
public class ClassroomObservationService {

    private static final Logger log = LoggerFactory.getLogger(ClassroomObservationService.class);

    private static final List<String> GRADE_ORDER = List.of(
            "K", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12");

    private final ObservationTemplateRepository templateRepository;
    private final ObservationRepository observationRepository;
    private final ObservationRatingRepository ratingRepository;
    private final CampusRepository campusRepository;
    private final CampusCategoryRepository campusCategoryRepository;
    private final TeacherRepository teacherRepository;
    private final UserRepository userRepository;
    private final UserRoleAssignmentRepository roleAssignmentRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository quarterRepository;
    private final ObservationTemplateVersionRepository versionRepository;
    private final ObservationTemplateDraftRepository draftRepository;
    private final ObservationSettingRepository settingRepository;
    private final ObservationUploadRepository uploadRepository;
    private final ObservationTeacherProfileRepository teacherProfileRepository;
    private final ObservationTeacherAliasRepository teacherAliasRepository;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @PersistenceContext
    private EntityManager em;

    public ClassroomObservationService(
            ObservationTemplateRepository templateRepository,
            ObservationRepository observationRepository,
            ObservationRatingRepository ratingRepository,
            CampusRepository campusRepository,
            CampusCategoryRepository campusCategoryRepository,
            TeacherRepository teacherRepository,
            UserRepository userRepository,
            UserRoleAssignmentRepository roleAssignmentRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            DistrictQuarterRepository quarterRepository,
            ObservationTemplateVersionRepository versionRepository,
            ObservationTemplateDraftRepository draftRepository,
            ObservationSettingRepository settingRepository,
            ObservationUploadRepository uploadRepository,
            ObservationTeacherProfileRepository teacherProfileRepository,
            ObservationTeacherAliasRepository teacherAliasRepository,
            CurrentUserService currentUserService) {
        this.templateRepository = templateRepository;
        this.observationRepository = observationRepository;
        this.ratingRepository = ratingRepository;
        this.campusRepository = campusRepository;
        this.campusCategoryRepository = campusCategoryRepository;
        this.teacherRepository = teacherRepository;
        this.userRepository = userRepository;
        this.roleAssignmentRepository = roleAssignmentRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.quarterRepository = quarterRepository;
        this.versionRepository = versionRepository;
        this.draftRepository = draftRepository;
        this.settingRepository = settingRepository;
        this.uploadRepository = uploadRepository;
        this.teacherProfileRepository = teacherProfileRepository;
        this.teacherAliasRepository = teacherAliasRepository;
        this.currentUserService = currentUserService;
    }

    // ------------------------------------------------------------------ viewer + scope

    record Viewer(String mode, String name, String roleName, Integer userId,
                  Integer districtId, Integer campusId, Integer teacherId) { }

    Viewer viewer() {
        User user = currentUserService.getCurrentUser()
                .orElseThrow(() -> new ClassroomObservationForbiddenException(
                        "Your portal account could not be resolved. Sign in again."));
        JwtAuthenticationDetails jwt = currentUserService.getCurrentJwtDetails().orElse(null);
        List<UserRoleAssignment> assignments = currentUserService.getCurrentUserActiveAssignments();

        String roleName = jwt != null && notBlank(jwt.roleName())
                ? jwt.roleName()
                : assignments.isEmpty() ? "" : roleName(assignments.get(0));
        String mode = modeFor(roleName);

        Integer districtId = jwt == null ? null : jwt.districtId();
        Integer campusId = jwt == null ? null : jwt.campusId();
        Integer teacherId = jwt == null ? null : jwt.teacherId();

        if (districtId == null) {
            districtId = assignments.stream()
                    .map(UserRoleAssignment::getDistrictId)
                    .filter(Objects::nonNull)
                    .findFirst().orElse(null);
        }
        if (campusId == null && "principal".equals(mode)) {
            campusId = assignments.stream()
                    .filter(a -> "principal".equalsIgnoreCase(roleName(a)))
                    .map(UserRoleAssignment::getCampusId)
                    .filter(Objects::nonNull)
                    .findFirst().orElse(null);
        }
        if (teacherId == null && "teacher".equals(mode)) {
            teacherId = assignments.stream()
                    .filter(a -> "teacher".equalsIgnoreCase(roleName(a)))
                    .map(UserRoleAssignment::getTeacherId)
                    .filter(Objects::nonNull)
                    .findFirst().orElse(null);
            if (teacherId == null) {
                teacherId = teacherProfileRepository.findAll().stream()
                        .filter(p -> p.getEmail() != null && p.getEmail().equalsIgnoreCase(user.getEmail()))
                        .map(ObservationTeacherProfile::getTeacherId)
                        .findFirst().orElse(null);
            }
        }

        Campus campus = campusId == null ? null : campusRepository.findById(campusId).orElse(null);
        if (districtId == null && campus != null) {
            districtId = campus.getDistrictId();
        }
        if (districtId == null && !isSuperAdminRole(roleName)) {
            // H3 stays fail-closed: unknown roles and district-less non-SuperAdmin accounts
            // are denied. SuperAdmin is platform-wide and has no district by design.
            throw new ClassroomObservationForbiddenException(
                    "Your account is not linked to a district. Ask an administrator to assign one.");
        }
        if ("teacher".equals(mode) && campusId == null && teacherId != null) {
            Teacher teacher = teacherRepository.findById(teacherId).orElse(null);
            if (teacher != null) {
                Campus teacherCampus = campusForTeacherAnyYear(teacher, districtId);
                if (teacherCampus != null) campusId = teacherCampus.getCampusId();
            }
        }
        if ("principal".equals(mode) && campusId == null) {
            throw new ClassroomObservationForbiddenException(
                    "Your principal account is not linked to a campus.");
        }
        // Per-user feature flag (same assignment field the Users form edits). Only the
        // Principal role is gated; every other role keeps its current access.
        if ("principal".equals(mode) && jwt != null && jwt.userRoleAssignmentId() != null) {
            boolean allowed = assignments.stream()
                    .filter(a -> Objects.equals(a.getUserRoleAssignmentId(), jwt.userRoleAssignmentId()))
                    .findFirst()
                    .map(a -> !Boolean.FALSE.equals(a.getClassroomObservationAccess()))
                    .orElse(true);
            if (!allowed) {
                throw new ClassroomObservationForbiddenException(
                        "Classroom Observation is not enabled for your account.");
            }
        }
        if ("teacher".equals(mode) && teacherId == null) {
            throw new ClassroomObservationForbiddenException(
                    "Your teacher account is not linked to a teacher record.");
        }
        return new Viewer(mode, displayName(user), roleName, user.getUserId(), districtId, campusId, teacherId);
    }

    private static String modeFor(String roleName) {
        String r = roleName == null ? "" : roleName.trim().toLowerCase(Locale.ROOT);
        return switch (r) {
            case "teacher" -> "teacher";
            case "principal" -> "principal";
            case "districtadmin", "superadmin" -> "district";
            default -> throw new ClassroomObservationForbiddenException(
                    "Your account role is not recognised.");
        };
    }

    private static String roleName(UserRoleAssignment assignment) {
        return assignment.getRole() == null ? "" : assignment.getRole().getRoleName();
    }

    private static String displayName(User user) {
        if (notBlank(user.getDisplayName())) return user.getDisplayName().trim();
        String name = ((user.getFirstName() == null ? "" : user.getFirstName().trim()) + " "
                + (user.getLastName() == null ? "" : user.getLastName().trim())).trim();
        return name.isEmpty() ? user.getEmail() : name;
    }

    // ------------------------------------------------------------------ bootstrap

    @Transactional(readOnly = true)
    public Map<String, Object> bootstrap(Integer academicYearId) {
        AcademicYear year = requireYear(academicYearId);
        Viewer v = viewer();
        Map<Integer, Campus> campusById = campusRepository.findAll().stream()
                .collect(Collectors.toMap(Campus::getCampusId, c -> c, (a, b) -> a));
        Map<String, Campus> campusByCode = campusRepository.findAll().stream()
                .filter(c -> c.getCampusCode() != null)
                .collect(Collectors.toMap(c -> c.getCampusCode().trim().toLowerCase(Locale.ROOT), c -> c, (a, b) -> a));

        List<ObservationTemplate> templates = templateRepository.findAllByOrderByNameAsc();
        Map<Integer, String> questionKeyById = new HashMap<>();
        for (ObservationTemplate t : templates) {
            for (ObservationTemplateSection s : t.getSections()) {
                for (ObservationTemplateQuestion q : s.getQuestions()) {
                    questionKeyById.put(q.getQuestionId(), q.getQuestionKey());
                }
            }
        }

        Map<Integer, String> principalByCampus = principalNames();

        List<Map<String, Object>> campuses = campusRepository.findAll().stream()
                .filter(c -> Boolean.TRUE.equals(c.getIsActive()))
                .filter(c -> scopeCampus(v, c))
                .sorted(Comparator.comparing(Campus::getCampusName, String.CASE_INSENSITIVE_ORDER))
                .map(c -> campusMap(c, principalByCampus.get(c.getCampusId())))
                .toList();

        // The database returns only this district + year + role scope; the page never
        // receives another year's roster and filters it down in the browser.
        List<Map<String, Object>> teachers = teacherRows(v, year, campusById, campusByCode);

        List<Observation> observations = observationsFor(v, year);
        Map<Integer, List<ObservationRating>> ratingsByObservation = observations.isEmpty()
                ? Map.of()
                : ratingRepository.findByObservationIdIn(observations.stream()
                        .map(Observation::getObservationId).toList()).stream()
                .collect(Collectors.groupingBy(ObservationRating::getObservationId));

        Map<Integer, String> userNames = userRepository.findAll().stream()
                .collect(Collectors.toMap(User::getUserId, ClassroomObservationService::displayName, (a, b) -> a));
        Map<Integer, String> userRoles = observerRoles();

        List<Map<String, Object>> observationRows = observations.stream().map(o -> {
            ObservationTemplate template = o.getTemplateId() == null ? null
                    : templates.stream().filter(t -> t.getTemplateId().equals(o.getTemplateId())).findFirst().orElse(null);
            String templateKey = template == null ? null : template.getTemplateKey();
            String campusCode = o.getCampusId() == null ? null : campusById.get(o.getCampusId()) == null
                    ? null : campusById.get(o.getCampusId()).getCampusCode();
            return observationMap(o,
                    ratingsByObservation.getOrDefault(o.getObservationId(), List.of()),
                    questionKeyById, templateKey, campusCode,
                    userNames.get(o.getObserverUserId()), userRoles.get(o.getObserverUserId()));
        }).toList();

        return obj(
                "viewer", obj(
                        "mode", v.mode(),
                        "name", v.name(),
                        "roleName", v.roleName(),
                        "teacherId", v.teacherId(),
                        "campusId", v.campusId()),
                "academicYear", obj(
                        "id", year.getAcademicYearId(),
                        "label", year.getYearLabel(),
                        "startDate", year.getStartDate() == null ? null : year.getStartDate().toString(),
                        "endDate", year.getEndDate() == null ? null : year.getEndDate().toString()),
                "campuses", campuses,
                "teachers", teachers,
                "templates", templateMaps(templates),
                "versions", versionMaps(templates),
                "drafts", draftMap(v, templates),
                "observations", observationRows,
                "uploads", uploadMaps(v, year),
                "settings", settingsMap(v.districtId()),
                "districtName", districtName(v.districtId()));
    }

    private List<Observation> observationsFor(Viewer v, AcademicYear year) {
        if ("principal".equals(v.mode())) {
            return observationRepository
                    .findByDistrictIdAndAcademicYearIdAndCampusIdOrderByObservationDateDescObservationIdDesc(
                            v.districtId(), year.getAcademicYearId(), v.campusId());
        }
        if ("teacher".equals(v.mode())) {
            return observationRepository
                    .findByDistrictIdAndAcademicYearIdAndTeacherIdOrderByObservationDateDescObservationIdDesc(
                            v.districtId(), year.getAcademicYearId(), v.teacherId());
        }
        return observationRepository
                .findByDistrictIdAndAcademicYearIdOrderByObservationDateDescObservationIdDesc(
                        v.districtId(), year.getAcademicYearId());
    }

    private boolean scopeCampus(Viewer v, Campus c) {
        if ("district".equals(v.mode())) return true;
        return Objects.equals(v.campusId(), c.getCampusId());
    }

    private Map<String, Object> campusMap(Campus c, String principal) {
        return obj(
                "code", c.getCampusCode(),
                "name", c.getCampusName(),
                "level", campusLevel(c),
                "principal", principal == null ? "" : principal);
    }

    private String campusLevel(Campus campus) {
        CampusCategory category = campusCategoryRepository.findById(campus.getCampusCategoryId()).orElse(null);
        if (category == null) return "";
        String code = category.getCategoryCode() == null ? "" : category.getCategoryCode().trim().toUpperCase(Locale.ROOT);
        return switch (code) {
            case "ECA" -> "Early Childhood";
            case "ES" -> "Elementary";
            case "MS" -> "Middle School";
            case "HS" -> "High School";
            default -> category.getCategoryName() == null ? "" : category.getCategoryName();
        };
    }

    @SuppressWarnings("unchecked")
    private Map<Integer, String> principalNames() {
        Map<Integer, String> out = new HashMap<>();
        List<Object[]> rows = em.createNativeQuery("""
                        SELECT ura.CampusId, u.DisplayName, u.FirstName, u.LastName, u.Email
                        FROM dbo.UserRoleAssignments ura
                        JOIN dbo.Users u ON u.UserId = ura.UserId
                        JOIN dbo.Roles r ON r.RoleId = ura.RoleId
                        WHERE ura.IsActive = 1 AND ura.CampusId IS NOT NULL AND r.RoleName = 'Principal'
                        ORDER BY ura.UserRoleAssignmentId
                        """).getResultList();
        for (Object row : rows) {
            Object[] r = (Object[]) row;
            Integer campusId = number(r[0]);
            if (campusId == null || out.containsKey(campusId)) continue;
            String name = r[1] == null ? "" : String.valueOf(r[1]).trim();
            if (name.isEmpty()) {
                name = ((r[2] == null ? "" : String.valueOf(r[2]).trim()) + " "
                        + (r[3] == null ? "" : String.valueOf(r[3]).trim())).trim();
            }
            if (name.isEmpty() && r[4] != null) name = String.valueOf(r[4]);
            out.put(campusId, name);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private Map<Integer, String> observerRoles() {
        Map<Integer, String> out = new HashMap<>();
        List<Object[]> rows = em.createNativeQuery("""
                        SELECT ura.UserId, r.RoleName
                        FROM dbo.UserRoleAssignments ura
                        JOIN dbo.Roles r ON r.RoleId = ura.RoleId
                        WHERE ura.IsActive = 1
                        ORDER BY ura.UserRoleAssignmentId
                        """).getResultList();
        for (Object row : rows) {
            Object[] r = (Object[]) row;
            Integer userId = number(r[0]);
            if (userId != null) out.putIfAbsent(userId, r[1] == null ? "" : String.valueOf(r[1]));
        }
        return out;
    }

    // ------------------------------------------------------------------ teacher directory

    private List<Map<String, Object>> teacherRows(Viewer v, AcademicYear year,
                                                  Map<Integer, Campus> campusById,
                                                  Map<String, Campus> campusByCode) {
        List<ObservationTeacherProfile> profiles;
        if ("principal".equals(v.mode())) {
            profiles = teacherProfileRepository.findByDistrictIdAndAcademicYearIdAndCampusId(
                    v.districtId(), year.getAcademicYearId(), v.campusId());
        } else if ("teacher".equals(v.mode())) {
            profiles = teacherProfileRepository.findByDistrictIdAndAcademicYearIdAndTeacherId(
                    v.districtId(), year.getAcademicYearId(), v.teacherId());
        } else {
            profiles = teacherProfileRepository.findByDistrictIdAndAcademicYearId(
                    v.districtId(), year.getAcademicYearId());
        }
        if (profiles.isEmpty()) return List.of();

        Map<Integer, Teacher> teachers = teacherRepository.findAllById(
                        profiles.stream().map(ObservationTeacherProfile::getTeacherId).toList()).stream()
                .collect(Collectors.toMap(Teacher::getTeacherId, t -> t, (a, b) -> a));

        return profiles.stream()
                .map(p -> teacherRow(p, teachers.get(p.getTeacherId()), campusById, campusByCode))
                .sorted(Comparator.comparing((Map<String, Object> t) -> String.valueOf(t.get("lastName")),
                                String.CASE_INSENSITIVE_ORDER)
                        .thenComparing((Map<String, Object> t) -> String.valueOf(t.get("firstName")),
                                String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private Map<String, Object> teacherRow(ObservationTeacherProfile profile, Teacher teacher,
                                           Map<Integer, Campus> campusById,
                                           Map<String, Campus> campusByCode) {
        String firstName = notBlank(profile.getFirstName()) ? profile.getFirstName().trim()
                : teacher == null ? "" : nullToEmpty(teacher.getFirstName());
        String lastName = notBlank(profile.getLastName()) ? profile.getLastName().trim()
                : teacher == null ? "" : nullToEmpty(teacher.getLastName());
        String instructorId = notBlank(profile.getInstructorId()) ? profile.getInstructorId().trim()
                : teacher == null ? null : teacher.getTeacherIdExternal();

        Integer campusId = profile.getCampusId();
        if (campusId == null && teacher != null) {
            Campus derived = campusForTeacher(teacher, profile.getDistrictId(), profile.getAcademicYearId());
            campusId = derived == null ? null : derived.getCampusId();
        }
        Campus campus = campusId == null ? null : campusById.get(campusId);
        if (campus == null && teacher != null) {
            campus = campusForTeacher(teacher, profile.getDistrictId(), profile.getAcademicYearId());
        }
        String campusCode = campus == null ? null : campus.getCampusCode();

        List<String> grades = parseGrades(profile.getGradesCsv());
        List<String> subjects = normalizeSubjects(parseCsv(profile.getSubjectsCsv()));
        String subject = subjects.isEmpty() ? null : subjects.get(0);
        String grade = grades.isEmpty() ? null : grades.get(0);

        String status = notBlank(profile.getStatus()) ? profile.getStatus().trim().toLowerCase(Locale.ROOT)
                : teacher != null && Boolean.FALSE.equals(teacher.getIsActive()) ? "inactive" : "active";
        String source = notBlank(profile.getSource()) ? profile.getSource() : "S-implify growth data";
        Instant updatedAt = profile.getUpdatedAt() != null ? profile.getUpdatedAt()
                : teacher == null ? null : teacher.getUpdatedAt();

        String name = (firstName + " " + lastName).trim();
        if (name.isEmpty()) name = instructorId == null ? "Teacher " + profile.getTeacherId() : instructorId;

        return obj(
                "id", profile.getTeacherId(),
                "instructorId", instructorId == null ? "" : instructorId,
                "firstName", firstName,
                "lastName", lastName,
                "name", name,
                "email", profile.getEmail() == null ? "" : profile.getEmail(),
                "teaId", profile.getTeaId() == null ? "" : profile.getTeaId(),
                "campusCode", campusCode,
                "grades", grades,
                "subjects", subjects,
                "grade", grade,
                "subject", subject,
                "lessonTypes", lessonTypes(subjects, grades, null),
                "status", status,
                "source", source,
                "updatedAt", updatedAt == null ? null : updatedAt.toString().substring(0, 10));
    }

    private Map<String, Object> profileRow(ObservationTeacherProfile profile, Integer districtId) {
        Map<Integer, Campus> campusById = campusRepository.findAll().stream()
                .collect(Collectors.toMap(Campus::getCampusId, c -> c, (a, b) -> a));
        Map<String, Campus> campusByCode = campusRepository.findAll().stream()
                .filter(c -> c.getCampusCode() != null)
                .collect(Collectors.toMap(c -> c.getCampusCode().trim().toLowerCase(Locale.ROOT), c -> c, (a, b) -> a));
        Teacher teacher = teacherRepository.findById(profile.getTeacherId()).orElse(null);
        return teacherRow(profile, teacher, campusById, campusByCode);
    }

    private static List<String> profileGrades(ObservationTeacherProfile profile) {
        return profile == null ? List.of() : parseGrades(profile.getGradesCsv());
    }

    private static List<String> profileSubjects(ObservationTeacherProfile profile) {
        return profile == null ? List.of() : normalizeSubjects(parseCsv(profile.getSubjectsCsv()));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static List<String> parseGrades(String csv) {
        List<String> values = parseCsv(csv);
        List<String> out = new ArrayList<>();
        for (String g : GRADE_ORDER) {
            if (values.stream().anyMatch(x -> x.equalsIgnoreCase(g))) out.add(g);
        }
        return out;
    }

    private static List<String> parseCsv(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        return Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private static List<String> normalizeSubjects(List<String> values) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String value : values) {
            String subject = mappedSubject(value);
            if (subject != null) out.add(subject);
        }
        return new ArrayList<>(out);
    }

    private static String mappedSubject(String code) {
        if (code == null) return null;
        String s = code.trim().toUpperCase(Locale.ROOT);
        if (s.equals("MATH") || s.equals("ALG1")) return "Math";
        if (s.equals("RLA") || s.equals("ENG1") || s.equals("ENG2") || s.equals("ELA")) return "RLA";
        return null;
    }

    private static String normalizeGrade(String code) {
        if (code == null) return null;
        String g = code.trim();
        if (g.equalsIgnoreCase("K") || g.equalsIgnoreCase("KG") || g.equals("0")) return "K";
        for (String grade : GRADE_ORDER) {
            if (grade.equalsIgnoreCase(g)) return grade;
        }
        return null;
    }

    private static List<String> lessonTypes(List<String> subjects, List<String> grades, Object ignored) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (subjects.contains("Math")) out.add("Math");
        if (subjects.contains("RLA")) {
            Set<String> rlaGrades = new LinkedHashSet<>(grades);
            boolean k3 = rlaGrades.stream().anyMatch(g -> List.of("K", "1", "2", "3").contains(g));
            boolean upper = rlaGrades.stream().anyMatch(g -> !List.of("K", "1", "2", "3").contains(g));
            if (k3) out.add("Foundational Skills");
            if (upper || rlaGrades.isEmpty()) out.add("Comprehension");
        }
        return new ArrayList<>(out);
    }

    private static String teacherName(Teacher teacher) {
        String name = ((teacher.getFirstName() == null ? "" : teacher.getFirstName().trim()) + " "
                + (teacher.getLastName() == null ? "" : teacher.getLastName().trim())).trim();
        return name.isEmpty() ? "Teacher " + teacher.getTeacherId() : name;
    }

    // ------------------------------------------------------------------ observations

    @Transactional
    public Map<String, Object> saveObservation(Integer academicYearId, Map<String, Object> body) {
        AcademicYear year = requireYear(academicYearId);
        Viewer v = viewer();
        if ("teacher".equals(v.mode())) {
            throw new ClassroomObservationForbiddenException(
                    "Teachers can view their observations but cannot create or edit one.");
        }

        Map<String, Object> feedback = asMap(body.get("feedback"));
        Integer requestedId = integer(body.get("id"));
        Observation observation;
        boolean creating = requestedId == null || requestedId <= 0;
        if (!creating) {
            observation = observationRepository.findById(requestedId)
                    .orElseThrow(() -> new IllegalArgumentException("Observation not found: " + requestedId));
            if (!Objects.equals(v.districtId(), observation.getDistrictId())) {
                throw new ClassroomObservationForbiddenException("This observation belongs to another district.");
            }
            if (!Objects.equals(year.getAcademicYearId(), observation.getAcademicYearId())) {
                throw new ClassroomObservationForbiddenException(
                        "This observation belongs to a different academic year. Switch to that year to edit it.");
            }
            if ("principal".equals(v.mode()) && !Objects.equals(v.campusId(), observation.getCampusId())) {
                throw new ClassroomObservationForbiddenException("You can only edit observations at your campus.");
            }
            if (!"district".equals(v.mode()) && !Objects.equals(v.userId(), observation.getObserverUserId())) {
                throw new ClassroomObservationForbiddenException("Only the observer who saved this draft can edit it.");
            }
            if ("Submitted".equalsIgnoreCase(observation.getStatus())) {
                throw new IllegalArgumentException("Submitted observations are read-only.");
            }
        } else {
            observation = new Observation();
            observation.setDistrictId(v.districtId());
            observation.setObserverUserId(v.userId());
            observation.setAcademicYearId(year.getAcademicYearId());
            DistrictQuarter quarter = currentQuarter(v.districtId(), year.getAcademicYearId());
            observation.setQuarterCode(quarter.getQuarterCode());
        }

        Integer teacherId = integer(body.get("teacherId"));
        if (teacherId == null && !creating) teacherId = observation.getTeacherId();
        if (teacherId == null) throw new IllegalArgumentException("Choose a teacher before saving.");
        Integer resolvedTeacherId = teacherId;
        Teacher teacher = teacherRepository.findById(resolvedTeacherId)
                .orElseThrow(() -> new IllegalArgumentException("Teacher not found: " + resolvedTeacherId));
        ObservationTeacherProfile teacherProfile = teacherProfileRepository
                .findByTeacherIdAndAcademicYearId(teacher.getTeacherId(), year.getAcademicYearId())
                .orElseThrow(() -> new IllegalArgumentException(
                        teacherName(teacher) + " is not on the " + year.getYearLabel() + " teacher roster."));
        assertSameDistrict(v, teacherProfile);
        if (creating && "inactive".equalsIgnoreCase(teacherProfile.getStatus())) {
            throw new IllegalArgumentException(teacherName(teacher) + " is inactive for " + year.getYearLabel()
                    + " and cannot be observed.");
        }

        String campusCode = text(body.get("campusCode"));
        Campus campus = campusCode == null ? null : campusByCode(v.districtId(), campusCode);
        if (campus == null && observation.getCampusId() != null) {
            campus = campusRepository.findById(observation.getCampusId()).orElse(null);
        }
        if (campus == null) campus = campusForTeacher(teacher, v.districtId(), year.getAcademicYearId());
        if (campus == null) throw new IllegalArgumentException("Choose a campus before saving.");
        if ("principal".equals(v.mode()) && !Objects.equals(campus.getCampusId(), v.campusId())) {
            throw new ClassroomObservationForbiddenException("You can only observe teachers at your campus.");
        }
        if ("principal".equals(v.mode())) {
            Campus teacherCampus = campusForTeacher(teacher, v.districtId(), year.getAcademicYearId());
            if (teacherCampus != null && !Objects.equals(teacherCampus.getCampusId(), v.campusId())) {
                throw new ClassroomObservationForbiddenException("That teacher belongs to another campus.");
            }
        }

        String templateKey = text(body.get("templateId"));
        ObservationTemplate template;
        if (templateKey != null) {
            template = templateRepository.findByTemplateKey(templateKey)
                    .orElseThrow(() -> new IllegalArgumentException("Observation tool not found: " + templateKey));
        } else if (observation.getTemplateId() != null) {
            template = templateRepository.findById(observation.getTemplateId())
                    .orElseThrow(() -> new IllegalArgumentException("Observation tool not found."));
        } else {
            throw new IllegalArgumentException("Choose an observation tool before saving.");
        }
        if (creating && !"active".equalsIgnoreCase(template.getStatus())) {
            throw new IllegalArgumentException("This observation tool is not active.");
        }

        Integer templateVersion = integer(body.get("templateVersion"));
        if (templateVersion == null) templateVersion = template.getVersion();
        if (templateVersion == null || templateVersion < 1 || templateVersion > template.getVersion()) {
            throw new IllegalArgumentException("Observation tool version " + templateVersion + " is not available.");
        }

        String statusText = text(body.get("status"));
        boolean submitted = "submitted".equalsIgnoreCase(statusText);

        observation.setCampusId(campus.getCampusId());
        observation.setTeacherId(teacher.getTeacherId());
        observation.setTemplateId(template.getTemplateId());
        observation.setTemplateVersion(templateVersion);
        observation.setSubject(normalizeSubject(text(body.get("subject"))));
        String grade = normalizeGrade(text(body.get("grade")));
        if (grade == null) grade = normalizeGrade(text(body.get("gradeCode")));
        observation.setGradeCode(grade);
        LocalDate date = parseDate(text(body.get("date")));
        if (date == null) date = observation.getObservationDate();
        if (date == null) throw new IllegalArgumentException("Choose an observation date.");
        observation.setObservationDate(date);

        if (feedback != null) {
            observation.setNotes(text(feedback.get("notes")));
            observation.setPraise(text(feedback.get("praise")));
            observation.setAreaOfGrowth(text(feedback.get("areaOfGrowth")));
            observation.setNextActionStep(text(feedback.get("nextActionStep")));
            observation.setPreviousActionStep(text(feedback.get("previousActionStep")));
        }

        observation.setStatus(submitted ? "Submitted" : "Draft");
        observation.setUpdatedBy(v.name());
        if (creating) observation.setCreatedBy(v.name());
        if (submitted) {
            if (isBlank(observation.getPraise()) || isBlank(observation.getAreaOfGrowth())
                    || isBlank(observation.getNextActionStep())) {
                throw new IllegalArgumentException("Praise, area of growth and next action step are required to submit.");
            }
            if (isBlank(observation.getPreviousActionStep())) {
                observation.setPreviousActionStep(lastActionStep(teacher.getTeacherId(),
                        observation.getObservationId(), year.getAcademicYearId()));
            }
            if (observation.getSubmittedAt() == null) observation.setSubmittedAt(Instant.now());
        }

        Map<String, Object> ratingsPayload = asMap(body.get("ratings"));
        Map<String, QuestionRef> questions = questionRefs(template);
        if (submitted) {
            for (Map.Entry<String, QuestionRef> entry : questions.entrySet()) {
                ObservationTemplateQuestion q = entry.getValue().question();
                ObservationTemplateSection s = entry.getValue().section();
                if (Boolean.TRUE.equals(q.getIsActive()) && Boolean.TRUE.equals(q.getIsRequired())
                        && !Boolean.TRUE.equals(s.getIsArchived())
                        && (ratingsPayload == null || !ratingsPayload.containsKey(entry.getKey()))) {
                    throw new IllegalArgumentException("All required indicators must be rated (or marked N/A) to submit: "
                            + q.getName());
                }
            }
        }

        List<ObservationRating> ratingRows = new ArrayList<>();
        if (ratingsPayload != null) {
            Set<Integer> seen = new HashSet<>();
            for (Map.Entry<String, Object> entry : ratingsPayload.entrySet()) {
                QuestionRef ref = questions.get(entry.getKey());
                if (ref == null) {
                    throw new IllegalArgumentException("Indicator " + entry.getKey() + " is not part of this tool.");
                }
                if (!seen.add(ref.question().getQuestionId())) continue;
                Integer value = integer(entry.getValue());
                if (value != null && value == 0) value = null;
                if (value != null && (value < 1 || value > 4)) {
                    throw new IllegalArgumentException("Ratings must be 1-4, or N/A.");
                }
                ObservationRating rating = new ObservationRating();
                rating.setObservationId(observation.getObservationId());
                rating.setQuestionId(ref.question().getQuestionId());
                rating.setDomainCode(ref.section().getDomainCode());
                rating.setIndicatorName(ref.question().getName());
                rating.setRating(value);
                ratingRows.add(rating);
            }
        }

        Observation saved = observationRepository.save(observation);
        if (ratingsPayload != null) {
            ratingRepository.deleteByObservationId(saved.getObservationId());
            ratingRepository.flush();
            for (ObservationRating rating : ratingRows) rating.setObservationId(saved.getObservationId());
            ratingRepository.saveAll(ratingRows);
            ratingRepository.flush();
        } else {
            // A draft update that only changes feedback/details must not wipe existing ratings.
            ratingRows = new ArrayList<>(ratingRepository.findByObservationId(saved.getObservationId()));
        }

        Map<Integer, String> questionKeys = new HashMap<>();
        for (QuestionRef ref : questions.values()) {
            questionKeys.put(ref.question().getQuestionId(), ref.question().getQuestionKey());
        }
        return observationMap(saved, ratingRows, questionKeys, template.getTemplateKey(),
                campus.getCampusCode(), v.name(), v.roleName());
    }

    private record QuestionRef(ObservationTemplateQuestion question, ObservationTemplateSection section) { }

    private Map<String, QuestionRef> questionRefs(ObservationTemplate template) {
        Map<String, QuestionRef> out = new LinkedHashMap<>();
        for (ObservationTemplateSection section : template.getSections()) {
            for (ObservationTemplateQuestion question : section.getQuestions()) {
                out.put(question.getQuestionKey(), new QuestionRef(question, section));
            }
        }
        return out;
    }

    private Map<String, Object> observationMap(Observation o, List<ObservationRating> ratings,
                                               Map<Integer, String> questionKeys, String templateKey,
                                               String campusCode, String observerName, String observerRole) {
        Map<String, Object> ratingMap = new LinkedHashMap<>();
        for (ObservationRating rating : ratings) {
            String key = questionKeys.get(rating.getQuestionId());
            if (key != null) ratingMap.put(key, rating.getRating());
        }
        Map<String, Object> feedback = obj(
                "notes", o.getNotes(),
                "praise", o.getPraise(),
                "areaOfGrowth", o.getAreaOfGrowth(),
                "nextActionStep", o.getNextActionStep(),
                "previousActionStep", o.getPreviousActionStep());
        return obj(
                "id", o.getObservationId(),
                "status", "Submitted".equalsIgnoreCase(o.getStatus()) ? "submitted" : "draft",
                "teacherId", o.getTeacherId(),
                "campusCode", campusCode,
                "subject", normalizeSubject(o.getSubject()),
                "grade", o.getGradeCode(),
                "templateId", templateKey,
                "templateVersion", o.getTemplateVersion(),
                "date", o.getObservationDate() == null ? null : o.getObservationDate().toString(),
                "observerName", observerName,
                "observerRole", observerRole,
                "ratings", ratingMap,
                "feedback", feedback);
    }

    private String lastActionStep(Integer teacherId, Integer excludeObservationId, Integer academicYearId) {
        return observationRepository
                .findByTeacherIdAndAcademicYearIdOrderByObservationDateDescObservationIdDesc(teacherId, academicYearId)
                .stream()
                .filter(o -> "Submitted".equalsIgnoreCase(o.getStatus()))
                .filter(o -> excludeObservationId == null || !excludeObservationId.equals(o.getObservationId()))
                .map(Observation::getNextActionStep)
                .filter(ClassroomObservationService::notBlank)
                .findFirst().orElse(null);
    }

    private static final class GrowthAgg {
        final Map<String, Long> campusCounts = new HashMap<>();
        final Map<String, Long> subjectCounts = new HashMap<>();
        final Map<String, Map<String, Long>> subjectGrades = new HashMap<>();
    }

    @SuppressWarnings("unchecked")
    private Map<String, GrowthAgg> loadGrowth(Integer districtId, Integer academicYearId) {
        Map<String, GrowthAgg> out = new HashMap<>();
        List<Object[]> rows = em.createNativeQuery("""
                        SELECT s.TeacherId, s.CampusCode, s.SubjectCode, s.GradeCode, COUNT(*) AS n
                        FROM dbo.StudentGrowthRecords s
                        WHERE s.DistrictId = :districtId
                          AND s.AcademicYearId = :academicYearId
                          AND s.TeacherId IS NOT NULL
                        GROUP BY s.TeacherId, s.CampusCode, s.SubjectCode, s.GradeCode
                        """)
                .setParameter("districtId", districtId)
                .setParameter("academicYearId", academicYearId)
                .getResultList();
        for (Object row : rows) {
            Object[] r = (Object[]) row;
            String external = r[0] == null ? null : String.valueOf(r[0]).trim().toLowerCase(Locale.ROOT);
            if (external == null || external.isEmpty()) continue;
            long n = r[4] == null ? 0 : ((Number) r[4]).longValue();
            GrowthAgg agg = out.computeIfAbsent(external, k -> new GrowthAgg());
            String campusCode = r[1] == null ? "" : String.valueOf(r[1]).trim();
            if (!campusCode.isEmpty()) agg.campusCounts.merge(campusCode.toLowerCase(Locale.ROOT), n, Long::sum);
            String subject = mappedSubject(r[2] == null ? null : String.valueOf(r[2]));
            String grade = normalizeGrade(r[3] == null ? null : String.valueOf(r[3]));
            if (subject != null) {
                agg.subjectCounts.merge(subject, n, Long::sum);
                if (grade != null) {
                    agg.subjectGrades.computeIfAbsent(subject, k -> new HashMap<>()).merge(grade, n, Long::sum);
                }
            }
        }
        return out;
    }

    private Campus campusForTeacher(Teacher teacher, Integer districtId, Integer academicYearId) {
        ObservationTeacherProfile profile = teacherProfileRepository
                .findByTeacherIdAndAcademicYearId(teacher.getTeacherId(), academicYearId).orElse(null);
        if (profile != null && !Objects.equals(profile.getDistrictId(), districtId)) {
            // Never borrow a campus from a roster row owned by another district.
            profile = null;
        }
        if (profile != null && profile.getCampusId() != null) {
            Campus campus = campusRepository.findById(profile.getCampusId()).orElse(null);
            if (campus != null) return campus;
        }
        if (teacher.getTeacherIdExternal() == null || academicYearId == null) return null;
        GrowthAgg agg = loadGrowth(districtId, academicYearId)
                .get(teacher.getTeacherIdExternal().trim().toLowerCase(Locale.ROOT));
        if (agg == null || agg.campusCounts.isEmpty()) return null;
        String code = agg.campusCounts.entrySet().stream()
                .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        return code == null ? null : campusByCode(districtId, code);
    }

    /**
     * Campus fallback for resolving a signed-in teacher's own school before the selected
     * academic year is known. It never feeds a roster or statistic; the year-scoped
     * {@link #campusForTeacher(Teacher, Integer, Integer)} is used everywhere else.
     */
    private Campus campusForTeacherAnyYear(Teacher teacher, Integer districtId) {
        ObservationTeacherProfile profile = teacherProfileRepository
                .findFirstByTeacherIdOrderByAcademicYearIdDesc(teacher.getTeacherId()).orElse(null);
        if (profile != null && profile.getCampusId() != null) {
            Campus campus = campusRepository.findById(profile.getCampusId()).orElse(null);
            if (campus != null) return campus;
        }
        return null;
    }

    private Campus campusByCode(Integer districtId, String code) {
        if (code == null) return null;
        return campusRepository.findByDistrictIdAndCampusCodeIgnoreCase(districtId, code.trim()).orElse(null);
    }

    private AcademicYear requireYear(Integer academicYearId) {
        if (academicYearId == null) {
            throw new IllegalArgumentException("Select an academic year before using Classroom Observation.");
        }
        return academicYearRepository.findById(academicYearId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Academic year " + academicYearId + " was not found."));
    }

    private DistrictQuarter currentQuarter(Integer districtId, Integer academicYearId) {
        List<DistrictQuarter> quarters = quarterRepository
                .findByDistrictIdAndAcademicYearIdAndIsActiveTrueOrderBySortOrderAscQuarterCodeAsc(districtId, academicYearId);
        if (quarters.isEmpty()) {
            quarters = quarterRepository
                    .findByDistrictIdAndAcademicYearIdOrderBySortOrderAscQuarterCodeAsc(districtId, academicYearId);
        }
        if (quarters.isEmpty()) {
            throw new IllegalArgumentException("No academic quarter is configured for this district.");
        }
        LocalDate today = LocalDate.now();
        return quarters.stream()
                .filter(q -> q.getStartDate() != null && q.getEndDate() != null
                        && !today.isBefore(q.getStartDate()) && !today.isAfter(q.getEndDate()))
                .findFirst()
                .orElse(quarters.get(quarters.size() - 1));
    }

    // ------------------------------------------------------------------ templates

    @Transactional(readOnly = true)
    public Map<String, Object> templateBuckets() {
        Viewer v = viewer();
        return templateBuckets(v);
    }

    private Map<String, Object> templateBuckets(Viewer v) {
        List<ObservationTemplate> templates = templateRepository.findAllByOrderByNameAsc();
        return obj(
                "templates", templateMaps(templates),
                "versions", versionMaps(templates),
                "drafts", draftMap(v, templates));
    }

    private List<Map<String, Object>> templateMaps(List<ObservationTemplate> templates) {
        return templates.stream().map(this::templateMap).toList();
    }

    private Map<String, Object> templateMap(ObservationTemplate template) {
        List<Map<String, Object>> sections = new ArrayList<>();
        for (ObservationTemplateSection section : template.getSections()) {
            List<Map<String, Object>> questions = new ArrayList<>();
            for (ObservationTemplateQuestion question : section.getQuestions()) {
                questions.add(obj(
                        "id", question.getQuestionKey(),
                        "name", question.getName(),
                        "prompt", question.getPrompt(),
                        "helpText", question.getHelpText(),
                        "required", !Boolean.FALSE.equals(question.getIsRequired()),
                        "active", !Boolean.FALSE.equals(question.getIsActive()),
                        "levels", parseLevels(question.getRubricJson())));
            }
            sections.add(obj(
                    "id", section.getSectionKey(),
                    "domain", section.getDomainCode(),
                    "name", section.getName(),
                    "alignment", section.getAlignment(),
                    "guidingQuestion", section.getGuidingQuestion(),
                    "archived", Boolean.TRUE.equals(section.getIsArchived()),
                    "questions", questions));
        }
        return obj(
                "id", template.getTemplateKey(),
                "name", template.getName(),
                "shortName", template.getShortName(),
                "subject", template.getSubject(),
                "lessonType", template.getLessonType(),
                "grades", parseGrades(template.getGradesCsv()),
                "source", template.getSource(),
                "status", template.getStatus(),
                "version", template.getVersion(),
                "updatedAt", template.getUpdatedAt() == null ? null : template.getUpdatedAt().toString().substring(0, 10),
                "updatedBy", template.getUpdatedBy(),
                "sections", sections);
    }

    private List<Map<String, Object>> parseLevels(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<Map<String, Object>> parsed = objectMapper.readValue(json,
                    new TypeReference<List<Map<String, Object>>>() { });
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> level : parsed) {
                Integer score = integer(level.get("score"));
                List<String> descriptors = stringList(level.get("descriptors"));
                out.add(obj("score", score, "descriptors", descriptors));
            }
            return out;
        } catch (Exception e) {
            log.warn("Could not parse rubric JSON: {}", e.getMessage());
            return List.of();
        }
    }

    private List<Map<String, Object>> versionMaps(List<ObservationTemplate> templates) {
        Map<Integer, List<ObservationTemplateVersion>> rows = versionRepository
                .findAllByOrderByTemplateIdAscVersionDesc().stream()
                .collect(Collectors.groupingBy(ObservationTemplateVersion::getTemplateId));
        List<Map<String, Object>> out = new ArrayList<>();
        for (ObservationTemplate template : templates) {
            List<ObservationTemplateVersion> versions = rows.getOrDefault(template.getTemplateId(), List.of());
            if (versions.isEmpty()) {
                out.add(obj(
                        "templateId", template.getTemplateKey(),
                        "version", template.getVersion(),
                        "publishedAt", template.getCreatedAt() == null ? null
                                : template.getCreatedAt().toString().substring(0, 10),
                        "publishedBy", template.getCreatedBy() == null ? "S-implify" : template.getCreatedBy(),
                        "note", "Initial version",
                        "snapshot", templateMap(template)));
                continue;
            }
            for (ObservationTemplateVersion version : versions) {
                Map<String, Object> snapshot = parseObject(version.getSnapshotJson());
                if (snapshot == null) snapshot = templateMap(template);
                snapshot.put("id", template.getTemplateKey());
                snapshot.put("version", version.getVersion());
                out.add(obj(
                        "templateId", template.getTemplateKey(),
                        "version", version.getVersion(),
                        "publishedAt", version.getPublishedAt() == null ? null
                                : version.getPublishedAt().toString(),
                        "publishedBy", version.getPublishedBy(),
                        "note", version.getNote(),
                        "snapshot", snapshot));
            }
        }
        out.sort(Comparator.comparing((Map<String, Object> m) -> String.valueOf(m.get("templateId")))
                .thenComparing(m -> -1 * integer(m.get("version"))));
        return out;
    }

    private Map<String, Object> draftMap(Viewer v, List<ObservationTemplate> templates) {
        if (!"district".equals(v.mode())) return Map.of();
        Map<Integer, ObservationTemplate> byId = templates.stream()
                .collect(Collectors.toMap(ObservationTemplate::getTemplateId, t -> t, (a, b) -> a));
        Map<String, Object> out = new LinkedHashMap<>();
        for (ObservationTemplateDraft draft : draftRepository.findAll()) {
            ObservationTemplate template = byId.get(draft.getTemplateId());
            if (template == null) continue;
            Map<String, Object> payload = parseObject(draft.getDraftJson());
            if (payload == null) {
                log.warn("Skipping unreadable template draft for template {}", template.getTemplateKey());
                continue;
            }
            payload.put("id", template.getTemplateKey());
            out.put(template.getTemplateKey(), payload);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> saveTemplateDraft(Integer academicYearId, String templateId, Map<String, Object> body) {
        requireYear(academicYearId);
        Viewer v = viewer();
        requireDistrict(v);
        ObservationTemplate template = templateRepository.findByTemplateKey(templateId)
                .orElseThrow(() -> new IllegalArgumentException("Observation tool not found: " + templateId));
        if (body == null || body.isEmpty()) throw new IllegalArgumentException("The draft is empty.");
        Map<String, Object> payload = new LinkedHashMap<>(body);
        payload.put("id", template.getTemplateKey());

        ObservationTemplateDraft draft = draftRepository.findById(template.getTemplateId())
                .orElseGet(ObservationTemplateDraft::new);
        draft.setTemplateId(template.getTemplateId());
        draft.setDraftJson(writeJson(payload));
        draft.setUpdatedAt(Instant.now());
        draft.setUpdatedBy(v.name());
        draftRepository.save(draft);
        return obj("saved", true);
    }

    @Transactional
    public Map<String, Object> publishTemplate(Integer academicYearId, String templateId, Map<String, Object> body) {
        requireYear(academicYearId);
        Viewer v = viewer();
        requireDistrict(v);
        ObservationTemplate template = templateRepository.findByTemplateKey(templateId)
                .orElseThrow(() -> new IllegalArgumentException("Observation tool not found: " + templateId));
        Map<String, Object> payload = asMap(body == null ? null : body.get("template"));
        if (payload == null) throw new IllegalArgumentException("The published template is missing.");
        payload = new LinkedHashMap<>(payload);
        payload.remove("note");

        List<ObservationTemplateVersion> existingVersions =
                versionRepository.findByTemplateIdOrderByVersionDesc(template.getTemplateId());
        if (existingVersions.isEmpty()) {
            ObservationTemplateVersion initial = new ObservationTemplateVersion();
            initial.setTemplateId(template.getTemplateId());
            initial.setVersion(template.getVersion());
            initial.setSnapshotJson(writeJson(templateMap(template)));
            initial.setNote("Initial version");
            initial.setPublishedAt(template.getCreatedAt() == null ? Instant.now() : template.getCreatedAt());
            initial.setPublishedBy(template.getCreatedBy() == null ? "S-implify" : template.getCreatedBy());
            versionRepository.save(initial);
        }

        int maxVersion = template.getVersion() == null ? 0 : template.getVersion();
        for (ObservationTemplateVersion version : existingVersions) {
            if (version.getVersion() != null && version.getVersion() > maxVersion) maxVersion = version.getVersion();
        }
        int newVersion = maxVersion + 1;

        applyTemplateHeader(template, payload, newVersion, v.name());
        applyPublishedSections(template, payload);
        templateRepository.saveAndFlush(template);

        payload.put("id", template.getTemplateKey());
        payload.put("version", newVersion);
        payload.put("status", template.getStatus());

        ObservationTemplateVersion version = new ObservationTemplateVersion();
        version.setTemplateId(template.getTemplateId());
        version.setVersion(newVersion);
        version.setSnapshotJson(writeJson(payload));
        String note = text(body.get("note"));
        version.setNote(note == null ? "Updated questions." : truncate(note, 500));
        version.setPublishedAt(Instant.now());
        version.setPublishedBy(v.name());
        versionRepository.save(version);

        draftRepository.findById(template.getTemplateId()).ifPresent(draftRepository::delete);
        return templateBuckets(v);
    }

    @Transactional
    public Map<String, Object> createTemplate(Integer academicYearId, Map<String, Object> body) {
        requireYear(academicYearId);
        Viewer v = viewer();
        requireDistrict(v);
        if (body == null) throw new IllegalArgumentException("The observation tool is missing.");
        Map<String, Object> payload = new LinkedHashMap<>(body);
        payload.remove("note");

        String requestedKey = text(payload.get("id"));
        String templateKey = requestedKey == null ? "custom-" + System.currentTimeMillis()
                : truncate(requestedKey, 50);
        if (templateRepository.findByTemplateKey(templateKey).isPresent()) {
            throw new IllegalArgumentException("An observation tool with this ID already exists.");
        }
        String name = requiredText(payload, "name", "Tool name");
        String subject = normalizeTemplateSubject(payload.get("subject"));
        String lessonType = "Math".equals(subject) ? "Math"
                : defaultIfBlank(text(payload.get("lessonType")), "Comprehension");
        List<String> grades = parseGradesFromList(payload.get("grades"));
        if (grades.isEmpty()) throw new IllegalArgumentException("Choose at least one grade for this tool.");

        ObservationTemplate template = new ObservationTemplate();
        template.setTemplateKey(templateKey);
        template.setName(truncate(name, 200));
        template.setShortName(truncate(defaultIfBlank(text(payload.get("shortName")), name), 100));
        template.setSubject(subject);
        template.setLessonType(truncate(lessonType, 50));
        template.setGradesCsv(String.join(",", grades));
        template.setSource(truncate(defaultIfBlank(text(payload.get("source")),
                "Created in Classroom Observation Setup"), 300));
        template.setStatus(normalizeTemplateStatus(text(payload.get("status")), "inactive"));
        template.setVersion(1);
        template.setCreatedBy(v.name());
        template.setUpdatedBy(v.name());
        templateRepository.saveAndFlush(template);

        applyNewSections(template, payload);
        templateRepository.saveAndFlush(template);

        payload.put("id", template.getTemplateKey());
        payload.put("version", 1);
        payload.put("status", template.getStatus());
        ObservationTemplateVersion version = new ObservationTemplateVersion();
        version.setTemplateId(template.getTemplateId());
        version.setVersion(1);
        version.setSnapshotJson(writeJson(payload));
        String note = text(body.get("note"));
        version.setNote(note == null ? "Created in Classroom Observation Setup" : truncate(note, 500));
        version.setPublishedAt(Instant.now());
        version.setPublishedBy(v.name());
        versionRepository.save(version);
        return templateBuckets(v);
    }

    @Transactional
    public Map<String, Object> updateTemplateStatus(Integer academicYearId, String templateId, Map<String, Object> body) {
        requireYear(academicYearId);
        Viewer v = viewer();
        requireDistrict(v);
        ObservationTemplate template = templateRepository.findByTemplateKey(templateId)
                .orElseThrow(() -> new IllegalArgumentException("Observation tool not found: " + templateId));
        String status = normalizeTemplateStatus(text(body.get("status")), template.getStatus());
        template.setStatus(status);
        template.setUpdatedBy(v.name());
        templateRepository.save(template);

        draftRepository.findById(template.getTemplateId()).ifPresent(draft -> {
            Map<String, Object> payload = parseObject(draft.getDraftJson());
            if (payload != null) {
                payload.put("status", status);
                draft.setDraftJson(writeJson(payload));
                draft.setUpdatedAt(Instant.now());
                draft.setUpdatedBy(v.name());
                draftRepository.save(draft);
            }
        });
        return templateBuckets(v);
    }

    @Transactional
    public Map<String, Object> discardTemplateDraft(Integer academicYearId, String templateId) {
        requireYear(academicYearId);
        Viewer v = viewer();
        requireDistrict(v);
        ObservationTemplate template = templateRepository.findByTemplateKey(templateId)
                .orElseThrow(() -> new IllegalArgumentException("Observation tool not found: " + templateId));
        draftRepository.findById(template.getTemplateId()).ifPresent(draftRepository::delete);
        return obj("discarded", true);
    }

    private void applyTemplateHeader(ObservationTemplate template, Map<String, Object> payload,
                                     int newVersion, String updatedBy) {
        String name = text(payload.get("name"));
        if (notBlank(name)) template.setName(truncate(name, 200));
        String shortName = text(payload.get("shortName"));
        if (notBlank(shortName)) template.setShortName(truncate(shortName, 100));
        String subject = normalizeTemplateSubject(payload.get("subject"));
        template.setSubject(subject);
        String lessonType = "Math".equals(subject) ? "Math"
                : defaultIfBlank(text(payload.get("lessonType")), "Comprehension");
        template.setLessonType(truncate(lessonType, 50));
        List<String> grades = parseGradesFromList(payload.get("grades"));
        if (!grades.isEmpty()) template.setGradesCsv(String.join(",", grades));
        String source = text(payload.get("source"));
        if (notBlank(source)) template.setSource(truncate(source, 300));
        template.setStatus(normalizeTemplateStatus(text(payload.get("status")), template.getStatus()));
        template.setVersion(newVersion);
        template.setUpdatedBy(updatedBy);
    }

    private void applyNewSections(ObservationTemplate template, Map<String, Object> payload) {
        List<Map<String, Object>> sectionPayloads = listOfMaps(payload.get("sections"));
        if (sectionPayloads.isEmpty()) {
            throw new IllegalArgumentException("Add at least one section to this tool.");
        }
        Set<String> usedSectionKeys = new HashSet<>();
        List<ObservationTemplateSection> created = new ArrayList<>();
        for (int i = 0; i < sectionPayloads.size(); i++) {
            Map<String, Object> sectionPayload = sectionPayloads.get(i);
            String key = uniqueKey(text(sectionPayload.get("id")), 60, usedSectionKeys,
                    template.getTemplateKey() + "-s" + i);
            sectionPayload.put("id", key);
            ObservationTemplateSection section = new ObservationTemplateSection();
            section.setTemplateId(template.getTemplateId());
            section.setTemplate(template);
            section.setSectionKey(key);
            section.setDomainCode(truncate(defaultIfBlank(text(sectionPayload.get("domain")), "ID"), 10));
            section.setName(truncate(requiredText(sectionPayload, "name", "Section name"), 150));
            section.setAlignment(truncate(text(sectionPayload.get("alignment")), 200));
            section.setGuidingQuestion(truncate(text(sectionPayload.get("guidingQuestion")), 1000));
            section.setSortOrder(i);
            section.setIsArchived(Boolean.TRUE.equals(bool(sectionPayload.get("archived"))));
            template.getSections().add(section);
            created.add(section);
        }
        templateRepository.saveAndFlush(template);

        for (int i = 0; i < sectionPayloads.size(); i++) {
            ObservationTemplateSection section = created.get(i);
            List<Map<String, Object>> questionPayloads = listOfMaps(sectionPayloads.get(i).get("questions"));
            Set<String> usedQuestionKeys = new HashSet<>();
            for (int j = 0; j < questionPayloads.size(); j++) {
                Map<String, Object> q = questionPayloads.get(j);
                String key = uniqueKey(text(q.get("id")), 80, usedQuestionKeys,
                        template.getTemplateKey() + "-q" + i + "-" + j);
                q.put("id", key);
                ObservationTemplateQuestion question = new ObservationTemplateQuestion();
                question.setSectionId(section.getSectionId());
                question.setSection(section);
                question.setQuestionKey(key);
                question.setName(truncate(requiredText(q, "name", "Indicator name"), 150));
                question.setPrompt(truncate(requiredText(q, "prompt", "Indicator prompt"), 1000));
                question.setHelpText(truncate(text(q.get("helpText")), 1000));
                question.setIsRequired(!Boolean.FALSE.equals(bool(q.get("required"))));
                question.setIsActive(!Boolean.FALSE.equals(bool(q.get("active"))));
                question.setSortOrder(j);
                question.setRubricJson(levelsJson(q.get("levels")));
                section.getQuestions().add(question);
            }
        }
    }

    private void applyPublishedSections(ObservationTemplate template, Map<String, Object> payload) {
        List<Map<String, Object>> sectionPayloads = listOfMaps(payload.get("sections"));
        if (sectionPayloads.isEmpty()) {
            throw new IllegalArgumentException("An observation tool must keep at least one section.");
        }
        Map<String, ObservationTemplateSection> existing = new LinkedHashMap<>();
        for (ObservationTemplateSection section : template.getSections()) {
            existing.put(section.getSectionKey(), section);
        }
        Set<String> usedSectionKeys = new LinkedHashSet<>(existing.keySet());
        Set<String> payloadSectionKeys = new LinkedHashSet<>();
        List<ObservationTemplateSection> ordered = new ArrayList<>();

        for (int i = 0; i < sectionPayloads.size(); i++) {
            Map<String, Object> sectionPayload = sectionPayloads.get(i);
            String key = text(sectionPayload.get("id"));
            if (key == null || !existing.containsKey(key)) {
                key = uniqueKey(key, 60, usedSectionKeys, template.getTemplateKey() + "-s" + i);
            }
            if (!payloadSectionKeys.add(key)) {
                throw new IllegalArgumentException("Duplicate section ID: " + key);
            }
            sectionPayload.put("id", key);
            ObservationTemplateSection section = existing.get(key);
            if (section == null) {
                section = new ObservationTemplateSection();
                section.setTemplateId(template.getTemplateId());
                section.setTemplate(template);
                section.setSectionKey(key);
                template.getSections().add(section);
                existing.put(key, section);
            }
            section.setDomainCode(truncate(defaultIfBlank(text(sectionPayload.get("domain")), "ID"), 10));
            section.setName(truncate(requiredText(sectionPayload, "name", "Section name"), 150));
            section.setAlignment(truncate(text(sectionPayload.get("alignment")), 200));
            section.setGuidingQuestion(truncate(text(sectionPayload.get("guidingQuestion")), 1000));
            section.setSortOrder(i);
            section.setIsArchived(Boolean.TRUE.equals(bool(sectionPayload.get("archived"))));
            ordered.add(section);
        }
        for (ObservationTemplateSection section : template.getSections()) {
            if (!payloadSectionKeys.contains(section.getSectionKey())) section.setIsArchived(true);
        }
        templateRepository.saveAndFlush(template);

        for (int i = 0; i < sectionPayloads.size(); i++) {
            Map<String, Object> sectionPayload = sectionPayloads.get(i);
            ObservationTemplateSection section = ordered.get(i);
            List<Map<String, Object>> questionPayloads = listOfMaps(sectionPayload.get("questions"));
            Map<String, ObservationTemplateQuestion> existingQuestions = new LinkedHashMap<>();
            for (ObservationTemplateQuestion question : section.getQuestions()) {
                existingQuestions.put(question.getQuestionKey(), question);
            }
            Set<String> usedQuestionKeys = new LinkedHashSet<>(existingQuestions.keySet());
            Set<String> payloadQuestionKeys = new LinkedHashSet<>();

            for (int j = 0; j < questionPayloads.size(); j++) {
                Map<String, Object> q = questionPayloads.get(j);
                String key = text(q.get("id"));
                if (key == null || !existingQuestions.containsKey(key)) {
                    key = uniqueKey(key, 80, usedQuestionKeys,
                            template.getTemplateKey() + "-q" + i + "-" + j);
                }
                if (!payloadQuestionKeys.add(key)) {
                    throw new IllegalArgumentException("Duplicate indicator ID in " + section.getName() + ": " + key);
                }
                q.put("id", key);
                ObservationTemplateQuestion question = existingQuestions.get(key);
                if (question == null) {
                    question = new ObservationTemplateQuestion();
                    question.setSectionId(section.getSectionId());
                    question.setSection(section);
                    question.setQuestionKey(key);
                    section.getQuestions().add(question);
                    existingQuestions.put(key, question);
                }
                question.setName(truncate(requiredText(q, "name", "Indicator name"), 150));
                question.setPrompt(truncate(requiredText(q, "prompt", "Indicator prompt"), 1000));
                question.setHelpText(truncate(text(q.get("helpText")), 1000));
                question.setIsRequired(!Boolean.FALSE.equals(bool(q.get("required"))));
                question.setIsActive(!Boolean.FALSE.equals(bool(q.get("active"))));
                question.setSortOrder(j);
                question.setRubricJson(levelsJson(q.get("levels")));
            }
            for (ObservationTemplateQuestion question : section.getQuestions()) {
                if (!payloadQuestionKeys.contains(question.getQuestionKey())) {
                    question.setIsActive(false);
                }
            }
        }
    }

    private String levelsJson(Object levels) {
        if (levels == null) return null;
        try {
            return objectMapper.writeValueAsString(levels);
        } catch (Exception e) {
            throw new IllegalArgumentException("Rating descriptors could not be saved.");
        }
    }

    private static String uniqueKey(String proposed, int maxLength, Set<String> used, String fallback) {
        String base = proposed == null ? "" : proposed.trim();
        if (base.isEmpty()) base = fallback;
        if (base.length() > maxLength) base = base.substring(0, maxLength);
        String candidate = base;
        int n = 2;
        while (containsIgnoreCase(used, candidate)) {
            String suffix = "-" + n++;
            candidate = (base.length() + suffix.length() > maxLength
                    ? base.substring(0, maxLength - suffix.length()) : base) + suffix;
        }
        used.add(candidate);
        return candidate;
    }

    private static boolean containsIgnoreCase(Set<String> values, String candidate) {
        for (String value : values) {
            if (value.equalsIgnoreCase(candidate)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ settings

    @Transactional(readOnly = true)
    public Map<String, Object> settingsMap(Integer districtId) {
        if (districtId == null) return defaultSettings();
        ObservationSetting stored = settingRepository.findById(districtId).orElse(null);
        if (stored == null) return defaultSettings();
        Map<String, Object> parsed = parseObject(stored.getSettingsJson());
        return parsed == null ? defaultSettings() : parsed;
    }

    @Transactional
    public Map<String, Object> saveSettings(Integer academicYearId, Map<String, Object> settings) {
        requireYear(academicYearId);
        Viewer v = viewer();
        requireDistrict(v);
        if (settings == null) throw new IllegalArgumentException("Settings are missing.");
        Object target = settings.get("weeklyTarget");
        if (target != null) {
            double weeklyTarget = numberDouble(target);
            if (weeklyTarget < 0.5 || weeklyTarget > 1) {
                throw new IllegalArgumentException("Weekly target must be 0.5 or 1.");
            }
        }
        ObservationSetting entity = settingRepository.findById(v.districtId())
                .orElseGet(ObservationSetting::new);
        entity.setDistrictId(v.districtId());
        entity.setSettingsJson(writeJson(settings));
        entity.setUpdatedAt(Instant.now());
        entity.setUpdatedBy(v.name());
        settingRepository.save(entity);
        return obj("saved", true);
    }

    private Map<String, Object> defaultSettings() {
        return obj(
                "weeklyTarget", 1,
                "leaderboardMinObs", 3,
                "lbPrincipals", true,
                "lbTeachers", false,
                "teachersOwn", true,
                "scale", List.of(
                        obj("score", 0, "short", "N/A", "label", "Not Observed"),
                        obj("score", 1, "short", "1", "label", "Rarely/Seldom"),
                        obj("score", 2, "short", "2", "label", "Sometimes/Occasionally"),
                        obj("score", 3, "short", "3", "label", "Frequently/Almost Always"),
                        obj("score", 4, "short", "4", "label", "Always/Consistently")));
    }

    // ------------------------------------------------------------------ roster management

    @Transactional
    public Map<String, Object> saveTeacher(Integer academicYearId, Map<String, Object> body) {
        AcademicYear year = requireYear(academicYearId);
        Viewer v = viewer();
        requireRosterManager(v);
        Integer requestedId = body == null ? null : integer(body.get("id"));
        if (requestedId != null) {
            // Reject a roster row owned by another district before any campus/name resolution
            // can touch it, regardless of what the request body claims.
            teacherProfileRepository.findByTeacherIdAndAcademicYearId(requestedId, year.getAcademicYearId())
                    .ifPresent(profile -> assertSameDistrict(v, profile));
        }
        TeacherSaveResult result = saveTeacherInternal(v, year, body, requestedId, false);
        return teacherById(v, year, result.teacherId());
    }

    @Transactional
    public Map<String, Object> setTeacherStatus(Integer academicYearId, Integer teacherId,
                                                Map<String, Object> body) {
        AcademicYear year = requireYear(academicYearId);
        Viewer v = viewer();
        requireRosterManager(v);
        ObservationTeacherProfile profile = teacherProfileRepository
                .findByTeacherIdAndAcademicYearId(teacherId, year.getAcademicYearId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Teacher " + teacherId + " is not on the " + year.getYearLabel() + " roster."));
        assertSameDistrict(v, profile);
        assertPrincipalCampus(v, profile);
        String status = "inactive".equalsIgnoreCase(text(body.get("status"))) ? "inactive" : "active";
        profile.setStatus(status);
        if (profile.getSource() == null) profile.setSource("Updated in Classroom Observation");
        profile.setUpdatedAt(Instant.now());
        profile.setUpdatedBy(v.name());
        teacherProfileRepository.save(profile);
        return teacherById(v, year, teacherId);
    }

    @Transactional
    public Map<String, Object> uploadTeachers(Integer academicYearId, Map<String, Object> body) {
        AcademicYear year = requireYear(academicYearId);
        Viewer v = viewer();
        requireRosterManager(v);
        List<Map<String, Object>> rows = listOfMaps(body.get("rows"));
        if (rows.isEmpty()) throw new IllegalArgumentException("The upload did not include any teacher rows.");
        String fileName = defaultIfBlank(text(body.get("fileName")), "Teacher upload.xlsx");
        int added = 0, updated = 0, skipped = 0;
        for (Map<String, Object> row : rows) {
            String kind = text(row.get("kind"));
            if (!"new".equalsIgnoreCase(kind) && !"update".equalsIgnoreCase(kind)) {
                skipped++;
                continue;
            }
            Map<String, Object> value = asMap(row.get("v"));
            if (value == null) {
                skipped++;
                continue;
            }
            try {
                Integer requestedId = integer(row.get("teacherId"));
                TeacherSaveResult result = saveTeacherInternal(v, year, value, requestedId, true);
                if (result.created()) added++; else updated++;
            } catch (IllegalArgumentException | ClassroomObservationForbiddenException
                     | ClassroomObservationConflictException e) {
                skipped++;
            }
        }
        ObservationUpload upload = new ObservationUpload();
        upload.setDistrictId(v.districtId());
        upload.setAcademicYearId(year.getAcademicYearId());
        upload.setFileName(truncate(fileName, 300));
        upload.setUploadedBy(v.name());
        upload.setUploadedAt(Instant.now());
        upload.setAddedCount(added);
        upload.setUpdatedCount(updated);
        upload.setSkippedCount(skipped);
        uploadRepository.save(upload);
        return obj("added", added, "updated", updated, "skipped", skipped);
    }

    private record TeacherSaveResult(Integer teacherId, boolean created) { }

    private TeacherSaveResult saveTeacherInternal(Viewer v, AcademicYear year, Map<String, Object> body,
                                                  Integer requestedId, boolean matchExisting) {
        if (body == null) throw new IllegalArgumentException("Teacher details are missing.");
        if ("teacher".equals(v.mode())) {
            throw new ClassroomObservationForbiddenException("Teachers cannot manage the teacher roster.");
        }
        String instructorId = requiredText(body, "instructorId", "Instructor ID").trim();
        String firstName = requiredText(body, "firstName", "First name");
        String lastName = requiredText(body, "lastName", "Last name");
        String email = requiredText(body, "email", "Email").toLowerCase(Locale.ROOT);
        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Enter a valid email address.");
        }
        String campusCode = text(body.get("campusCode"));
        Campus campus;
        if ("principal".equals(v.mode())) {
            campus = campusRepository.findById(v.campusId()).orElse(null);
            if (campus == null) throw new IllegalArgumentException("Your campus could not be found.");
            if (campusCode != null && !campusCode.equalsIgnoreCase(campus.getCampusCode())) {
                throw new ClassroomObservationForbiddenException(
                        "You can only add teachers to " + campus.getCampusName() + ".");
            }
        } else {
            if (campusCode == null) throw new IllegalArgumentException("Choose a campus.");
            campus = campusByCode(v.districtId(), campusCode);
            if (campus == null) throw new IllegalArgumentException("Campus not found: " + campusCode);
        }
        List<String> grades = parseGradesFromList(body.get("grades"));
        if (grades.isEmpty()) throw new IllegalArgumentException("Choose at least one grade.");
        List<String> subjects = normalizeSubjects(stringList(body.get("subjects")));
        if (subjects.isEmpty()) throw new IllegalArgumentException("Choose at least one subject (Math or RLA).");
        String status = "inactive".equalsIgnoreCase(text(body.get("status"))) ? "inactive" : "active";
        boolean overwrite = Boolean.TRUE.equals(bool(body.get("overwrite")));
        String teaId = text(body.get("teaId"));

        List<ObservationTeacherProfile> byInstructorRows = teacherProfileRepository
                .findByDistrictIdAndAcademicYearIdAndInstructorIdIgnoreCase(
                        v.districtId(), year.getAcademicYearId(), instructorId);
        ObservationTeacherProfile byId = requestedId == null ? null
                : teacherProfileRepository
                        .findByTeacherIdAndAcademicYearId(requestedId, year.getAcademicYearId())
                        .orElse(null);
        if (byId != null) {
            // A roster row from another district must never be editable or reassignable here.
            assertSameDistrict(v, byId);
        }
        // Name-first identity: the canonical teacher is the normalized full name, so an entry
        // with a new ID but an existing name targets that teacher instead of duplicating it.
        String normalizedName = TeacherIdentityService.normalizeName(firstName, lastName);
        ObservationTeacherProfile byName = teacherProfileRepository
                .findByDistrictIdAndAcademicYearId(v.districtId(), year.getAcademicYearId()).stream()
                .filter(p -> TeacherIdentityService.normalizeName(p.getFirstName(), p.getLastName())
                        .equals(normalizedName))
                .filter(p -> byId == null || p.getTeacherId().equals(byId.getTeacherId()))
                .findFirst().orElse(null);
        // A source Instructor ID can be shared by several canonical names (the sheets reused
        // 16 IDs). Resolve it by the typed name; never pick one arbitrarily.
        ObservationTeacherProfile byInstructor = null;
        if (byInstructorRows.size() == 1) {
            byInstructor = byInstructorRows.get(0);
        } else if (!byInstructorRows.isEmpty()) {
            byInstructor = byInstructorRows.stream()
                    .filter(p -> TeacherIdentityService.normalizeName(p.getFirstName(), p.getLastName())
                            .equals(normalizedName))
                    .findFirst().orElse(null);
            if (byInstructor == null) {
                throw new IllegalArgumentException("Instructor ID " + instructorId
                        + " is shared by " + byInstructorRows.size()
                        + " teacher names. Enter the matching teacher name.");
            }
        }
        if (byInstructor == null && byId == null && byName != null) byInstructor = byName;
        if (byName != null && byInstructor != null
                && !byName.getTeacherId().equals(byInstructor.getTeacherId())) {
            // The ID already belongs to a different canonical name. Never rewrite that
            // teacher just because the ID was typed again.
            throw new IllegalArgumentException("Instructor ID " + instructorId
                    + " is already used by another teacher name. Use a different ID.");
        }

        if (byInstructor != null || byId != null) {
            ObservationTeacherProfile existing = byInstructor != null ? byInstructor : byId;
            assertPrincipalCampus(v, existing);
            Teacher existingTeacher = teacherRepository.findById(existing.getTeacherId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Teacher not found: " + existing.getTeacherId()));
            boolean sameRecord = requestedId != null && requestedId.equals(existing.getTeacherId());

            if (byInstructor != null && byId != null
                    && !byInstructor.getTeacherId().equals(byId.getTeacherId())) {
                // The typed ID belongs to a different teacher than the one being edited.
                // Overwriting would silently rewrite the other teacher, so this is always
                // rejected - even after the user confirms an overwrite.
                if (matchExisting) {
                    throw new IllegalArgumentException("Instructor ID " + instructorId
                            + " already belongs to another teacher.");
                }
                throw new IllegalArgumentException("Instructor ID " + instructorId
                        + " belongs to another teacher. Open that teacher's record to change it.");
            }

            if (!matchExisting && !overwrite && !sameRecord) {
                throw new ClassroomObservationConflictException(
                        "Instructor ID " + instructorId + " already exists for " + year.getYearLabel() + ".",
                        conflictDetails(v, year, existing, existingTeacher, body));
            }

            // A global instructor ID identifies the same teacher in every year. Editing a roster
            // row may change that year's name/email/campus, never the shared identity key.
            if (byId != null && !byId.getInstructorId().equalsIgnoreCase(instructorId)) {
                throw new IllegalArgumentException("Instructor ID cannot be changed for an existing teacher. "
                        + "Add a new teacher identity instead.");
            }

            ObservationTeacherProfile target = byInstructor != null ? byInstructor : byId;
            assertSameDistrict(v, target);
            assertPrincipalCampus(v, target);
            ensureEmailAvailable(v, year, email, target.getTeacherId());
            String storedInstructorId = notBlank(target.getInstructorId())
                    ? target.getInstructorId() : instructorId;
            applyProfile(target, v, year, target.getTeacherId(), storedInstructorId,
                    firstName, lastName, email, teaId, campus, grades, subjects, status);
            teacherProfileRepository.saveAndFlush(target);
            recordAlias(v, year, target, instructorId);
            return new TeacherSaveResult(target.getTeacherId(), false);
        }

        Teacher teacher = teacherRepository.findByTeacherIdExternalIgnoreCase(instructorId).orElse(null);
        boolean created = teacher == null;
        if (teacher == null) {
            teacher = new Teacher();
            teacher.setTeacherIdExternal(truncate(instructorId, 50));
            teacher.setFirstName(truncate(firstName, 100));
            teacher.setLastName(truncate(lastName, 100));
            teacher.setIsActive("active".equals(status));
            teacher.setCreatedBy(v.name());
            teacher.setUpdatedBy(v.name());
            teacherRepository.saveAndFlush(teacher);
        }
        ensureEmailAvailable(v, year, email, teacher.getTeacherId());

        ObservationTeacherProfile profile = new ObservationTeacherProfile();
        applyProfile(profile, v, year, teacher.getTeacherId(), instructorId,
                firstName, lastName, email, teaId, campus, grades, subjects, status);
        profile.setCreatedAt(Instant.now());
        profile.setSource(created ? "Added in Classroom Observation"
                : "Linked to " + year.getYearLabel() + " roster");
        // Persist (INSERT), never merge: if a concurrent request already created this
        // district + year + teacher row, the database key must reject it instead of
        // silently overwriting the other request's data.
        try {
            em.persist(profile);
            em.flush();
        } catch (jakarta.persistence.PersistenceException ex) {
            throw new ClassroomObservationConflictException(
                    "Instructor ID " + instructorId + " already exists for " + year.getYearLabel()
                            + ". Reload the roster and try again.", null);
        }
        recordAlias(v, year, profile, instructorId);
        return new TeacherSaveResult(teacher.getTeacherId(), true);
    }

    private void recordAlias(Viewer v, AcademicYear year, ObservationTeacherProfile profile,
                             String instructorId) {
        if (isBlank(instructorId)) return;
        String id = instructorId.trim();
        boolean exists = teacherAliasRepository
                .findByDistrictIdAndAcademicYearIdAndTeacherId(
                        v.districtId(), year.getAcademicYearId(), profile.getTeacherId())
                .stream()
                .anyMatch(a -> a.getInstructorId() != null && a.getInstructorId().equalsIgnoreCase(id));
        if (exists) return;
        ObservationTeacherAlias alias = new ObservationTeacherAlias();
        alias.setDistrictId(v.districtId());
        alias.setAcademicYearId(year.getAcademicYearId());
        alias.setTeacherId(profile.getTeacherId());
        alias.setInstructorId(truncate(id, 200));
        alias.setInstructorName(truncate(TeacherIdentityService.normalizeName(
                profile.getFirstName(), profile.getLastName()), 300));
        alias.setCampusId(profile.getCampusId());
        alias.setGradesCsv(profile.getGradesCsv());
        alias.setSubjectsCsv(profile.getSubjectsCsv());
        alias.setSource("Manual Classroom Observation entry");
        alias.setCreatedAt(Instant.now());
        alias.setCreatedBy(v.name());
        teacherAliasRepository.save(alias);
    }

    private void applyProfile(ObservationTeacherProfile profile, Viewer v, AcademicYear year,
                              Integer teacherId, String instructorId, String firstName, String lastName,
                              String email, String teaId, Campus campus, List<String> grades,
                              List<String> subjects, String status) {
        profile.setTeacherId(teacherId);
        profile.setDistrictId(v.districtId());
        profile.setAcademicYearId(year.getAcademicYearId());
        profile.setInstructorId(truncate(instructorId, 200));
        profile.setFirstName(truncate(firstName, 200));
        profile.setLastName(truncate(lastName, 200));
        profile.setEmail(truncate(email, 400));
        profile.setTeaId(truncate(teaId, 100));
        profile.setCampusId(campus.getCampusId());
        profile.setGradesCsv(String.join(",", grades));
        profile.setSubjectsCsv(String.join(",", subjects));
        profile.setStatus(status);
        if (profile.getCreatedAt() == null) profile.setCreatedAt(Instant.now());
        if (profile.getSource() == null) profile.setSource("Updated in Classroom Observation");
        profile.setUpdatedAt(Instant.now());
        profile.setUpdatedBy(v.name());
    }

    private void ensureEmailAvailable(Viewer v, AcademicYear year, String email, Integer teacherId) {
        teacherProfileRepository
                .findFirstByDistrictIdAndAcademicYearIdAndEmailIgnoreCase(
                        v.districtId(), year.getAcademicYearId(), email)
                .filter(p -> !Objects.equals(p.getTeacherId(), teacherId))
                .ifPresent(p -> {
                    throw new IllegalArgumentException(
                            "That email is already used by another teacher in " + year.getYearLabel() + ".");
                });
    }

    private static void assertPrincipalCampus(Viewer v, ObservationTeacherProfile profile) {
        if ("principal".equals(v.mode()) && !Objects.equals(v.campusId(), profile.getCampusId())) {
            throw new ClassroomObservationForbiddenException("That teacher belongs to another campus.");
        }
    }

    /**
     * Roster rows are district-owned. SuperAdmin may still operate globally, but every other
     * caller may only read or mutate rows from their own district.
     */
    private static void assertSameDistrict(Viewer v, ObservationTeacherProfile profile) {
        if (isSuperAdmin(v)) {
            return;
        }
        if (!Objects.equals(v.districtId(), profile.getDistrictId())) {
            throw new ClassroomObservationForbiddenException("That teacher belongs to another district.");
        }
    }

    private static boolean isSuperAdmin(Viewer v) {
        return isSuperAdminRole(v.roleName());
    }

    private static boolean isSuperAdminRole(String roleName) {
        return roleName != null && roleName.trim().equalsIgnoreCase("SuperAdmin");
    }

    private Map<String, Object> conflictDetails(Viewer v, AcademicYear year,
                                                ObservationTeacherProfile existingProfile,
                                                Teacher existingTeacher, Map<String, Object> entered) {
        Map<Integer, Campus> campusById = campusRepository.findAll().stream()
                .collect(Collectors.toMap(Campus::getCampusId, c -> c, (a, b) -> a));
        Map<String, Campus> campusByCode = campusRepository.findAll().stream()
                .filter(c -> c.getCampusCode() != null)
                .collect(Collectors.toMap(c -> c.getCampusCode().trim().toLowerCase(Locale.ROOT),
                        c -> c, (a, b) -> a));
        return obj(
                "reason", "duplicateTeacherId",
                "academicYear", obj(
                        "id", year.getAcademicYearId(),
                        "label", year.getYearLabel()),
                "existing", teacherRow(existingProfile, existingTeacher, campusById, campusByCode),
                "entered", obj(
                        "instructorId", text(entered.get("instructorId")),
                        "firstName", text(entered.get("firstName")),
                        "lastName", text(entered.get("lastName")),
                        "email", text(entered.get("email")),
                        "teaId", text(entered.get("teaId")),
                        "campusCode", text(entered.get("campusCode")),
                        "grades", parseGradesFromList(entered.get("grades")),
                        "subjects", normalizeSubjects(stringList(entered.get("subjects"))),
                        "status", "inactive".equalsIgnoreCase(text(entered.get("status")))
                                ? "inactive" : "active"));
    }

    private Map<String, Object> teacherById(Viewer v, AcademicYear year, Integer teacherId) {
        Map<Integer, Campus> campusById = campusRepository.findAll().stream()
                .collect(Collectors.toMap(Campus::getCampusId, c -> c, (a, b) -> a));
        Map<String, Campus> campusByCode = campusRepository.findAll().stream()
                .filter(c -> c.getCampusCode() != null)
                .collect(Collectors.toMap(c -> c.getCampusCode().trim().toLowerCase(Locale.ROOT), c -> c, (a, b) -> a));
        return teacherRows(v, year, campusById, campusByCode).stream()
                .filter(t -> Objects.equals(teacherId, t.get("id")))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Teacher not found: " + teacherId));
    }

    // ------------------------------------------------------------------ uploads + helpers

    private List<Map<String, Object>> uploadMaps(Viewer v, AcademicYear year) {
        if ("teacher".equals(v.mode())) return List.of();
        return uploadRepository
                .findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc(
                        v.districtId(), year.getAcademicYearId()).stream()
                .map(u -> (Map<String, Object>) obj(
                        "date", u.getUploadedAt() == null ? null : u.getUploadedAt().toString().substring(0, 10),
                        "by", u.getUploadedBy(),
                        "file", u.getFileName(),
                        "added", u.getAddedCount(),
                        "updated", u.getUpdatedCount()))
                .toList();
    }
    private String districtName(Integer districtId) {
        if (districtId == null) return "";
        return districtRepository.findById(districtId)
                .map(District::getDistrictName)
                .orElse("");
    }

    private static void requireDistrict(Viewer v) {
        if (!"district".equals(v.mode())) {
            throw new ClassroomObservationForbiddenException(
                    "Only district administrators can change Classroom Observation setup.");
        }
    }

    private static void requireRosterManager(Viewer v) {
        if ("teacher".equals(v.mode())) {
            throw new ClassroomObservationForbiddenException("Teachers cannot manage the teacher roster.");
        }
    }

    private static boolean notBlank(String s) { return s != null && !s.isBlank(); }
    private static boolean isBlank(String s) { return s == null || s.isBlank(); }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    private static String defaultIfBlank(String value, String fallback) {
        return notBlank(value) ? value : fallback;
    }

    private static String normalizeTemplateSubject(Object value) {
        String subject = mappedSubject(value == null ? null : String.valueOf(value));
        if (subject == null) throw new IllegalArgumentException("Subject must be Math or RLA.");
        return subject;
    }

    private static String normalizeTemplateStatus(String status, String fallback) {
        if (status == null) return fallback;
        String s = status.trim().toLowerCase(Locale.ROOT);
        if (s.equals("active") || s.equals("inactive") || s.equals("archived")) return s;
        return fallback;
    }

    private static String normalizeSubject(String subject) {
        if (subject == null) return null;
        String mapped = mappedSubject(subject);
        return mapped == null ? subject.trim() : mapped;
    }

    private static LocalDate parseDate(String value) {
        if (value == null) return null;
        try {
            return LocalDate.parse(value.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private Map<String, Object> parseObject(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() { });
        } catch (Exception e) {
            return null;
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalArgumentException("The request could not be saved: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        if (value instanceof Map<?, ?> map) return (Map<String, Object>) map;
        return null;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> listOfMaps(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) out.add((Map<String, Object>) map);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<String> stringList(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        List<String> out = new ArrayList<>();
        for (Object item : list) {
            if (item != null) out.add(String.valueOf(item));
        }
        return out;
    }

    private static List<String> parseGradesFromList(Object value) {
        List<String> raw = stringList(value);
        List<String> out = new ArrayList<>();
        for (String g : GRADE_ORDER) {
            if (raw.stream().anyMatch(x -> x != null && x.trim().equalsIgnoreCase(g))) out.add(g);
        }
        return out;
    }

    private static Integer integer(Object value) {
        if (value == null) return null;
        if (value instanceof Number n) return n.intValue();
        try {
            String s = String.valueOf(value).trim();
            return s.isEmpty() ? null : Integer.valueOf(s);
        } catch (Exception e) {
            return null;
        }
    }

    private static Integer number(Object value) { return integer(value); }

    private static double numberDouble(Object value) {
        if (value instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (Exception e) {
            return 0;
        }
    }

    private static Boolean bool(Object value) {
        if (value == null) return null;
        if (value instanceof Boolean b) return b;
        return Boolean.valueOf(String.valueOf(value));
    }

    private static String text(Object value) {
        if (value == null) return null;
        String s = String.valueOf(value).trim();
        return s.isEmpty() ? null : s;
    }

    private static String text(Map<String, Object> map, String key) {
        return map == null ? null : text(map.get(key));
    }

    private static String requiredText(Map<String, Object> map, String key, String label) {
        String value = text(map, key);
        if (value == null) throw new IllegalArgumentException(label + " is required.");
        return value;
    }

    private static Map<String, Object> obj(Object... keyValues) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            out.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return out;
    }
}
