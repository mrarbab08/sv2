package com.simplify.service.growth;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import com.simplify.config.UploadWorkerProperties;
import com.simplify.dto.growth.GrowthSheetRowDto;
import com.simplify.dto.growth.GrowthSheetUploadRequest;
import com.simplify.dto.growth.GrowthSheetUploadResponse;
import com.simplify.entity.Campus;
import com.simplify.entity.Grade;
import com.simplify.entity.GrowthSheetUpload;
import com.simplify.entity.Rawscores;
import com.simplify.entity.Student;
import com.simplify.entity.StudentGrowthRecord;
import com.simplify.entity.Subject;
import com.simplify.entity.Teacher;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.GradeRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.GrowthSheetUploadRepository;
import com.simplify.repository.RawscoresRepository;
import com.simplify.repository.StudentGrowthRecordRepository;
import com.simplify.repository.StudentGrowthRecordWriteRow;
import com.simplify.repository.StudentRepository;
import com.simplify.repository.DistrictSubjectRepository;
import com.simplify.repository.TeacherRepository;
import com.simplify.service.classroom.TeacherIdentityService;
import com.simplify.service.common.DistrictQuarterLookup;

/**
 * Handles growth sheet upload with batch-efficient processing for 15k+ rows.
 * Aligns with schema: GrowthSheetUploads (one per district/year/quarter), Students (CampusId + LocalId),
 * Teachers (TeacherIdExternal), StudentGrowthRecords (denormalized LocalId/DistrictId/AcademicYearId/QuarterCode;
 * unique on DistrictId, AcademicYearId, QuarterCode, LocalId, CampusCode, GradeCode, SubjectCode, TeacherId, TestLang).
 */
@Service
public class GrowthSheetUploadService {

    private static final Logger log = LoggerFactory.getLogger(GrowthSheetUploadService.class);

    private static final int BATCH_SIZE = 500;
    private static final int MAX_LEN_QUARTER_CODE = 20;
    private static final int MAX_LEN_UPLOAD_BY = 50;
    private static final int MAX_LEN_TEST_LANG = 50;
    private static final int MAX_LEN_TEACHER_EXT = 50;
    private static final int MAX_LEN_NAME = 100;
    private static final int MAX_LEN_LOCAL_ID = 50;
    private static final int MAX_LEN_DEMO = 100;

    private static final String STATUS_PROCESSING = "Processing";
    private static final String STATUS_COMPLETED = "Completed";
    private static final String STATUS_FAILED = "Failed";

    /** Delimiter for SGR match key (must not appear in user data). Aligns with UQ_StudentGrowthRecords_NaturalKey. */
    private static final String SGR_KEY_SEP = "\u0001";
    /** Same as {@code RawscoresImportService} natural key: subject + grade + testLang (for cut-score lookup). */
    private static final String RAWSCORE_KEY_SEP = "\u0001";
    private static final int LOCAL_ID_IN_CHUNK = 1500;

    /** Subject codes (DB canonical or sheet) for which {@code StaarPerLevel} is not derived from raw score cuts. */
    private static final Set<String> SUBJECTS_SKIP_STAAR_PER_LEVEL = Set.of(
            "SCIENCE", "SOCIAL", "BIO", "USHIST");

    // -------------------------------------------------------------------------
    // Dependencies
    // -------------------------------------------------------------------------

    private final GrowthSheetUploadRepository uploadRepository;
    private final GrowthSheetParser parser;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final GradeRepository gradeRepository;
    private final DistrictSubjectRepository districtSubjectRepository;
    private final TeacherRepository teacherRepository;
    private final StudentRepository studentRepository;
    private final StudentGrowthRecordRepository studentGrowthRecordRepository;
    private final CampusRepository campusRepository;
    private final RawscoresRepository rawscoresRepository;
    private final UploadWorkerProperties uploadWorkerProperties;
    private final GrowthSheetUploadWorker growthSheetUploadWorker;
    private final GrowthSheetUploadStatusService uploadStatusService;
    private final TeacherIdentityService teacherIdentityService;

    /** Cached: grade code (lowercase) -> GradeId. */
    private volatile Map<String, Integer> gradeCodeToIdCache;

    public GrowthSheetUploadService(GrowthSheetUploadRepository uploadRepository,
                                    GrowthSheetParser parser,
                                    DistrictRepository districtRepository,
                                    AcademicYearRepository academicYearRepository,
                                    DistrictQuarterRepository districtQuarterRepository,
                                    GradeRepository gradeRepository,
                                    DistrictSubjectRepository districtSubjectRepository,
                                    TeacherRepository teacherRepository,
                                    StudentRepository studentRepository,
                                    StudentGrowthRecordRepository studentGrowthRecordRepository,
                                    CampusRepository campusRepository,
                                    RawscoresRepository rawscoresRepository,
                                    UploadWorkerProperties uploadWorkerProperties,
                                    @Lazy GrowthSheetUploadWorker growthSheetUploadWorker,
                                    GrowthSheetUploadStatusService uploadStatusService,
                                    TeacherIdentityService teacherIdentityService) {
        this.uploadRepository = uploadRepository;
        this.parser = parser;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtQuarterRepository = districtQuarterRepository;
        this.gradeRepository = gradeRepository;
        this.districtSubjectRepository = districtSubjectRepository;
        this.teacherRepository = teacherRepository;
        this.studentRepository = studentRepository;
        this.studentGrowthRecordRepository = studentGrowthRecordRepository;
        this.campusRepository = campusRepository;
        this.rawscoresRepository = rawscoresRepository;
        this.uploadWorkerProperties = uploadWorkerProperties;
        this.growthSheetUploadWorker = growthSheetUploadWorker;
        this.uploadStatusService = uploadStatusService;
        this.teacherIdentityService = teacherIdentityService;
    }

    // ==================== Public API ====================

    /**
     * Deletes one growth sheet upload and its StudentGrowthRecords only.
     * Clears Students/Teachers.GrowthSheetUploadId FKs so the upload row can be removed.
     * Does <strong>not</strong> delete shared Students or Teachers rows used by other quarters/modules.
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteUploadAndAssociatedData(Integer growthSheetUploadId) {
        GrowthSheetUpload upload = uploadRepository.findById(growthSheetUploadId)
                .orElseThrow(() -> new IllegalArgumentException("Growth sheet upload not found: " + growthSheetUploadId));
        if (upload.getStatus() != null && "Processing".equalsIgnoreCase(upload.getStatus().trim())) {
            throw new IllegalStateException("Cannot delete growth sheet upload while status is Processing: " + growthSheetUploadId);
        }
        studentGrowthRecordRepository.deleteByGrowthSheetUploadId(growthSheetUploadId);
        studentRepository.clearGrowthSheetUploadId(growthSheetUploadId);
        teacherRepository.clearGrowthSheetUploadId(growthSheetUploadId);
        Integer districtId = upload.getDistrictId();
        Integer academicYearId = upload.getAcademicYearId();
        uploadRepository.deleteById(growthSheetUploadId);
        // The Classroom Observation roster follows the growth data: entries that existed only
        // because of the deleted sheet are pruned (observations, manual entries and other
        // years are always kept).
        if (districtId != null && academicYearId != null) {
            teacherIdentityService.pruneYearRoster(districtId, academicYearId);
        }
    }

    /**
     * Validates upload request: district, academic year, and quarter code must exist for that district.
     */
    public Optional<String> validateRequest(GrowthSheetUploadRequest request) {
        if (request.getDistrictId() == null || districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return Optional.of("District not found: " + request.getDistrictId());
        }
        if (request.getAcademicYearId() == null || academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
            return Optional.of("Academic year not found: " + request.getAcademicYearId());
        }
        String qc = request.getQuarterCode() != null ? request.getQuarterCode().trim() : "";
        if (qc.isEmpty()) {
            return Optional.of("Quarter code is required");
        }
        if (!DistrictQuarterLookup.quarterExists(
                districtQuarterRepository, request.getDistrictId(), request.getAcademicYearId(), qc)) {
            return Optional.of("District quarter not found for code: " + qc);
        }
        return Optional.empty();
    }

