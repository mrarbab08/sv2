package com.simplify.service.classroom;

import com.simplify.entity.Campus;
import com.simplify.entity.ObservationTeacherAlias;
import com.simplify.entity.ObservationTeacherProfile;
import com.simplify.entity.Teacher;
import com.simplify.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Canonical Classroom Observation teacher identity for one district + academic year.
 *
 * <p>A canonical teacher is the normalized full instructor name (trim, collapse spaces,
 * case-insensitive). Every source Instructor ID is kept as an alias, including IDs that the
 * source sheets used for more than one person. Each name gets its own {@code Teachers}
 * identity via a deterministic matching, so no two roster rows share a primary key.</p>
 */
@Service
public class TeacherIdentityService {

    private static final Logger log = LoggerFactory.getLogger(TeacherIdentityService.class);
    private static final List<String> GRADE_ORDER = List.of(
            "K", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12");

    public record TeacherName(String instructorId, String firstName, String lastName) { }
    public record SyncResult(int names, int aliases, int profilesCreated, int profilesUpdated, List<String> conflicts) { }
    public record PruneResult(int aliasesRemoved, int profilesRemoved) { }

    private static final class Growth {
        final Map<String, Long> campusCounts = new HashMap<>();
        final Map<String, Long> gradeCounts = new HashMap<>();
        final Map<String, Long> subjectCounts = new HashMap<>();
    }

    private final ObservationTeacherProfileRepository profileRepository;
    private final ObservationTeacherAliasRepository aliasRepository;
    private final TeacherRepository teacherRepository;
    private final CampusRepository campusRepository;
    private final ObservationRepository observationRepository;

    @PersistenceContext
    private EntityManager em;

    public TeacherIdentityService(ObservationTeacherProfileRepository profileRepository,
                                  ObservationTeacherAliasRepository aliasRepository,
                                  TeacherRepository teacherRepository,
                                  CampusRepository campusRepository,
                                  ObservationRepository observationRepository) {
        this.profileRepository = profileRepository;
        this.aliasRepository = aliasRepository;
        this.teacherRepository = teacherRepository;
        this.campusRepository = campusRepository;
        this.observationRepository = observationRepository;
    }

    public static String normalizeName(String firstName, String lastName) {
        String first = firstName == null ? "" : firstName.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        String last = lastName == null ? "" : lastName.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return (first + " " + last).trim();
    }

    public static String normalizeId(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }

    /** Own transaction so a roster problem can never roll back the growth upload that triggered it. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SyncResult syncYearRoster(Integer districtId, Integer academicYearId,
                                     Collection<TeacherName> rows, String source) {
        if (districtId == null || academicYearId == null || rows == null || rows.isEmpty()) {
            log.info("CO identity sync skipped: district={} year={} rows={}", districtId, academicYearId, rows == null ? null : rows.size());
            return new SyncResult(0, 0, 0, 0, List.of());
        }
        List<String> conflicts = new ArrayList<>();
        Map<String, String> rawId = new TreeMap<>();
        Map<String, Set<String>> idsByName = new TreeMap<>();
        Map<String, String> displayByNorm = new HashMap<>();
        Map<String, Set<String>> namesById = new HashMap<>();

        for (TeacherName row : rows) {
            if (row == null || row.instructorId() == null || row.instructorId().isBlank()) continue;
            String id = row.instructorId().trim();
            String norm = normalizeName(row.firstName(), row.lastName());
            if (norm.isEmpty()) continue;
            String idKey = normalizeId(id);
            rawId.putIfAbsent(idKey, id);
            idsByName.computeIfAbsent(norm, k -> new TreeSet<>()).add(idKey);
            namesById.computeIfAbsent(idKey, k -> new TreeSet<>()).add(norm);
            String first = row.firstName() == null ? "" : row.firstName().trim().replaceAll("\\s+", " ");
            String last = row.lastName() == null ? "" : row.lastName().trim().replaceAll("\\s+", " ");
            displayByNorm.putIfAbsent(norm, (first + " " + last).trim());
        }
        for (Map.Entry<String, Set<String>> e : namesById.entrySet()) {
            if (e.getValue().size() > 1) {
                conflicts.add("Instructor ID " + rawId.get(e.getKey()) + " is used by " + e.getValue().size()
                        + " names: " + String.join(" / ", e.getValue()));
            }
        }
        if (idsByName.isEmpty()) {
            log.info("CO identity sync skipped: no usable instructor name/id pairs in {} rows", rows.size());
            return new SyncResult(0, 0, 0, 0, conflicts);
        }

        Map<String, Growth> growth = loadGrowth(districtId, academicYearId);
        Map<String, Campus> campusesByCode = new HashMap<>();
        for (Campus c : campusRepository.findAll()) {
            if (c.getDistrictId() != null && c.getDistrictId().equals(districtId) && c.getCampusCode() != null) {
                campusesByCode.put(c.getCampusCode().trim().toLowerCase(Locale.ROOT), c);
            }
        }

        List<ObservationTeacherProfile> profiles =
                profileRepository.findByDistrictIdAndAcademicYearId(districtId, academicYearId);
        Map<String, ObservationTeacherProfile> profileByName = new HashMap<>();
        for (ObservationTeacherProfile p : profiles) {
            String norm = normalizeName(p.getFirstName(), p.getLastName());
            if (norm.isEmpty()) {
                Teacher t = teacherRepository.findById(p.getTeacherId()).orElse(null);
                if (t != null) norm = normalizeName(t.getFirstName(), t.getLastName());
            }
            if (norm.isEmpty()) continue;
            ObservationTeacherProfile prior = profileByName.putIfAbsent(norm, p);
            if (prior != null) {
                conflicts.add("Name " + norm + " already has CO profiles " + prior.getTeacherId()
                        + " and " + p.getTeacherId());
            }
        }

        List<ObservationTeacherAlias> aliases =
                aliasRepository.findByDistrictIdAndAcademicYearId(districtId, academicYearId);
        Set<String> aliasKeys = new HashSet<>();
        Map<String, Integer> canonicalByInstructor = new HashMap<>();
        for (ObservationTeacherAlias a : aliases) {
            aliasKeys.add(a.getTeacherId() + "|" + normalizeId(a.getInstructorId()));
            canonicalByInstructor.putIfAbsent(normalizeId(a.getInstructorId()), a.getTeacherId());
        }

        // Existing profiles keep their identity (observations/history stay attached).
        Map<String, Integer> canonicalByNorm = new HashMap<>();
        Set<Integer> usedTeacherIds = new HashSet<>();
        for (Map.Entry<String, ObservationTeacherProfile> e : profileByName.entrySet()) {
            canonicalByNorm.put(e.getKey(), e.getValue().getTeacherId());
            usedTeacherIds.add(e.getValue().getTeacherId());
        }

        // Deterministic matching: names with the fewest IDs choose first, so a shared ID is
        // never the only option of a later name.
        List<Map.Entry<String, Set<String>>> ordered = new ArrayList<>(idsByName.entrySet());
        ordered.sort(Comparator.comparingInt((Map.Entry<String, Set<String>> e) -> e.getValue().size())
                .thenComparing(Map.Entry::getKey));
        for (Map.Entry<String, Set<String>> e : ordered) {
            String norm = e.getKey();
            if (canonicalByNorm.containsKey(norm)) continue;
            Integer chosen = null;
            for (String id : e.getValue()) {
                Integer owner = canonicalByInstructor.get(id);
                if (owner != null && !usedTeacherIds.contains(owner)) { chosen = owner; break; }
            }
            if (chosen == null) {
                for (String id : e.getValue()) {
                    Teacher t = teacherRepository.findByTeacherIdExternalIgnoreCase(rawId.get(id)).orElse(null);
                    if (t != null && !usedTeacherIds.contains(t.getTeacherId())) { chosen = t.getTeacherId(); break; }
                }
            }
            if (chosen == null) {
                // Every ID of this name is already owned by another name (the sheets reused
                // them). The name still exists, so it gets a clearly-marked technical identity
                // instead of being dropped.
                String techId = technicalExternalId(norm);
                Teacher t = teacherRepository.findByTeacherIdExternalIgnoreCase(techId).orElse(null);
                if (t == null) {
                    t = new Teacher();
                    t.setTeacherIdExternal(techId);
                    t.setFirstName(truncate(firstName(displayByNorm.get(norm)), 100));
                    t.setLastName(truncate(lastName(displayByNorm.get(norm)), 100));
                    t.setIsActive(true);
                    t.setCreatedBy("growth-identity-sync");
                    t.setUpdatedBy("growth-identity-sync");
                    t = teacherRepository.saveAndFlush(t);
                }
                chosen = t.getTeacherId();
                conflicts.add("Name " + norm + " only has shared Instructor IDs; technical identity "
                        + techId + " created.");
            }
            canonicalByNorm.put(norm, chosen);
            usedTeacherIds.add(chosen);
        }

        int created = 0, updated = 0, aliasCount = 0;
        Instant now = Instant.now();
        for (Map.Entry<String, Set<String>> e : idsByName.entrySet()) {
            String norm = e.getKey();
            Integer teacherId = canonicalByNorm.get(norm);
            ObservationTeacherProfile profile = profileByName.get(norm);
            boolean existed = profile != null;
            String campus = dominantCampus(e.getValue(), growth);
            String grades = union(e.getValue(), growth, true);
            String subjects = union(e.getValue(), growth, false);
            Integer campusId = campusIdFor(campus, campusesByCode);
            if (profile == null) {
                if (teacherId == null) {
                    conflicts.add("No distinct teacher identity available for " + norm);
                    continue;
                }
                profile = new ObservationTeacherProfile();
                profile.setTeacherId(teacherId);
                profile.setAcademicYearId(academicYearId);
                profile.setDistrictId(districtId);
                profile.setCreatedAt(now);
                profile.setSource(truncate(source, 200));
            }
            profile.setInstructorId(truncate(rawId.get(e.getValue().iterator().next()), 200));
            profile.setFirstName(truncate(firstName(displayByNorm.get(norm)), 200));
            profile.setLastName(truncate(lastName(displayByNorm.get(norm)), 200));
            if (campusId != null) profile.setCampusId(campusId);
            if (grades != null) profile.setGradesCsv(grades);
            if (subjects != null) profile.setSubjectsCsv(subjects);
            profile.setStatus("active");
            profile.setUpdatedAt(now);
            profile.setUpdatedBy("growth-identity-sync");
            profileRepository.saveAndFlush(profile);
            if (existed) updated++; else created++;
            profileByName.put(norm, profile);

            for (String id : e.getValue()) {
                String key = profile.getTeacherId() + "|" + id;
                if (aliasKeys.contains(key)) continue;
                Growth g = growth.get(id);
                ObservationTeacherAlias alias = new ObservationTeacherAlias();
                alias.setDistrictId(districtId);
                alias.setAcademicYearId(academicYearId);
                alias.setTeacherId(profile.getTeacherId());
                alias.setInstructorId(truncate(rawId.get(id), 200));
                alias.setInstructorName(truncate(norm, 300));
                alias.setCampusId(campusIdFor(dominantCampus(Set.of(id), growth), campusesByCode));
                alias.setGradesCsv(g == null ? null : gradesOf(g));
                alias.setSubjectsCsv(g == null ? null : subjectsOf(g));
                alias.setSource(truncate(source, 200));
                alias.setCreatedAt(now);
                alias.setCreatedBy("growth-identity-sync");
                aliasRepository.save(alias);
                aliasKeys.add(key);
                aliasCount++;
            }
        }
        log.info("CO identity sync district={} year={} names={} aliasesAdded={} profilesCreated={} profilesUpdated={} conflicts={}",
                districtId, academicYearId, idsByName.size(), aliasCount, created, updated, conflicts.size());
        return new SyncResult(idsByName.size(), aliasCount, created, updated, conflicts);
    }

    /**
     * Removes roster entries that only existed because of growth data that is no longer present
     * (for example after an upload is deleted). Teachers with observations, manual aliases or
     * growth left in the year are kept. Year-scoped and idempotent.
     */
    @Transactional
    public PruneResult pruneYearRoster(Integer districtId, Integer academicYearId) {
        if (districtId == null || academicYearId == null) return new PruneResult(0, 0);

        Set<String> present = new HashSet<>();
        List<?> growthIds = em.createNativeQuery("""
                        SELECT DISTINCT LOWER(LTRIM(RTRIM(s.TeacherId)))
                        FROM dbo.StudentGrowthRecords s
                        WHERE s.DistrictId = :districtId AND s.AcademicYearId = :academicYearId
                          AND s.TeacherId IS NOT NULL AND LTRIM(RTRIM(s.TeacherId)) <> ''
                        """)
                .setParameter("districtId", districtId)
                .setParameter("academicYearId", academicYearId)
                .getResultList();
        for (Object id : growthIds) present.add(normalizeId(String.valueOf(id)));

        int aliasesRemoved = 0;
        for (ObservationTeacherAlias alias :
                aliasRepository.findByDistrictIdAndAcademicYearId(districtId, academicYearId)) {
            if (present.contains(normalizeId(alias.getInstructorId()))) continue;
            String source = alias.getSource() == null ? "" : alias.getSource().toLowerCase(Locale.ROOT);
            if (!source.contains("growth")) continue; // manual aliases are never pruned
            if (observationRepository.existsByTeacherIdAndAcademicYearId(alias.getTeacherId(), academicYearId)) {
                continue;
            }
            aliasRepository.delete(alias);
            aliasesRemoved++;
        }
        aliasRepository.flush();

        int profilesRemoved = 0;
        for (ObservationTeacherProfile profile :
                profileRepository.findByDistrictIdAndAcademicYearId(districtId, academicYearId)) {
            if (observationRepository.existsByTeacherIdAndAcademicYearId(profile.getTeacherId(), academicYearId)) {
                continue;
            }
            boolean hasAlias = !aliasRepository
                    .findByDistrictIdAndAcademicYearIdAndTeacherId(
                            districtId, academicYearId, profile.getTeacherId())
                    .isEmpty();
            if (hasAlias) continue;
            profileRepository.delete(profile);
            profilesRemoved++;
        }
        profileRepository.flush();
        log.info("CO roster prune district={} year={} aliasesRemoved={} profilesRemoved={}",
                districtId, academicYearId, aliasesRemoved, profilesRemoved);
        return new PruneResult(aliasesRemoved, profilesRemoved);
    }

    private static String dominantCampus(Set<String> ids, Map<String, Growth> growth) {
        Map<String, Long> totals = new HashMap<>();
        for (String id : ids) {
            Growth g = growth.get(id);
            if (g == null) continue;
            g.campusCounts.forEach((c, n) -> totals.merge(c, n, Long::sum));
        }
        return totals.entrySet().stream()
                .max(Map.Entry.<String, Long>comparingByValue()
                        .thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder())))
                .map(Map.Entry::getKey).orElse(null);
    }

    private Integer campusIdFor(String campusCode, Map<String, Campus> campusesByCode) {
        if (campusCode == null) return null;
        Campus c = campusesByCode.get(campusCode.trim().toLowerCase(Locale.ROOT));
        return c == null ? null : c.getCampusId();
    }

    private static String union(Set<String> ids, Map<String, Growth> growth, boolean grades) {
        Set<String> out = new HashSet<>();
        for (String id : ids) {
            Growth g = growth.get(id);
            if (g == null) continue;
            out.addAll(grades ? g.gradeCounts.keySet() : g.subjectCounts.keySet());
        }
        if (out.isEmpty()) return null;
        List<String> ordered = new ArrayList<>();
        if (grades) {
            for (String v : GRADE_ORDER) if (out.contains(v)) ordered.add(v);
            for (String v : out) if (!ordered.contains(v)) ordered.add(v);
        } else {
            if (out.contains("Math")) ordered.add("Math");
            if (out.contains("RLA")) ordered.add("RLA");
            for (String v : out) if (!ordered.contains(v)) ordered.add(v);
        }
        return String.join(",", ordered);
    }

    private static String gradesOf(Growth g) {
        List<String> ordered = new ArrayList<>();
        for (String grade : GRADE_ORDER) if (g.gradeCounts.containsKey(grade)) ordered.add(grade);
        return ordered.isEmpty() ? null : String.join(",", ordered);
    }

    private static String subjectsOf(Growth g) {
        List<String> ordered = new ArrayList<>();
        if (g.subjectCounts.containsKey("Math")) ordered.add("Math");
        if (g.subjectCounts.containsKey("RLA")) ordered.add("RLA");
        for (String s : g.subjectCounts.keySet()) if (!ordered.contains(s)) ordered.add(s);
        return ordered.isEmpty() ? null : String.join(",", ordered);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Growth> loadGrowth(Integer districtId, Integer academicYearId) {
        List<Object[]> rows = em.createNativeQuery("""
                        SELECT LOWER(LTRIM(RTRIM(s.TeacherId))) AS ext,
                               LTRIM(RTRIM(s.CampusCode)) AS campus,
                               UPPER(LTRIM(RTRIM(s.SubjectCode))) AS subject,
                               LTRIM(RTRIM(s.GradeCode)) AS grade,
                               COUNT(*) AS n
                        FROM dbo.StudentGrowthRecords s
                        WHERE s.DistrictId = :districtId AND s.AcademicYearId = :academicYearId
                          AND s.TeacherId IS NOT NULL AND LTRIM(RTRIM(s.TeacherId)) <> ''
                        GROUP BY LOWER(LTRIM(RTRIM(s.TeacherId))), LTRIM(RTRIM(s.CampusCode)),
                                 UPPER(LTRIM(RTRIM(s.SubjectCode))), LTRIM(RTRIM(s.GradeCode))
                        """)
                .setParameter("districtId", districtId)
                .setParameter("academicYearId", academicYearId)
                .getResultList();
        Map<String, Growth> out = new HashMap<>();
        for (Object row : rows) {
            Object[] r = (Object[]) row;
            String ext = r[0] == null ? "" : String.valueOf(r[0]);
            if (ext.isEmpty()) continue;
            long n = r[4] == null ? 0 : ((Number) r[4]).longValue();
            Growth g = out.computeIfAbsent(ext, k -> new Growth());
            String campus = r[1] == null ? "" : String.valueOf(r[1]);
            if (!campus.isEmpty()) g.campusCounts.merge(campus, n, Long::sum);
            String grade = normalizeGrade(r[3] == null ? null : String.valueOf(r[3]));
            if (grade != null) g.gradeCounts.merge(grade, n, Long::sum);
            String subject = normalizeSubject(r[2] == null ? null : String.valueOf(r[2]));
            if (subject != null) g.subjectCounts.merge(subject, n, Long::sum);
        }
        return out;
    }

    private static String normalizeGrade(String code) {
        if (code == null) return null;
        String g = code.trim();
        if (g.isEmpty()) return null;
        if (g.equalsIgnoreCase("K") || g.equalsIgnoreCase("KG") || g.equals("0")) return "K";
        try {
            int n = Integer.parseInt(g);
            return n >= 1 && n <= 12 ? String.valueOf(n) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String normalizeSubject(String code) {
        if (code == null) return null;
        String s = code.trim().toUpperCase(Locale.ROOT);
        if (s.equals("MATH") || s.equals("ALG1")) return "Math";
        if (s.equals("RLA") || s.equals("ENG1") || s.equals("ENG2") || s.equals("ELA")) return "RLA";
        return null;
    }

    private static String firstName(String display) {
        if (display == null) return null;
        String[] parts = display.trim().split("\\s+", 2);
        return parts[0];
    }

    private static String lastName(String display) {
        if (display == null) return null;
        String[] parts = display.trim().split("\\s+", 2);
        return parts.length > 1 ? parts[1] : "";
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    /** Deterministic, clearly non-source ID for a name whose Instructor IDs are all shared. */
    static String technicalExternalId(String normalizedName) {
        try {
            byte[] h = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(normalizedName.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder("CO-");
            for (int i = 0; i < 4; i++) sb.append(String.format("%02X", h[i]));
            return sb.toString();
        } catch (Exception e) {
            return "CO-" + Integer.toHexString(normalizedName.hashCode()).toUpperCase(Locale.ROOT);
        }
    }
}