    /**
     * Accepts the file, stages it on disk, creates a {@code Processing} upload row, and enqueues background work.
     * Poll {@link #getUploadStatus(Integer)} until status is {@code Completed} or {@code Failed}.
     */
    public GrowthSheetUploadResponse submitUpload(MultipartFile file, GrowthSheetUploadRequest request) throws IOException {
        Optional<String> validationError = validateRequest(request);
        if (validationError.isPresent()) {
            return failedResponse(validationError.get());
        }

        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload";
        String trimmedQuarter = trimMax(nullToEmpty(request.getQuarterCode()), MAX_LEN_QUARTER_CODE);
        String quarterCode = DistrictQuarterLookup.resolveQuarterCode(
                districtQuarterRepository, request.getDistrictId(), request.getAcademicYearId(), trimmedQuarter);
        String uploadedBy = trimMax(request.getUploadedBy(), MAX_LEN_UPLOAD_BY);
        GrowthSheetUpload upload = createUpload(
                request.getDistrictId(), request.getAcademicYearId(), quarterCode, fileName, uploadedBy);
        int uploadId = upload.getGrowthSheetUploadId();

        Path tempFile = stageUploadFile(uploadId, fileName, file);
        try {
            growthSheetUploadWorker.enqueue(new QueuedGrowthUpload(uploadId, tempFile, request, fileName));
            log.info("Growth upload id={} queued file={}", uploadId, fileName);
            return toResponse(upload);
        } catch (TaskRejectedException e) {
            Files.deleteIfExists(tempFile);
            uploadStatusService.markFailed(uploadId, "Upload queue is full; try again later");
            return failedResponse("Server is busy processing other uploads. Please try again shortly.");
        }
    }

    public Optional<GrowthSheetUploadResponse> getUploadStatus(Integer growthSheetUploadId) {
        if (growthSheetUploadId == null) {
            return Optional.empty();
        }
        return uploadRepository.findById(growthSheetUploadId).map(GrowthSheetUploadService::toResponse);
    }

    /** Runs on the upload worker thread. */
    @Transactional(rollbackFor = Exception.class)
    public void processQueuedUpload(QueuedGrowthUpload job) {
        int uploadId = job.growthSheetUploadId();
        GrowthSheetUploadRequest request = job.request();
        String fileName = job.fileName();
        String trimmedQuarter = trimMax(nullToEmpty(request.getQuarterCode()), MAX_LEN_QUARTER_CODE);
        String quarterCode = DistrictQuarterLookup.resolveQuarterCode(
                districtQuarterRepository, request.getDistrictId(), request.getAcademicYearId(), trimmedQuarter);

        try {
            long t0 = System.nanoTime();
            List<GrowthSheetRowDto> allRows;
            try (InputStream is = Files.newInputStream(job.tempFile())) {
                allRows = parseRows(is, fileName);
            }
            long parseMs = elapsedMs(t0);
            if (allRows.isEmpty()) {
                uploadStatusService.markFailed(uploadId, "No valid data rows found");
                return;
            }

            ValidRowsResult validResult = filterValidRows(allRows);
            GrowthSheetUpload upload = uploadRepository.findById(uploadId)
                    .orElseThrow(() -> new IllegalStateException("Upload not found: " + uploadId));

            long tLookup = System.nanoTime();
            Map<String, Integer> gradeCodeToId = getGradeCodeToId();
            Map<String, Integer> subjectCodeToId = getSubjectCodeToId(request.getDistrictId());
            Map<String, Integer> campusCodeToId = getCampusCodeToId(request.getDistrictId());
            Map<String, Rawscores> rawscoresByNaturalKey = loadRawscoresByDistrictAndYear(request.getDistrictId(), request.getAcademicYearId());
            SubjectMaps subjectMaps = loadSubjectMapsForGrowth(request.getDistrictId());
            GradeIdRawscoreMaps gradeMaps = loadGradeIdRawscoreMaps();
            long lookupMs = elapsedMs(tLookup);

            long tTeachers = System.nanoTime();
            resolveAndPersistTeachers(validResult.validRows(), uploadId);
            long teachersMs = elapsedMs(tTeachers);

            long tStudents = System.nanoTime();
            Map<String, Integer> studentIdByCampusLocal = resolveAndPersistStudentsByCampus(
                    validResult.validRows(), uploadId, gradeCodeToId, campusCodeToId);
            long studentsMs = elapsedMs(tStudents);

            long tGrowth = System.nanoTime();
            UploadResult result = processGrowthRecords(
                    uploadId,
                    request.getDistrictId(),
                    request.getAcademicYearId(),
                    quarterCode,
                    validResult.validRows(),
                    validResult.skippedEntries(),
                    gradeCodeToId,
                    subjectCodeToId,
                    campusCodeToId,
                    studentIdByCampusLocal,
                    rawscoresByNaturalKey,
                    subjectMaps.idToCanonical(),
                    subjectMaps.upperKeyToCanonical(),
                    gradeMaps.canonicalByGradeId(),
                    gradeMaps.previousForStaarPerLevelByGradeId());
            long growthMs = elapsedMs(tGrowth);

            upload.setStatus(STATUS_COMPLETED);
            upload.setRecordCount(result.insertedCount());
            upload.setUpdatedCount(result.updatedCount());
            upload.setSkippedCount(result.errors().size());
            upload.setErrorMessage(result.errors().isEmpty() ? null : "[" + String.join(",", result.errors()) + "]");
            uploadRepository.save(upload);

            // Keep the Classroom Observation roster in step with this year's growth data.
            // Runs AFTER this upload commits (a separate transaction here would otherwise
            // wait forever on the uncommitted Teachers rows) and never invalidates the upload.
            final List<TeacherIdentityService.TeacherName> identityRows = new ArrayList<>();
            for (GrowthSheetRowDto row : validResult.validRows()) {
                identityRows.add(new TeacherIdentityService.TeacherName(
                        row.getTeacherIdExternal(), row.getTeacherFirstName(), row.getTeacherLastName()));
            }
            Runnable syncRoster = () -> {
                log.info("CO roster sync starting for upload id={}", uploadId);
                try {
                    teacherIdentityService.syncYearRoster(
                            request.getDistrictId(), request.getAcademicYearId(), identityRows,
                            "Growth sheet upload identity sync");
                } catch (RuntimeException identityError) {
                    log.warn("Classroom Observation roster sync failed for upload id={}", uploadId, identityError);
                }
            };
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                log.info("CO roster sync scheduled after commit for upload id={}", uploadId);
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        syncRoster.run();
                    }
                });
            } else {
                syncRoster.run();
            }

            log.info(
                    "Growth upload id={} rows={} inserted={} updated={} skipped={} timingMs parse={} lookup={} teachers={} students={} growth={} total={}",
                    uploadId,
                    validResult.validRows().size(),
                    result.insertedCount(),
                    result.updatedCount(),
                    result.errors().size(),
                    parseMs,
                    lookupMs,
                    teachersMs,
                    studentsMs,
                    growthMs,
                    parseMs + lookupMs + teachersMs + studentsMs + growthMs);
        } catch (RuntimeException | IOException e) {
            log.error("Growth sheet upload failed: id={}", uploadId, e);
            uploadStatusService.markFailed(uploadId, e.getMessage());
        } finally {
            deleteTempFile(job.tempFile());
        }
    }

    private Path stageUploadFile(int uploadId, String fileName, MultipartFile file) throws IOException {
        Path dir = Paths.get(uploadWorkerProperties.getTempDir());
        Files.createDirectories(dir);
        String safeName = fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
        Path tempFile = dir.resolve("growth-" + uploadId + "-" + safeName);
        file.transferTo(tempFile);
        return tempFile;
    }

    private static void deleteTempFile(Path tempFile) {
        if (tempFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(tempFile);
        } catch (IOException e) {
            log.warn("Failed to delete staged upload file {}", tempFile, e);
        }
    }

    // ==================== Lookup caches (Grade / Subject) ====================

    private Map<String, Integer> getGradeCodeToId() {
        Map<String, Integer> cache = gradeCodeToIdCache;
        if (cache != null) return cache;
        synchronized (this) {
            if (gradeCodeToIdCache == null) {
                gradeCodeToIdCache = gradeRepository.findByIsActiveTrueOrderBySortOrderAscGradeCodeAsc()
                        .stream().collect(Collectors.toMap(g -> g.getGradeCode().trim().toLowerCase(), g -> g.getGradeId(), (a, b) -> a));
            }
            return gradeCodeToIdCache;
        }
    }

    private Map<String, Integer> getSubjectCodeToId(Integer districtId) {
        if (districtId == null) {
            return Map.of();
        }
        return districtSubjectRepository.findActiveSubjectsForDistrictOrdered(districtId).stream()
                .collect(Collectors.toMap(s -> s.getSubjectCode().trim().toLowerCase(), s -> s.getSubjectId(), (a, b) -> a));
    }

    /** Campus code/external/id (normalized key) -> CampusId for the given district. Validates sheet campus by code. */
    private Map<String, Integer> getCampusCodeToId(Integer districtId) {
        if (districtId == null) return Map.of();
        List<Campus> campuses = campusRepository.findByDistrictIdAndIsActiveTrueOrderByCampusNameAsc(districtId);
        Map<String, Integer> map = new HashMap<>();
        for (Campus c : campuses) {
            int id = c.getCampusId();
            String code = c.getCampusCode();
            if (code != null && !code.isBlank())
                map.put(code.trim().toLowerCase(), id);
            if (c.getCampusIdExternal() != null && !c.getCampusIdExternal().isBlank())
                map.put(c.getCampusIdExternal().trim(), id);
            map.put(String.valueOf(id), id);
        }
        return map;
    }

    /**
     * Loads all {@link Rawscores} for the district + academic year in one query, keyed by subject/grade/testLang
     * (same key shape as {@code RawscoresImportService}). Newest row per key wins. Used for {@code staarPerLevel}
     * via GL cut scores vs STAAR percentage. {@code StaarPerLevel} uses <strong>previous</strong> grade for the key;
     * {@code QuarterPerLevel} (future) can use current grade from {@link GradeIdRawscoreMaps#canonicalByGradeId()}.
     */
    private Map<String, Rawscores> loadRawscoresByDistrictAndYear(Integer districtId, Integer academicYearId) {
        if (districtId == null || academicYearId == null) {
            return Map.of();
        }
        List<Rawscores> rows = rawscoresRepository.findByDistrictIdAndAcademicYearIdOrderByRawscoresIdDesc(districtId, academicYearId);
        Map<String, Rawscores> byKey = new HashMap<>();
        for (Rawscores r : rows) {
            String key = rawscoreNaturalKey(r.getSubjectCode(), r.getGradeCode(), r.getTestLang());
            byKey.putIfAbsent(key, r);
        }
        return byKey;
    }

    private static String rawscoreNaturalKey(String subjectCode, String gradeCode, String testLang) {
        String sc = subjectCode == null ? "" : subjectCode.trim();
        String gc = gradeCode == null ? "" : gradeCode.trim();
        String tl = testLang == null ? "" : testLang.trim().toLowerCase(Locale.ROOT);
        return sc + RAWSCORE_KEY_SEP + gc + RAWSCORE_KEY_SEP + tl;
    }

    /** Subject maps from district-linked active subjects only ({@code dbo.DistrictSubjects}). */
    private SubjectMaps loadSubjectMapsForGrowth(Integer districtId) {
        if (districtId == null) {
            return new SubjectMaps(Map.of(), Map.of());
        }
        List<Subject> subjects = districtSubjectRepository.findActiveSubjectsForDistrictOrdered(districtId);
        Map<Integer, String> idToCanonical = HashMap.newHashMap(subjects.size());
        Map<String, String> upperToCanonical = HashMap.newHashMap(subjects.size() * 2);
        for (Subject s : subjects) {
            String c = s.getSubjectCode();
            if (c == null || c.isBlank()) {
                continue;
            }
            c = c.trim();
            idToCanonical.put(s.getSubjectId(), c);
            upperToCanonical.put(c.toUpperCase(Locale.ROOT), c);
        }
        return new SubjectMaps(idToCanonical, upperToCanonical);
    }

    private record SubjectMaps(Map<Integer, String> idToCanonical, Map<String, String> upperKeyToCanonical) {}

    /**
     * One grades query: current canonical code per id (for future quarter bands) and previous grade per id (for
     * {@code staarPerLevel} only).
     */
    private GradeIdRawscoreMaps loadGradeIdRawscoreMaps() {
        List<Grade> grades = gradeRepository.findByIsActiveTrueOrderBySortOrderAscGradeCodeAsc();
        Map<Integer, String> canonicalByGradeId = HashMap.newHashMap(grades.size());
        Map<String, String> gradeByUpper = HashMap.newHashMap(grades.size() * 2);
        for (Grade g : grades) {
            String c = g.getGradeCode();
            if (c != null && !c.isBlank()) {
                c = c.trim();
                canonicalByGradeId.put(g.getGradeId(), c);
                gradeByUpper.put(c.toUpperCase(Locale.ROOT), c);
            }
        }
        String preK = gradeByUpper.get("PRE-K");
        if (preK == null) {
            preK = gradeByUpper.get("PREK");
        }
        if (preK == null) {
            preK = gradeByUpper.get("PK");
        }
        if (preK != null) {
            gradeByUpper.putIfAbsent("PRE-K", preK);
            gradeByUpper.putIfAbsent("PREK", preK);
            gradeByUpper.putIfAbsent("PK", preK);
        }
        Map<Integer, String> previousForStaar = HashMap.newHashMap(grades.size());
        for (Grade g : grades) {
            String cur = g.getGradeCode() != null ? g.getGradeCode().trim() : "";
            previousForStaar.put(g.getGradeId(), previousGradeCodeForStaarRawscores(cur, gradeByUpper));
        }
        return new GradeIdRawscoreMaps(canonicalByGradeId, previousForStaar);
    }

    /** Previous grade code for Rawscores when computing {@code staarPerLevel} (e.g. 5→4, 1→K, K→PRE-K). */
    private static String previousGradeCodeForStaarRawscores(String current, Map<String, String> gradeByUpper) {
        if (current == null || current.isBlank()) {
            return null;
        }
        String g = current.trim();
        try {
            BigDecimal bd = new BigDecimal(g);
            if (bd.scale() > 0) {
                throw new NumberFormatException();
            }
            int n = bd.intValueExact();
            if (n >= 2) {
                String prev = Integer.toString(n - 1);
                String canon = gradeByUpper.get(prev.toUpperCase(Locale.ROOT));
                return canon != null ? canon : prev;
            }
            if (n == 1) {
                return gradeByUpper.getOrDefault("K", "K");
            }
            return null;
        } catch (ArithmeticException | NumberFormatException ignored) {
            // K, PRE-K, etc.
        }
        String u = g.toUpperCase(Locale.ROOT);
        if ("K".equals(u)) {
            return gradeByUpper.getOrDefault("PRE-K", "PRE-K");
        }
        if ("PRE-K".equals(u) || "PREK".equals(u) || "PK".equals(u)) {
            return null;
        }
        return null;
    }

    private record GradeIdRawscoreMaps(Map<Integer, String> canonicalByGradeId,
                                       Map<Integer, String> previousForStaarPerLevelByGradeId) {}

    /**
     * STAAR / Rawscores lookup only: maps sheet course codes to cut-table subject for specific numeric grades.
     * Grade is the student’s <strong>current</strong> grade ({@code canonGrade}). Uses DB spelling when the target exists in {@code subjectUpperKeyToCanonical}.
     */
    private static String subjectCodeForStaarPerLevelOnly(String canonSubject, String canonGrade,
                                                          Map<String, String> subjectUpperKeyToCanonical) {
        if (canonSubject == null || canonSubject.isBlank()) {
            return null;
        }
        String trimmed = canonSubject.trim();
        int grade = parseNumericGradeLevel(canonGrade);
        if (grade < 0) {
            return trimmed;
        }
        String subU = trimmed.toUpperCase(Locale.ROOT);
        String targetUpper = null;
        if (grade == 8 && "ENG1".equals(subU)) {
            targetUpper = "RLA";
        } else if (grade == 9 && "ENG2".equals(subU)) {
            targetUpper = "ENG1";
        } else if (grade == 8 && "ALG1".equals(subU)) {
            targetUpper = "MATH";
        }
        if (targetUpper == null) {
            return trimmed;
        }
        String resolved = subjectUpperKeyToCanonical.get(targetUpper);
        return resolved != null ? resolved : targetUpper;
    }

    /** {@code >= 0} for whole-number grades (e.g. 8, 9, 08); {@code -1} if not a plain integer grade. */
    private static int parseNumericGradeLevel(String canonGrade) {
        if (canonGrade == null || canonGrade.isBlank()) {
            return -1;
        }
        try {
            BigDecimal bd = new BigDecimal(canonGrade.trim());
            if (bd.scale() > 0) {
                return -1;
            }
            return bd.intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            return -1;
        }
    }

    // ==================== Parse & filter ====================

    private List<GrowthSheetRowDto> parseRows(InputStream inputStream, String fileName) throws IOException {
        List<GrowthSheetRowDto> all = new ArrayList<>();
        parser.parse(inputStream, fileName, batch -> all.addAll(batch));
        return all;
    }

    /** Valid rows have campus, student ID (Local ID), and Instructor ID; others are recorded in skippedEntries. */
    private ValidRowsResult filterValidRows(List<GrowthSheetRowDto> allRows) {
        List<String> skipped = new ArrayList<>();
        List<GrowthSheetRowDto> valid = new ArrayList<>();
        for (int i = 0; i < allRows.size(); i++) {
            GrowthSheetRowDto row = allRows.get(i);
            int rowNum = i + 2;
            if (row.getCampusId() == null || row.getCampusId().isBlank()) {
                skipped.add(skippedEntry(rowNum, "No campus", row));
            } else if (row.getLocalId() == null || row.getLocalId().isBlank()) {
                skipped.add(skippedEntry(rowNum, "No student ID (Local ID)", row));
            } else if (row.getTeacherIdExternal() == null || row.getTeacherIdExternal().isBlank()) {
                skipped.add(skippedEntry(rowNum, "No Instructor ID", row));
            } else {
                valid.add(row);
            }
        }
        return new ValidRowsResult(valid, skipped);
    }

    // ==================== Upload metadata ====================

    /** Creates a new GrowthSheetUpload record for each upload. */
    private GrowthSheetUpload createUpload(Integer districtId, Integer academicYearId, String quarterCode, String fileName, String uploadedBy) {
        GrowthSheetUpload upload = new GrowthSheetUpload();
        upload.setDistrictId(districtId);
        upload.setAcademicYearId(academicYearId);
        upload.setQuarterCode(quarterCode);
        upload.setFileName(fileName);
        upload.setUploadedAt(Instant.now());
        upload.setUploadedBy(uploadedBy);
        upload.setStatus(STATUS_PROCESSING);
        return uploadRepository.save(upload);
    }

    // ==================== Teacher resolution ====================

    private void resolveAndPersistTeachers(List<GrowthSheetRowDto> validRows, int growthSheetUploadId) {
        Map<String, TeacherInfo> infos = new HashMap<>();
        for (GrowthSheetRowDto row : validRows) {
            String ext = row.getTeacherIdExternal();
            if (ext == null || ext.isBlank()) continue;
            ext = ext.trim();
            String first = nullToEmpty(row.getTeacherFirstName());
            String last = nullToEmpty(row.getTeacherLastName());
            // Prefer a row that has a name when the first sighting was blank.
            TeacherInfo prior = infos.get(ext);
            if (prior == null || (isBlankName(prior.firstName()) && isBlankName(prior.lastName())
                    && (!first.isBlank() || !last.isBlank()))) {
                infos.put(ext, new TeacherInfo(ext, first, last));
            }
        }
        if (infos.isEmpty()) return;

        List<String> externals = new ArrayList<>(infos.keySet());
        Map<String, Teacher> existingByExternal = new HashMap<>();
        for (int i = 0; i < externals.size(); i += BATCH_SIZE) {
            List<String> chunk = externals.subList(i, Math.min(i + BATCH_SIZE, externals.size()));
            teacherRepository.findByTeacherIdExternalIn(chunk)
                    .forEach(t -> existingByExternal.put(t.getTeacherIdExternal(), t));
        }
        List<Teacher> toInsert = new ArrayList<>();
        List<Teacher> toUpdate = new ArrayList<>();
        for (TeacherInfo info : infos.values()) {
            Teacher existing = existingByExternal.get(info.teacherIdExternal());
            if (existing == null) {
                Teacher t = new Teacher();
                t.setTeacherIdExternal(trimMax(info.teacherIdExternal(), MAX_LEN_TEACHER_EXT));
                t.setFirstName(trimMax(info.firstName(), MAX_LEN_NAME));
                t.setLastName(trimMax(info.lastName(), MAX_LEN_NAME));
                t.setGrowthSheetUploadId(growthSheetUploadId);
                toInsert.add(t);
                continue;
            }
            // Backfill / refresh names from sheet when missing or changed (IDs alone were saved before).
            String newFirst = trimMax(info.firstName(), MAX_LEN_NAME);
            String newLast = trimMax(info.lastName(), MAX_LEN_NAME);
            boolean nameMissing = isBlankName(existing.getFirstName()) || isBlankName(existing.getLastName());
            boolean nameChanged = !Objects.equals(nullToEmpty(existing.getFirstName()), nullToEmpty(newFirst))
                    || !Objects.equals(nullToEmpty(existing.getLastName()), nullToEmpty(newLast));
            if ((nameMissing || nameChanged) && (!isBlankName(newFirst) || !isBlankName(newLast))) {
                existing.setFirstName(newFirst);
                existing.setLastName(newLast);
                if (existing.getGrowthSheetUploadId() == null) {
                    existing.setGrowthSheetUploadId(growthSheetUploadId);
                }
                toUpdate.add(existing);
            }
        }
        for (int i = 0; i < toInsert.size(); i += BATCH_SIZE) {
            List<Teacher> chunk = toInsert.subList(i, Math.min(i + BATCH_SIZE, toInsert.size()));
            teacherRepository.saveAll(chunk);
        }
        for (int i = 0; i < toUpdate.size(); i += BATCH_SIZE) {
            List<Teacher> chunk = toUpdate.subList(i, Math.min(i + BATCH_SIZE, toUpdate.size()));
            teacherRepository.saveAll(chunk);
        }
    }

    private static boolean isBlankName(String s) {
        return s == null || s.isBlank();
    }

    // ==================== Student resolution ====================

    private Map<String, Integer> resolveAndPersistStudentsByCampus(List<GrowthSheetRowDto> validRows, int growthSheetUploadId,
                                                                   Map<String, Integer> gradeCodeToId, Map<String, Integer> campusCodeToId) {
        Map<String, StudentInfo> infos = new HashMap<>();
        for (GrowthSheetRowDto row : validRows) {
            String campusStr = row.getCampusId() != null ? row.getCampusId().trim() : null;
            Integer campusId = campusStr != null && !campusStr.isBlank() ? campusCodeToId.get(campusStr.toLowerCase()) : null;
            if (campusId == null) continue; // will be reported as "Campus not found" in processGrowthRecords
            String localId = row.getLocalId();
            if (localId == null || localId.isBlank()) continue;
            localId = localId.trim();
            String key = campusId + ":" + localId;
            if (!infos.containsKey(key)) {
                infos.put(key, new StudentInfo(localId, nullToEmpty(row.getFirstName()), nullToEmpty(row.getLastName()),
                        row.getGradeCode(), row.getSpecialEdIndicator(), row.getEconomicDisadvantage(),
                        row.getEmergentBilingual(), row.getEthnicity()));
            }
        }
        if (infos.isEmpty()) return Map.of();

        List<Integer> campusIds = infos.keySet().stream()
                .map(k -> {
                    int colon = k.indexOf(':');
                    return colon > 0 ? Integer.valueOf(k.substring(0, colon)) : null;
                })
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<String, Integer> merged = new HashMap<>();
        for (Integer campusId : campusIds) {
            String prefix = campusId + ":";
            Map<String, StudentInfo> forCampus = new HashMap<>();
            infos.forEach((key, info) -> {
                if (key.startsWith(prefix)) forCampus.put(key, info);
            });
            Map<String, Integer> perCampus = resolveAndPersistStudents(campusId, forCampus, growthSheetUploadId, gradeCodeToId);
            merged.putAll(perCampus);
        }
        return merged;
    }

    private Map<String, Integer> resolveAndPersistStudents(int campusId, Map<String, StudentInfo> infos, int growthSheetUploadId, Map<String, Integer> gradeCodeToId) {
        if (infos.isEmpty()) return Map.of();
        List<String> localIds = infos.values().stream().map(info -> info.localId()).distinct().toList();
        Map<String, Integer> result = new HashMap<>();
        for (int i = 0; i < localIds.size(); i += BATCH_SIZE) {
            List<String> chunk = localIds.subList(i, Math.min(i + BATCH_SIZE, localIds.size()));
            studentRepository.findByCampusIdAndLocalIdIn(campusId, chunk).forEach(s -> result.put(campusId + ":" + s.getLocalId(), s.getStudentId()));
        }
        List<Student> toInsert = new ArrayList<>();
        for (StudentInfo info : infos.values()) {
            String key = campusId + ":" + info.localId();
            if (result.containsKey(key)) continue;
            String gCode = info.gradeCode() != null ? info.gradeCode().trim().toLowerCase() : null;
            Integer gradeId = gCode != null ? gradeCodeToId.get(gCode) : null;
            if (gradeId == null) continue;
            Student s = new Student();
            s.setLocalId(trimMax(info.localId(), MAX_LEN_LOCAL_ID));
            s.setFirstName(trimMax(info.firstName(), MAX_LEN_NAME));
            s.setLastName(trimMax(info.lastName(), MAX_LEN_NAME));
            s.setCampusId(campusId);
            s.setGradeId(gradeId);
            s.setSpecialEdIndicator(info.specialEdIndicator());
            s.setEconomicDisadvantage(info.economicDisadvantage());
            s.setEmergentBilingual(trimMax(info.emergentBilingual(), MAX_LEN_DEMO));
            s.setEthnicity(trimMax(info.ethnicity(), MAX_LEN_DEMO));
            s.setGrowthSheetUploadId(growthSheetUploadId);
            toInsert.add(s);
        }
        for (int i = 0; i < toInsert.size(); i += BATCH_SIZE) {
            List<Student> chunk = toInsert.subList(i, Math.min(i + BATCH_SIZE, toInsert.size()));
            List<Student> saved = studentRepository.saveAll(chunk);
            saved.forEach(student -> result.put(campusId + ":" + student.getLocalId(), student.getStudentId()));
        }
        return result;
    }

    // ==================== StudentGrowthRecords (schema: unique DistrictId, AcademicYearId, QuarterCode, LocalId, CampusCode, GradeCode, SubjectCode, TeacherId, TestLang) ====================

    /**
     * Loads growth rows for this district/year/quarter and file local IDs, keyed by {@link #sgrMatchKey}.
     */
    private Map<String, StudentGrowthRecord> loadExistingSgrByLocalIds(
            int districtId, int academicYearId, String quarterCode, Set<String> localIds) {
        if (localIds.isEmpty()) {
            return Map.of();
        }
        Map<String, StudentGrowthRecord> map = new HashMap<>();
        List<String> ids = new ArrayList<>(localIds);
        for (int i = 0; i < ids.size(); i += LOCAL_ID_IN_CHUNK) {
            List<String> chunk = ids.subList(i, Math.min(i + LOCAL_ID_IN_CHUNK, ids.size()));
            for (StudentGrowthRecord r : studentGrowthRecordRepository
                    .findAllByDistrictIdAndAcademicYearIdAndQuarterCodeAndLocalIdIn(
                            districtId, academicYearId, quarterCode, chunk)) {
                map.put(sgrMatchKey(
                        r.getDistrictId(), r.getAcademicYearId(), r.getQuarterCode(), r.getLocalId(),
                        r.getCampusCode(), r.getGradeCode(), r.getSubjectCode(), r.getTeacherId(), r.getTestLang()), r);
            }
        }
        return map;
    }

    /**
     * @param rawscoresByNaturalKey cut-score rows for this upload's district/year, keyed by {@link #rawscoreNaturalKey}
     * @param subjectIdToCanonicalCode DB {@link Subject} codes by id
     * @param subjectUpperKeyToCanonical uppercase subject code → DB spelling (STAAR remap targets)
     * @param gradeIdToCanonicalCode current grade code by id (same as growth row; used for {@code quarterPerLevel} Rawscores key)
     * @param gradeIdToPreviousForStaarPerLevel previous grade by id — <strong>only</strong> for {@code staarPerLevel} Rawscores key
     */
    private UploadResult processGrowthRecords(
            int growthSheetUploadId,
            int districtId,
            int academicYearId,
            String quarterCode,
            List<GrowthSheetRowDto> validRows,
            List<String> skippedEntries,
            Map<String, Integer> gradeCodeToId,
            Map<String, Integer> subjectCodeToId,
            Map<String, Integer> campusCodeToId,
            Map<String, Integer> studentIdByCampusLocal,
            Map<String, Rawscores> rawscoresByNaturalKey,
            Map<Integer, String> subjectIdToCanonicalCode,
            Map<String, String> subjectUpperKeyToCanonical,
            Map<Integer, String> gradeIdToCanonicalCode,
            Map<Integer, String> gradeIdToPreviousForStaarPerLevel) {
        Objects.requireNonNull(rawscoresByNaturalKey, "rawscoresByNaturalKey");
        Objects.requireNonNull(subjectIdToCanonicalCode, "subjectIdToCanonicalCode");
        Objects.requireNonNull(subjectUpperKeyToCanonical, "subjectUpperKeyToCanonical");
        Objects.requireNonNull(gradeIdToCanonicalCode, "gradeIdToCanonicalCode");
        Objects.requireNonNull(gradeIdToPreviousForStaarPerLevel, "gradeIdToPreviousForStaarPerLevel");
        List<String> errors = new ArrayList<>(skippedEntries);
        int inserted = 0;
        int updated = 0;
        Set<String> insertedKeysInThisRun = new HashSet<>();
        final int maxCodeLen = 50;

        List<GrowthRowResolved> resolvedRows = new ArrayList<>();
        Set<String> localIds = new HashSet<>();
        for (int idx = 0; idx < validRows.size(); idx++) {
            GrowthSheetRowDto row = validRows.get(idx);
            int rowNum = idx + 2;
            ResolveResult result = resolveRow(row, gradeCodeToId, subjectCodeToId, campusCodeToId, studentIdByCampusLocal);
            if (result.error() != null) {
                errors.add(skippedEntry(rowNum, result.error(), row));
                continue;
            }
            ResolvedRow resolved = result.row();
            String testLang = trimMax(row.getTestLang(), MAX_LEN_TEST_LANG);
            String campusCode = row.getCampusId() != null ? trimMax(row.getCampusId(), maxCodeLen) : "";
            String gradeCode = row.getGradeCode() != null ? trimMax(row.getGradeCode(), maxCodeLen) : "";
            String subjectCode = row.getSubjectCode() != null ? trimMax(row.getSubjectCode(), maxCodeLen) : "";
            String matchKey = sgrMatchKey(
                    districtId, academicYearId, quarterCode, resolved.localId(),
                    campusCode, gradeCode, subjectCode, resolved.teacherId(), testLang);
            resolvedRows.add(new GrowthRowResolved(row, resolved, campusCode, gradeCode, subjectCode, testLang, matchKey));
            localIds.add(resolved.localId());
        }

        Map<String, StudentGrowthRecord> existingByNaturalKey =
                loadExistingSgrByLocalIds(districtId, academicYearId, quarterCode, localIds);

        List<StudentGrowthRecordWriteRow> toInsert = new ArrayList<>();
        List<StudentGrowthRecordWriteRow> toUpdate = new ArrayList<>();

        for (GrowthRowResolved g : resolvedRows) {
            GrowthSheetRowDto row = g.row();
            ResolvedRow resolved = g.resolved();
            String matchKey = g.matchKey();
            StudentGrowthRecord existing = existingByNaturalKey.get(matchKey);
            String canonSubject = subjectIdToCanonicalCode.get(resolved.subjectId());
            String canonGrade = gradeIdToCanonicalCode.get(resolved.gradeId());
            boolean skipPerfLevels = skipStaarPerLevelForSubject(canonSubject, g.subjectCode());

            Integer staarPerLevel;
            Integer quarterPerLevel;
            Integer app;
            Integer meets;
            Integer masters;

            Rawscores rawQuarterCuts =
                    (canonSubject != null && !canonSubject.isBlank() && canonGrade != null && !canonGrade.isBlank())
                            ? rawscoresByNaturalKey.get(rawscoreNaturalKey(canonSubject, canonGrade, g.testLang()))
                            : null;
            quarterPerLevel = quarterPerLevelFromQuarterScore(row.getQuarterScore(), rawQuarterCuts);
            app = quarterThresholdFlagFromQuarterScore(
                    row.getQuarterScore(), rawQuarterCuts != null ? rawQuarterCuts.getApproachGL() : null);
            meets = quarterThresholdFlagFromQuarterScore(
                    row.getQuarterScore(), rawQuarterCuts != null ? rawQuarterCuts.getMeetGL() : null);
            masters = quarterThresholdFlagFromQuarterScore(
                    row.getQuarterScore(), rawQuarterCuts != null ? rawQuarterCuts.getMasterGL() : null);

            if (skipPerfLevels) {
                staarPerLevel = null;
            } else {
                String previousGradeForStaar = gradeIdToPreviousForStaarPerLevel.get(resolved.gradeId());
                String subjectForStaarCuts = subjectCodeForStaarPerLevelOnly(canonSubject, previousGradeForStaar, subjectUpperKeyToCanonical);
                Rawscores rawStaarCuts = (subjectForStaarCuts != null && !subjectForStaarCuts.isBlank()
                        && previousGradeForStaar != null && !previousGradeForStaar.isBlank())
                        ? rawscoresByNaturalKey.get(rawscoreNaturalKey(subjectForStaarCuts, previousGradeForStaar, g.testLang()))
                        : null;
                staarPerLevel = staarPerLevelFromStaar(row.getStaar(), rawStaarCuts);
            }

            Integer delta = deltaFromPerformanceLevels(quarterPerLevel, staarPerLevel);
            BigDecimal growth = calculateGrowth(staarPerLevel, quarterPerLevel, delta);
            BigDecimal hb1416 = calculateHB1416(staarPerLevel);
            BigDecimal hb1416Delta = calculateHB1416Delta(hb1416, quarterPerLevel);
            BigDecimal totalGrowthForQuarter = calculateTotalGrowthForQuarter(growth, hb1416Delta);
            BigDecimal componentScore = calculateComponentScore(app, meets, masters);

            StudentGrowthRecordWriteRow writeRow = new StudentGrowthRecordWriteRow(
                    existing != null ? existing.getStudentGrowthRecordId() : null,
                    growthSheetUploadId,
                    academicYearId,
                    quarterCode,
                    resolved.localId(),
                    districtId,
                    g.campusCode(),
                    g.gradeCode(),
                    g.subjectCode(),
                    resolved.teacherId(),
                    g.testLang(),
                    row.getStaar(),
                    staarPerLevel,
                    row.getQuarterScore(),
                    quarterPerLevel,
                    app,
                    meets,
                    masters,
                    componentScore,
                    delta,
                    growth,
                    hb1416,
                    hb1416Delta,
                    totalGrowthForQuarter);

            if (existing != null) {
                toUpdate.add(writeRow);
            } else if (insertedKeysInThisRun.contains(matchKey)) {
                errors.add(duplicateErrorJson(resolved.localId(), row.getCampusId(), row.getGradeCode(), row.getSubjectCode(), g.testLang()));
            } else {
                toInsert.add(writeRow);
                insertedKeysInThisRun.add(matchKey);
            }
        }

        List<StudentGrowthRecordWriteRow> duplicateRows = new ArrayList<>();
        inserted += studentGrowthRecordRepository.batchInsertRecords(toInsert, duplicateRows);
        for (StudentGrowthRecordWriteRow dup : duplicateRows) {
            errors.add(duplicateErrorJson(dup.localId(), dup.campusCode(), dup.gradeCode(), dup.subjectCode(), dup.testLang()));
        }
        if (!toUpdate.isEmpty()) {
            studentGrowthRecordRepository.batchUpdateRecords(toUpdate);
            updated = toUpdate.size();
        }
        return new UploadResult(inserted, updated, errors);
    }

    /** True if only STAAR performance level is skipped; quarterPerLevel and App/Meets/Masters still use QuarterScore. */
    private static boolean skipStaarPerLevelForSubject(String canonicalSubjectCode, String sheetSubjectCode) {
        String code = (canonicalSubjectCode != null && !canonicalSubjectCode.isBlank())
                ? canonicalSubjectCode
                : sheetSubjectCode;
        if (code == null || code.isBlank()) {
            return false;
        }
        return SUBJECTS_SKIP_STAAR_PER_LEVEL.contains(code.trim().toUpperCase(Locale.ROOT));
    }

    /**
     * Maps STAAR percentage to performance level using {@link Rawscores} GL cut scores only.
     * {@code null} STAAR → {@code null}. If there is no matching rawscores row or any GL threshold is missing,
     * returns {@code null} (no fixed-band fallback).
     */
    static Integer staarPerLevelFromStaar(BigDecimal staar, Rawscores cuts) {
        if (staar == null) {
            return null;
        }
        if (cuts != null && rawscoresGlCutScoresComplete(cuts)) {
            return performanceBandFromIntegerCuts(staar,
                    cuts.getHighNotMeetGL(), cuts.getApproachGL(), cuts.getHighApproachGL(),
                    cuts.getMeetGL(), cuts.getMasterGL());
        }
        return null;
    }

    /**
     * Maps {@link GrowthSheetRowDto#getQuarterScore()} (percentage) to 0–5 using {@link Rawscores} <strong>*GLLatest</strong> cut columns.
     */
    static Integer quarterPerLevelFromQuarterScore(BigDecimal quarterScore, Rawscores cuts) {
        if (quarterScore == null) {
            return null;
        }
        if (cuts != null && rawscoresGlLatestCutScoresComplete(cuts)) {
            return performanceBandFromIntegerCuts(quarterScore,
                    cuts.getHighNotMeetGLLatest(), cuts.getApproachGLLatest(), cuts.getHighApproachGLLatest(),
                    cuts.getMeetGLLatest(), cuts.getMasterGLLatest());
        }
        return null;
    }

    /**
     * Binary threshold flag from QuarterScore vs a single Rawscores latest cut column.
     * Returns {@code 1} when {@code quarterScore >= cutScore}, {@code 0} when below the cut, and {@code null}
     * when either value is unavailable.
     */
    static Integer quarterThresholdFlagFromQuarterScore(BigDecimal quarterScore, Integer cutScore) {
        if (quarterScore == null || cutScore == null) {
            return null;
        }
        return quarterScore.compareTo(BigDecimal.valueOf(cutScore)) >= 0 ? 1 : 0;
    }

    /**
     * Component score from App/Meets/Masters flags using {@code ((master + meet + app) / 3) * 100}.
     */
    static BigDecimal calculateComponentScore(Integer app, Integer meets, Integer masters) {
        if (app == null || meets == null || masters == null) {
            return null;
        }
        return BigDecimal.valueOf(app + meets + masters)
                .divide(BigDecimal.valueOf(3), 4, RoundingMode.HALF_DOWN)
                .multiply(BigDecimal.valueOf(100));
    }

    /**
     * {@code quarterPerLevel - staarPerLevel} when both are non-null (same idea as {@code quarterPerLevel.subtract(staarPerLevel)} for {@link Integer} levels).
     */
    static Integer deltaFromPerformanceLevels(Integer quarterPerLevel, Integer staarPerLevel) {
        if (quarterPerLevel == null || staarPerLevel == null) {
            return null;
        }
        return quarterPerLevel - staarPerLevel;
    }

    /**
     * Growth score from performance levels. {@code quarterPerLevel} is the quarter performance band (same as persisted {@code QuarterPerLevel}).
     * Mirrors rule blocks: conditions 1–4 require non-null {@code staarPerLevel} and {@code delta}; condition 4 uses {@code delta > 0}.
     * Extra +0.25 when STAAR level is 0 or 1 and {@code quarterPerLevel} is 2–5 (adds to prior {@code growth}, or from zero if only bonus applies).
     */
    static BigDecimal calculateGrowth(Integer staarPerLevel, Integer quarterPerLevel, Integer delta) {
        if (staarPerLevel == null || delta == null) {
            return null;
        }
        BigDecimal s = BigDecimal.valueOf(staarPerLevel);
        BigDecimal d = BigDecimal.valueOf(delta);
        BigDecimal growth = BigDecimal.ZERO;

        if ((s.compareTo(BigDecimal.valueOf(4)) == 0 || s.compareTo(BigDecimal.valueOf(5)) == 0)
                && d.compareTo(BigDecimal.ZERO) == 0) {
            growth = BigDecimal.ONE;
        } else if (s.compareTo(BigDecimal.ONE) >= 0 && s.compareTo(BigDecimal.valueOf(3)) <= 0
                && d.compareTo(BigDecimal.ZERO) == 0) {
            growth = new BigDecimal("0.5");
        } else if (s.compareTo(BigDecimal.ZERO) == 0 && d.compareTo(BigDecimal.ZERO) == 0) {
            growth = BigDecimal.ZERO;
        } else if (s.compareTo(BigDecimal.ZERO) >= 0 && s.compareTo(BigDecimal.valueOf(4)) <= 0
                && d.compareTo(BigDecimal.ZERO) > 0) {
            growth = BigDecimal.ONE;
        }

        if (quarterPerLevel != null) {
            BigDecimal q = BigDecimal.valueOf(quarterPerLevel);
            if ((s.compareTo(BigDecimal.ZERO) == 0 || s.compareTo(BigDecimal.ONE) == 0)
                    && q.compareTo(BigDecimal.valueOf(2)) >= 0 && q.compareTo(BigDecimal.valueOf(5)) <= 0) {
                growth = (growth != null ? growth : BigDecimal.ZERO).add(new BigDecimal("0.25"));
            }
        }

        return growth;
    }

    /**
     * HB1416 from STAAR performance level: {@link BigDecimal#ONE} if level is 0 or 1, else {@link BigDecimal#ZERO}.
     * {@code null} if {@code staarPerLevel} is null. Levels are integers 0–5 from Rawscores bands.
     */
    public static BigDecimal calculateHB1416(Integer staarPerLevel) {
        if (staarPerLevel == null) {
            return null;
        }
        BigDecimal s = BigDecimal.valueOf(staarPerLevel);
        return (s.compareTo(BigDecimal.ZERO) == 0 || s.compareTo(BigDecimal.ONE) == 0)
                ? BigDecimal.ONE
                : BigDecimal.ZERO;
    }

    /**
     * {@code 0.25} when {@code HB1416 == 1} and {@code quarterPerLevel > 1}; otherwise {@link BigDecimal#ZERO}.
     * {@code null} if {@code hb1416} or {@code quarterPerLevel} is null.
     */
    public static BigDecimal calculateHB1416Delta(BigDecimal hb1416, Integer quarterPerLevel) {
        if (hb1416 == null || quarterPerLevel == null) {
            return null;
        }
        BigDecimal q = BigDecimal.valueOf(quarterPerLevel);
        if (hb1416.compareTo(BigDecimal.ONE) == 0 && q.compareTo(BigDecimal.ONE) > 0) {
            return new BigDecimal("0.25");
        }
        return BigDecimal.ZERO;
    }

    /**
     * {@code growth.add(hb1416Delta)} with null-safe {@code hb1416Delta} (treated as zero when {@code growth} is non-null).
     * {@code null} when {@code growth} is {@code null}.
     */
    public static BigDecimal calculateTotalGrowthForQuarter(BigDecimal growth, BigDecimal hb1416Delta) {
        if (growth == null) {
            return null;
        }
        return growth.add(hb1416Delta != null ? hb1416Delta : BigDecimal.ZERO);
    }

    private static boolean rawscoresGlCutScoresComplete(Rawscores r) {
        return r.getHighNotMeetGL() != null
                && r.getApproachGL() != null
                && r.getHighApproachGL() != null
                && r.getMeetGL() != null
                && r.getMasterGL() != null;
    }

    private static boolean rawscoresGlLatestCutScoresComplete(Rawscores r) {
        return r.getHighNotMeetGLLatest() != null
                && r.getApproachGLLatest() != null
                && r.getHighApproachGLLatest() != null
                && r.getMeetGLLatest() != null
                && r.getMasterGLLatest() != null;
    }

    /**
     * Same band order as STAAR: high not meet → approach → high approach → meet → master → above masters.
     */
    private static Integer performanceBandFromIntegerCuts(BigDecimal score,
                                                            Integer highNotMeetGl,
                                                            Integer approachGl,
                                                            Integer highApproachGl,
                                                            Integer meetGl,
                                                            Integer masterGl) {
        if (score.compareTo(BigDecimal.valueOf(highNotMeetGl)) <= 0) {
            return 0;
        }
        if (score.compareTo(BigDecimal.valueOf(approachGl)) <= 0) {
            return 1;
        }
        if (score.compareTo(BigDecimal.valueOf(highApproachGl)) <= 0) {
            return 2;
        }
        if (score.compareTo(BigDecimal.valueOf(meetGl)) <= 0) {
            return 3;
        }
        if (score.compareTo(BigDecimal.valueOf(masterGl)) <= 0) {
            return 4;
        }
        return 5;
    }

    /** Builds match key aligned with UQ_StudentGrowthRecords_NaturalKey (string codes). */
    private static String sgrMatchKey(int districtId, int academicYearId, String quarterCode, String localId,
                                      String campusCode, String gradeCode, String subjectCode, String teacherId, String testLang) {
        String tl = testLang != null ? testLang.trim() : "";
        String camp = campusCode != null ? campusCode : "";
        String grd = gradeCode != null ? gradeCode : "";
        String subj = subjectCode != null ? subjectCode : "";
        String tid = teacherId != null ? teacherId.trim() : "";
        String lid = localId != null ? localId.trim() : "";
        String qc = quarterCode != null ? quarterCode.trim() : "";
        return districtId + SGR_KEY_SEP + academicYearId + SGR_KEY_SEP + qc + SGR_KEY_SEP + lid + SGR_KEY_SEP + camp
                + SGR_KEY_SEP + grd + SGR_KEY_SEP + subj + SGR_KEY_SEP + tid + SGR_KEY_SEP + tl;
    }

    /** Resolves row and validates by code. Returns ResolveResult with row or error message (e.g. "Campus not found: RE"). */
    private ResolveResult resolveRow(GrowthSheetRowDto row,
                                     Map<String, Integer> gradeCodeToId,
                                     Map<String, Integer> subjectCodeToId,
                                     Map<String, Integer> campusCodeToId,
                                     Map<String, Integer> studentIdByCampusLocal) {
        String campusStr = row.getCampusId() != null ? row.getCampusId().trim() : null;
        if (campusStr == null || campusStr.isBlank())
            return new ResolveResult(null, "Campus not found (empty)");
        String campusKey = campusStr.toLowerCase();
        Integer campusId = campusCodeToId.get(campusKey);
        if (campusId == null && campusKey.contains(".")) {
            try {
                double d = Double.parseDouble(campusKey);
                if (d == Math.floor(d) && !Double.isInfinite(d))
                    campusId = campusCodeToId.get(String.valueOf((int) d));
            } catch (NumberFormatException ignored) { }
        }
        if (campusId == null)
            return new ResolveResult(null, "Campus not found: " + row.getCampusId());

        String localId = row.getLocalId() != null ? row.getLocalId().trim() : null;
        if (localId == null || localId.isBlank())
            return new ResolveResult(null, "Student ID (Local ID) missing");

        String gradeCode = row.getGradeCode() != null ? row.getGradeCode().trim().toLowerCase() : null;
        Integer gradeId = gradeCode != null ? gradeCodeToId.get(gradeCode) : null;
        if (gradeId == null)
            return new ResolveResult(null, "Grade not found: " + row.getGradeCode());

        String subjectCode = row.getSubjectCode() != null ? row.getSubjectCode().trim().toLowerCase() : null;
        Integer subjectId = subjectCode != null ? subjectCodeToId.get(subjectCode) : null;
        if (subjectId == null)
            return new ResolveResult(null, "Subject not found: " + row.getSubjectCode());

        String campusLocalKey = campusId + ":" + localId;
        Integer studentId = studentIdByCampusLocal.get(campusLocalKey);
        if (studentId == null)
            return new ResolveResult(null, "Student not found: " + localId + " (Campus: " + row.getCampusId() + ")");

        String teacherId = row.getTeacherIdExternal() != null ? trimMax(row.getTeacherIdExternal().trim(), MAX_LEN_TEACHER_EXT) : null;
        if (teacherId == null || teacherId.isBlank())
            return new ResolveResult(null, "Instructor ID missing");

        return new ResolveResult(new ResolvedRow(campusId, gradeId, subjectId, localId, teacherId), null);
    }

    // ==================== Helpers ====================

    private static long elapsedMs(long startNano) {
        return (System.nanoTime() - startNano) / 1_000_000L;
    }

    private static GrowthSheetUploadResponse failedResponse(String message) {
        GrowthSheetUploadResponse r = new GrowthSheetUploadResponse();
        r.setStatus(STATUS_FAILED);
        r.setErrorMessage(message);
        return r;
    }

    private static String skippedEntry(int rowNumber, String reason, GrowthSheetRowDto row) {
        String localId = row != null && row.getLocalId() != null ? "\"" + escapeJson(row.getLocalId().trim()) + "\"" : "null";
        String campusId = row != null && row.getCampusId() != null && !row.getCampusId().isBlank() ? "\"" + escapeJson(row.getCampusId().trim()) + "\"" : "null";
        String gradeCode = row != null && row.getGradeCode() != null ? "\"" + escapeJson(row.getGradeCode().trim()) + "\"" : "null";
        String subjectCode = row != null && row.getSubjectCode() != null ? "\"" + escapeJson(row.getSubjectCode().trim()) + "\"" : "null";
        return "{\"row\":" + rowNumber + ",\"reason\":\"" + escapeJson(reason) + "\",\"localId\":" + localId + ",\"campusId\":" + campusId + ",\"gradeCode\":" + gradeCode + ",\"subjectCode\":" + subjectCode + "}";
    }

    /** Same structure as skippedEntry: row, reason, localId, campusId (string), gradeCode, subjectCode, testLang. */
    private static String duplicateErrorJson(String localId, String campusId, String gradeCode, String subjectCode, String testLang) {
        String reason = "Duplicate row: same (DistrictId, AcademicYearId, QuarterCode, LocalId, CampusCode, GradeCode, SubjectCode, TeacherId, TestLang) already in upload.";
        String localIdJson = localId != null ? "\"" + escapeJson(localId) + "\"" : "null";
        String campusIdJson = campusId != null && !campusId.isBlank() ? "\"" + escapeJson(campusId.trim()) + "\"" : "null";
        String gradeCodeJson = gradeCode != null ? "\"" + escapeJson(gradeCode.trim()) + "\"" : "null";
        String subjectCodeJson = subjectCode != null ? "\"" + escapeJson(subjectCode.trim()) + "\"" : "null";
        String testLangJson = testLang != null ? "\"" + escapeJson(testLang) + "\"" : "null";
        return "{\"reason\":\"" + escapeJson(reason) + "\",\"localId\":" + localIdJson
                + ",\"campusId\":" + campusIdJson + ",\"gradeCode\":" + gradeCodeJson
                + ",\"subjectCode\":" + subjectCodeJson + ",\"testLang\":" + testLangJson + "}";
    }

    private static String escapeJson(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String trimMax(String s, int max) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static GrowthSheetUploadResponse toResponse(GrowthSheetUpload upload) {
        GrowthSheetUploadResponse r = new GrowthSheetUploadResponse();
        r.setGrowthSheetUploadId(upload.getGrowthSheetUploadId());
        r.setDistrictId(upload.getDistrictId());
        r.setAcademicYearId(upload.getAcademicYearId());
        r.setQuarterCode(upload.getQuarterCode());
        r.setFileName(upload.getFileName());
        r.setUploadedAt(upload.getUploadedAt());
        r.setUploadedBy(upload.getUploadedBy());
        r.setRecordCount(upload.getRecordCount());
        r.setUpdatedCount(upload.getUpdatedCount());
        r.setSkippedCount(upload.getSkippedCount());
        r.setStatus(upload.getStatus());
        r.setErrorMessage(upload.getErrorMessage());
        return r;
    }

    // ---------- Internal records ----------

    private record GrowthRowResolved(GrowthSheetRowDto row, ResolvedRow resolved, String campusCode, String gradeCode, String subjectCode, String testLang, String matchKey) {}

    private record ValidRowsResult(List<GrowthSheetRowDto> validRows, List<String> skippedEntries) {}
    private record UploadResult(int insertedCount, int updatedCount, List<String> errors) {}
    /** Result of resolveRow: either the resolved row or an error message (e.g. "Campus not found: RE"). */
    private record ResolveResult(ResolvedRow row, String error) {}
    private record ResolvedRow(int campusId, int gradeId, int subjectId, String localId, String teacherId) {}
    private record TeacherInfo(String teacherIdExternal, String firstName, String lastName) {}
    private record StudentInfo(String localId, String firstName, String lastName, String gradeCode,
                              Boolean specialEdIndicator, Boolean economicDisadvantage,
                              String emergentBilingual, String ethnicity) {}
}
