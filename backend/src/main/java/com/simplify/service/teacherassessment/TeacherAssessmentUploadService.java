package com.simplify.service.teacherassessment;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simplify.dto.teacherassessment.TeacherAssessmentSheetRowDto;
import com.simplify.dto.teacherassessment.TeacherAssessmentRecordPageResponse;
import com.simplify.dto.teacherassessment.TeacherAssessmentRecordResponse;
import com.simplify.dto.teacherassessment.TeacherAssessmentUploadRequest;
import com.simplify.dto.teacherassessment.TeacherAssessmentUploadResponse;
import com.simplify.entity.AcademicYear;
import com.simplify.entity.DistrictQuarter;
import com.simplify.entity.TeacherAssessmentRecord;
import com.simplify.entity.TeacherAssessmentUpload;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.TeacherAssessmentRecordRepository;
import com.simplify.repository.TeacherAssessmentRecordWriteRow;
import com.simplify.repository.TeacherAssessmentUploadRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class TeacherAssessmentUploadService {

    private static final Logger log = LoggerFactory.getLogger(TeacherAssessmentUploadService.class);

    private static final int MAX_LEN_UPLOAD_BY = 50;

    private static final String STATUS_PROCESSING = "Processing";
    private static final String STATUS_COMPLETED = "Completed";
    private static final String STATUS_FAILED = "Failed";

    private static final ObjectMapper JSON = new ObjectMapper();

    /** Max detail rows in errorMessage JSON (large uploads may skip many rows). */
    private static final int MAX_SKIPPED_DETAILS = 500;

    /** Upper bound for listing assessment records per request (SQL OFFSET/FETCH page size). */
    private static final int MAX_RECORD_PAGE_LIMIT = 100;

    /** Default multiplier for sheet walkthrough/observation scores (e.g. 3.5 × 20 = 70). */
    public static final BigDecimal DEFAULT_SCORE_MULTIPLIER = BigDecimal.valueOf(20);

    private final TeacherAssessmentUploadRepository uploadRepository;
    private final TeacherAssessmentRecordRepository recordRepository;
    private final TeacherAssessmentSheetParser parser;
    private final DistrictRepository districtRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final AcademicYearRepository academicYearRepository;

    public TeacherAssessmentUploadService(
            TeacherAssessmentUploadRepository uploadRepository,
            TeacherAssessmentRecordRepository recordRepository,
            TeacherAssessmentSheetParser parser,
            DistrictRepository districtRepository,
            DistrictQuarterRepository districtQuarterRepository,
            AcademicYearRepository academicYearRepository) {
        this.uploadRepository = uploadRepository;
        this.recordRepository = recordRepository;
        this.parser = parser;
        this.districtRepository = districtRepository;
        this.districtQuarterRepository = districtQuarterRepository;
        this.academicYearRepository = academicYearRepository;
    }

    /**
     * Deletes teacher assessment upload and its TeacherAssessmentRecords only. Does not delete Teachers.
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteUploadAndAssociatedData(Integer teacherAssessmentUploadId) {
        if (uploadRepository.findById(teacherAssessmentUploadId).isEmpty()) {
            throw new IllegalArgumentException("Teacher assessment upload not found: " + teacherAssessmentUploadId);
        }
        recordRepository.deleteByTeacherAssessmentUploadId(teacherAssessmentUploadId);
        uploadRepository.deleteById(teacherAssessmentUploadId);
    }

    public Optional<String> validateRequest(TeacherAssessmentUploadRequest request) {
        if (request.getDistrictId() == null || districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return Optional.of("District not found: " + request.getDistrictId());
        }
        if (request.getAcademicYearId() != null
                && academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
            return Optional.of("Academic year not found: " + request.getAcademicYearId());
        }
        BigDecimal multiplier = resolveScoreMultiplier(request.getScoreMultiplier());
        if (multiplier.compareTo(BigDecimal.ZERO) <= 0) {
            return Optional.of("scoreMultiplier must be greater than zero");
        }
        return Optional.empty();
    }

    private static BigDecimal resolveScoreMultiplier(BigDecimal scoreMultiplier) {
        return scoreMultiplier != null ? scoreMultiplier : DEFAULT_SCORE_MULTIPLIER;
    }

    /** Validates query params for listing {@code TeacherAssessmentRecords} by district and academic year (both required). */
    public Optional<String> validateListRecordsByDistrictAndAcademicYear(Integer districtId, Integer academicYearId) {
        if (districtId == null) {
            return Optional.of("districtId is required");
        }
        if (academicYearId == null) {
            return Optional.of("academicYearId is required");
        }
        if (districtRepository.findById(districtId).isEmpty()) {
            return Optional.of("District not found: " + districtId);
        }
        if (academicYearRepository.findById(academicYearId).isEmpty()) {
            return Optional.of("Academic year not found: " + academicYearId);
        }
        return Optional.empty();
    }

    public Optional<String> validateRecordListPagination(Integer offset, Integer limit) {
        if (offset == null) {
            return Optional.of("offset is required");
        }
        if (limit == null) {
            return Optional.of("limit is required");
        }
        if (offset < 0) {
            return Optional.of("offset must be >= 0");
        }
        if (limit < 1) {
            return Optional.of("limit must be at least 1");
        }
        if (limit > MAX_RECORD_PAGE_LIMIT) {
            return Optional.of("limit must not exceed " + MAX_RECORD_PAGE_LIMIT);
        }
        return Optional.empty();
    }

    public Optional<String> validateAverageScoreRange(BigDecimal averageScoreMin, BigDecimal averageScoreMax) {
        if (averageScoreMin != null && averageScoreMax != null
                && averageScoreMin.compareTo(averageScoreMax) > 0) {
            return Optional.of("averageScoreMin must be less than or equal to averageScoreMax");
        }
        return Optional.empty();
    }

    /**
     * Assessment rows for the district and academic year (paginated), most recently updated first within each page.
     * Each record includes {@code growth} from StudentGrowthRecords for teacherIdExternal, campusCode, grade, and
     * subjects on the latest growth upload for the request academic year and the current quarter (from today's date).
     */
    public TeacherAssessmentRecordPageResponse listRecordsByDistrictAndAcademicYear(
            Integer districtId, Integer academicYearId, int offset, int limit,
            String gradeCode, String subjectCode,
            BigDecimal averageScoreMin, BigDecimal averageScoreMax,
            String teacherIdExternal, String campusCode) {
        String gradeFilter = normalizeOptionalFilter(gradeCode);
        String subjectFilter = normalizeOptionalFilter(subjectCode);
        String teacherFilter = normalizeOptionalFilter(teacherIdExternal);
        String campusFilter = normalizeOptionalFilter(campusCode);
        long totalCount = recordRepository.countByDistrictIdAndAcademicYearId(
                districtId, academicYearId, teacherFilter, gradeFilter, subjectFilter,
                averageScoreMin, averageScoreMax, campusFilter);
        List<TeacherAssessmentRecord> rows = recordRepository.findRecordsByDistrictIdAndAcademicYearId(
                districtId, academicYearId, teacherFilter, gradeFilter, subjectFilter,
                averageScoreMin, averageScoreMax, campusFilter, offset, limit);
        List<TeacherAssessmentRecordResponse> mapped =
                rows.stream().map(row -> toRecordResponse(row)).toList();

        TeacherAssessmentRecordPageResponse page = new TeacherAssessmentRecordPageResponse();
        page.setRecords(mapped);
        page.setTotalCount(totalCount);
        page.setOffset(offset);
        page.setLimit(limit);

        academicYearRepository
                .findById(academicYearId)
                .flatMap(ay -> resolveCurrentQuarterForDistrict(districtId, ay, LocalDate.now()))
                .ifPresentOrElse(
                        quarter -> {
                            page.setGrowthQuarterCode(quarter.getQuarterCode());
                            attachGrowth(districtId, academicYearId, quarter.getQuarterCode(), mapped);
                        },
                        () -> log.debug(
                                "No current district quarter for districtId={} academicYearId={} asOf={}; growth omitted",
                                districtId,
                                academicYearId,
                                LocalDate.now()));

        return page;
    }

    /**
     * Current quarter for the district: active quarter with the latest resolved start date on or before {@code asOf}
     * (see {@code complete_schema.sql} district-quarter date logic).
     */
    Optional<DistrictQuarter> resolveCurrentQuarterForDistrict(
            Integer districtId, AcademicYear academicYear, LocalDate asOf) {
        DistrictQuarter best = null;
        LocalDate bestStart = null;
        for (DistrictQuarter dq :
                districtQuarterRepository.findByDistrictIdAndAcademicYearIdAndIsActiveTrueOrderBySortOrderAscQuarterCodeAsc(
                        districtId, academicYear.getAcademicYearId())) {
            LocalDate resolvedStart = resolveQuarterStartInAcademicYear(dq, academicYear);
            if (resolvedStart.isAfter(asOf)) {
                continue;
            }
            if (bestStart == null || resolvedStart.isAfter(bestStart)) {
                bestStart = resolvedStart;
                best = dq;
            }
        }
        return Optional.ofNullable(best);
    }

    static LocalDate resolveQuarterStartInAcademicYear(DistrictQuarter quarter, AcademicYear academicYear) {
        int month = quarter.getStartDate().getMonthValue();
        int day = quarter.getStartDate().getDayOfMonth();
        int year =
                month >= 8
                        ? academicYear.getStartDate().getYear()
                        : academicYear.getEndDate().getYear();
        return LocalDate.of(year, month, day);
    }

    private void attachGrowth(
            Integer districtId,
            Integer assessmentAcademicYearId,
            String quarterCode,
            List<TeacherAssessmentRecordResponse> records) {
        if (records.isEmpty()) {
            return;
        }
        List<Integer> recordIds =
                records.stream().map(record -> record.getTeacherAssessmentRecordId()).toList();
        Map<Integer, BigDecimal> growthByRecordId = new HashMap<>();
        for (TeacherAssessmentRecordRepository.TeacherAssessmentGrowthProjection row :
                recordRepository.findGrowthByRecordIds(
                        districtId, assessmentAcademicYearId, assessmentAcademicYearId, quarterCode, recordIds)) {
            Integer recordId = row.getTeacherAssessmentRecordId();
            if (recordId != null) {
                growthByRecordId.put(recordId, row.getGrowth());
            }
        }
        for (TeacherAssessmentRecordResponse r : records) {
            r.setGrowth(growthByRecordId.get(r.getTeacherAssessmentRecordId()));
        }
    }

    private static TeacherAssessmentRecordResponse toRecordResponse(TeacherAssessmentRecord rec) {
        TeacherAssessmentRecordResponse r = new TeacherAssessmentRecordResponse();
        r.setTeacherAssessmentRecordId(rec.getTeacherAssessmentRecordId());
        r.setTeacherAssessmentUploadId(rec.getTeacherAssessmentUploadId());
        r.setDistrictId(rec.getDistrictId());
        r.setAcademicYearId(rec.getAcademicYearId());
        r.setEvaluationId(rec.getEvaluationId());
        r.setTeacherIdExternal(rec.getTeacherIdExternal());
        r.setTeacherFirstName(rec.getTeacherFirstName());
        r.setTeacherLastName(rec.getTeacherLastName());
        r.setSubjects(rec.getSubjects());
        r.setGrade(rec.getGrade());
        r.setEvaluationDate(rec.getEvaluationDate());
        r.setAppraiserFirstName(rec.getAppraiserFirstName());
        r.setAppraiserLastName(rec.getAppraiserLastName());
        r.setAppraiserTitle(rec.getAppraiserTitle());
        r.setCampusCode(rec.getCampusCode());
        r.setWalkthrough1Score(rec.getWalkthrough1Score());
        r.setWalkthrough2Score(rec.getWalkthrough2Score());
        r.setWalkthrough3Score(rec.getWalkthrough3Score());
        r.setObservation1Score(rec.getObservation1Score());
        r.setObservation2Score(rec.getObservation2Score());
        r.setSummativeScore(rec.getSummativeScore());
        r.setAverageScore(rec.getAverageScore());
        r.setCreatedAt(rec.getCreatedAt());
        r.setUpdatedAt(rec.getUpdatedAt());
        r.setCreatedBy(rec.getCreatedBy());
        r.setUpdatedBy(rec.getUpdatedBy());
        return r;
    }

    private static String normalizeOptionalFilter(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String trimMax(String s, int max) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    /** Resolved Teacher Id for storage; not validated against dbo.Teachers. Falls back to Evaluation Id when Teacher Id is blank. */
    static String resolveTeacherIdExternal(TeacherAssessmentSheetRowDto row) {
        String tid = row.getTeacherIdExternal();
        if (tid != null && !tid.isBlank()) {
            return trimMax(tid, 50);
        }
        String evalId = row.getEvaluationId();
        if (evalId != null && !evalId.isBlank()) {
            return trimMax(evalId, 50);
        }
        return null;
    }

    private static String normKey(String s) {
        if (s == null) return "";
        return s.trim().toUpperCase(Locale.ROOT);
    }

    /** In-file dedupe: last row wins for same business key (district/year scope is shared for the file). */
    private static String businessDedupeKey(String teacherIdExternal, TeacherAssessmentSheetRowDto row) {
        return businessKeyFromParts(teacherIdExternal, row.getCampusCode(), row.getSubjects(), row.getGrade());
    }

    private static String businessKeyFromParts(String teacherIdExternal, String campusCode, String subjects, String grade) {
        return normKey(teacherIdExternal)
                + "|"
                + normKey(campusCode)
                + "|"
                + normKey(subjects)
                + "|"
                + normKey(grade);
    }

    @Transactional(rollbackFor = Exception.class)
    public TeacherAssessmentUploadResponse upload(MultipartFile file, TeacherAssessmentUploadRequest request) throws IOException {
        Optional<String> validationError = validateRequest(request);
        if (validationError.isPresent()) {
            return failedResponse(validationError.get());
        }

        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload";
        long tParse = System.nanoTime();
        List<TeacherAssessmentSheetRowDto> rows = parser.parseAll(file.getInputStream(), fileName);
        long parseMs = elapsedMs(tParse);
        if (rows.isEmpty()) {
            return failedResponse(
                    "No rows found. Ensure the first row contains headers such as \"Evaluation Id\" and data rows follow.");
        }

        Integer districtId = request.getDistrictId();
        Integer academicYearId = request.getAcademicYearId();
        String uploadedBy = trimMax(request.getUploadedBy(), MAX_LEN_UPLOAD_BY);
        BigDecimal scoreMultiplier = resolveScoreMultiplier(request.getScoreMultiplier());

        TeacherAssessmentUpload upload = new TeacherAssessmentUpload();
        upload.setDistrictId(districtId);
        upload.setAcademicYearId(academicYearId);
        upload.setFileName(fileName);
        upload.setUploadedBy(uploadedBy);
        upload.setScoreMultiplier(scoreMultiplier);
        upload.setStatus(STATUS_PROCESSING);
        upload.setSkippedCount(0);
        upload.setErrorMessage(null);
        upload = uploadRepository.save(upload);
        int uploadId = upload.getTeacherAssessmentUploadId();

        try {
            long tDedupe = System.nanoTime();
            LinkedHashMap<String, TeacherAssessmentSheetRowDto> lastRowByDedupeKey = new LinkedHashMap<>();
            Map<String, Integer> sheetRowByDedupeKey = new HashMap<>();
            int validationSkipped = 0;
            int supersededByLaterRow = 0;
            List<Map<String, String>> skipDetailEvents = new ArrayList<>();

            for (int idx = 0; idx < rows.size(); idx++) {
                TeacherAssessmentSheetRowDto row = rows.get(idx);
                int sheetRow = idx + 2;

                String eval = trimMax(row.getEvaluationId(), 50);
                if (eval == null || eval.isBlank()) {
                    validationSkipped++;
                    skipDetailEvents.add(
                            skipEvent(
                                    "blank_evaluation_id",
                                    sheetRow,
                                    "",
                                    "Evaluation Id is missing or blank (required)."));
                    continue;
                }
                row.setEvaluationId(eval);
                String teacherExt = resolveTeacherIdExternal(row);
                if (teacherExt == null || teacherExt.isBlank()) {
                    validationSkipped++;
                    skipDetailEvents.add(
                            skipEvent(
                                    "blank_teacher_identifier",
                                    sheetRow,
                                    eval,
                                    "Teacher Id is blank and could not be derived from Evaluation Id."));
                    continue;
                }
                String key = businessDedupeKey(teacherExt, row);
                if (lastRowByDedupeKey.containsKey(key)) {
                    supersededByLaterRow++;
                    TeacherAssessmentSheetRowDto supersededRow = lastRowByDedupeKey.get(key);
                    int supersededSheetRow = sheetRowByDedupeKey.get(key);
                    skipDetailEvents.add(
                            supersededEvent(supersededSheetRow, supersededRow));
                }
                lastRowByDedupeKey.put(key, row);
                sheetRowByDedupeKey.put(key, sheetRow);
            }
            long dedupeMs = elapsedMs(tDedupe);

            int totalSkipped = validationSkipped + supersededByLaterRow;

            long tExisting = System.nanoTime();
            Map<String, Integer> existingRecordIdByBusinessKey =
                    loadExistingRecordIdsByBusinessKey(districtId, academicYearId);
            long existingMs = elapsedMs(tExisting);

            List<TeacherAssessmentRecordWriteRow> toInsert = new ArrayList<>();
            List<TeacherAssessmentRecordWriteRow> toUpdate = new ArrayList<>();
            int inserted = 0;
            int updated = 0;

            for (TeacherAssessmentSheetRowDto row : lastRowByDedupeKey.values()) {
                String teacherExt = resolveTeacherIdExternal(row);
                String campus = trimMax(row.getCampusCode(), 50);
                String subjects = trimMax(row.getSubjects(), 100);
                String grade = trimMax(row.getGrade(), 50);
                String businessKey = businessKeyFromParts(teacherExt, campus, subjects, grade);
                Integer existingId = existingRecordIdByBusinessKey.get(businessKey);

                TeacherAssessmentRecordWriteRow writeRow =
                        toWriteRow(row, teacherExt, existingId, uploadId, districtId, academicYearId, uploadedBy, scoreMultiplier);
                if (existingId == null) {
                    toInsert.add(writeRow);
                    inserted++;
                } else {
                    toUpdate.add(writeRow);
                    updated++;
                }
            }

            long tPersist = System.nanoTime();
            List<TeacherAssessmentRecordWriteRow> duplicateRows = new ArrayList<>();
            recordRepository.batchInsertRecords(toInsert, duplicateRows);
            if (!duplicateRows.isEmpty()) {
                Map<String, Integer> dupExisting = loadExistingRecordIdsByBusinessKey(districtId, academicYearId);
                List<TeacherAssessmentRecordWriteRow> dupUpdates = new ArrayList<>();
                for (TeacherAssessmentRecordWriteRow dup : duplicateRows) {
                    String key = businessKeyFromParts(
                            dup.teacherIdExternal(), dup.campusCode(), dup.subjects(), dup.grade());
                    Integer id = dupExisting.get(key);
                    if (id != null) {
                        dupUpdates.add(new TeacherAssessmentRecordWriteRow(
                                id,
                                dup.teacherAssessmentUploadId(),
                                dup.districtId(),
                                dup.academicYearId(),
                                dup.evaluationId(),
                                dup.teacherIdExternal(),
                                dup.teacherFirstName(),
                                dup.teacherLastName(),
                                dup.subjects(),
                                dup.grade(),
                                dup.evaluationDate(),
                                dup.appraiserFirstName(),
                                dup.appraiserLastName(),
                                dup.appraiserTitle(),
                                dup.campusCode(),
                                dup.walkthrough1Score(),
                                dup.walkthrough2Score(),
                                dup.walkthrough3Score(),
                                dup.observation1Score(),
                                dup.observation2Score(),
                                dup.summativeScore(),
                                dup.averageScore(),
                                dup.createdBy(),
                                dup.updatedBy()));
                    }
                }
                recordRepository.batchUpdateRecords(dupUpdates);
            }
            recordRepository.batchUpdateRecords(toUpdate);
            long persistMs = elapsedMs(tPersist);

            upload.setStatus(STATUS_COMPLETED);
            upload.setRecordCount(rows.size());
            upload.setSkippedCount(totalSkipped);
            upload.setInsertedCount(inserted);
            upload.setUpdatedCount(updated);
            upload.setErrorMessage(encodeSkippedPayload(totalSkipped, skipDetailEvents));
            uploadRepository.save(upload);

            log.info(
                    "Teacher assessment upload id={} rows={} inserted={} updated={} skipped={} timingMs parse={} dedupe={} existing={} persist={} total={}",
                    uploadId,
                    rows.size(),
                    inserted,
                    updated,
                    totalSkipped,
                    parseMs,
                    dedupeMs,
                    existingMs,
                    persistMs,
                    parseMs + dedupeMs + existingMs + persistMs);

            return toResponse(upload);
        } catch (RuntimeException e) {
            log.error("Teacher assessment upload failed: id={}", uploadId, e);
            upload.setStatus(STATUS_FAILED);
            upload.setSkippedCount(0);
            upload.setErrorMessage(e.getMessage());
            uploadRepository.save(upload);
            throw new RuntimeException("Upload failed: " + e.getMessage(), e);
        }
    }

    /**
     * One query for all existing rows in district/year scope, keyed by normalized business natural key.
     */
    private Map<String, Integer> loadExistingRecordIdsByBusinessKey(Integer districtId, Integer academicYearId) {
        List<Object[]> rows = academicYearId != null
                ? recordRepository.findRecordKeysByDistrictIdAndAcademicYearId(districtId, academicYearId)
                : recordRepository.findRecordKeysByDistrictIdAndNullAcademicYear(districtId);
        Map<String, Integer> out = new HashMap<>();
        for (Object[] row : rows) {
            Integer recordId = ((Number) row[0]).intValue();
            String key = businessKeyFromParts(
                    row[1] != null ? row[1].toString() : "",
                    row[2] != null ? row[2].toString() : "",
                    row[3] != null ? row[3].toString() : "",
                    row[4] != null ? row[4].toString() : "");
            out.merge(key, recordId, (a, b) -> a >= b ? a : b);
        }
        return out;
    }

    private static TeacherAssessmentRecordWriteRow toWriteRow(
            TeacherAssessmentSheetRowDto row,
            String teacherIdExternal,
            Integer existingId,
            int uploadId,
            Integer districtId,
            Integer academicYearId,
            String uploadedBy,
            BigDecimal scoreMultiplier) {
        BigDecimal wt1 = scaleScore(row.getWalkthrough1Score(), scoreMultiplier);
        BigDecimal wt2 = scaleScore(row.getWalkthrough2Score(), scoreMultiplier);
        BigDecimal wt3 = scaleScore(row.getWalkthrough3Score(), scoreMultiplier);
        BigDecimal obs1 = scaleScore(row.getObservation1Score(), scoreMultiplier);
        BigDecimal obs2 = scaleScore(row.getObservation2Score(), scoreMultiplier);
        BigDecimal summative = scaleScore(row.getSummativeScore(), scoreMultiplier);
        return new TeacherAssessmentRecordWriteRow(
                existingId,
                uploadId,
                districtId,
                academicYearId,
                trimMax(row.getEvaluationId(), 50),
                teacherIdExternal,
                trimMax(row.getTeacherFirstName(), 100),
                trimMax(row.getTeacherLastName(), 100),
                trimMax(row.getSubjects(), 100),
                trimMax(row.getGrade(), 50),
                row.getEvaluationDate(),
                trimMax(row.getAppraiserFirstName(), 100),
                trimMax(row.getAppraiserLastName(), 100),
                trimMax(row.getAppraiserTitle(), 100),
                trimMax(row.getCampusCode(), 50),
                wt1,
                wt2,
                wt3,
                obs1,
                obs2,
                summative,
                scoreAverage(wt1, wt2, wt3, obs1, obs2, summative),
                uploadedBy,
                uploadedBy);
    }

    private static BigDecimal scaleScore(BigDecimal score, BigDecimal multiplier) {
        if (score == null) {
            return null;
        }
        return score.multiply(multiplier).setScale(2, RoundingMode.HALF_UP);
    }

    private static long elapsedMs(long startNano) {
        return (System.nanoTime() - startNano) / 1_000_000L;
    }

    /**
     * Mean of non-null scaled scores among Walkthrough 1–3, Observation 1–2, and Summative. Null if all six are null.
     */
    private static BigDecimal scoreAverage(BigDecimal... scores) {
        BigDecimal sum = BigDecimal.ZERO;
        int n = 0;
        for (BigDecimal s : scores) {
            if (s != null) {
                sum = sum.add(s);
                n++;
            }
        }
        if (n == 0) {
            return null;
        }
        return sum.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);
    }

    /**
     * JSON for {@link TeacherAssessmentUpload#setErrorMessage}: skippedCount + skipped[] (validation + superseded-by-later-row).
     * Null when nothing was skipped.
     */
    private static String encodeSkippedPayload(int skippedCount, List<Map<String, String>> skippedEvents) {
        if (skippedCount <= 0) {
            return null;
        }
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("skippedCount", skippedCount);
            if (skippedEvents != null && !skippedEvents.isEmpty()) {
                boolean truncated = skippedEvents.size() > MAX_SKIPPED_DETAILS;
                if (truncated) {
                    body.put("skippedDetailsTruncated", true);
                    body.put("skipped", skippedEvents.subList(0, MAX_SKIPPED_DETAILS));
                } else {
                    body.put("skipped", skippedEvents);
                }
            } else {
                body.put("skipped", Collections.emptyList());
            }
            return JSON.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            log.warn("Failed to encode skipped payload", e);
            return "{\"skippedCount\":" + skippedCount + ",\"skipped\":[]}";
        }
    }

    private static Map<String, String> skipEvent(
            String code, int sheetRow, String evaluationId, String reason) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("sheetRow", String.valueOf(sheetRow));
        m.put("evaluationId", evaluationId == null ? "" : evaluationId);
        m.put("reason", reason);
        return m;
    }

    /**
     * Earlier sheet row dropped because the same business key appeared again later in the file (last row wins).
     * Includes teacherId (resolved sheet id), subject, grade, campus from the superseded row.
     */
    private static Map<String, String> supersededEvent(
            int supersededSheetRow, TeacherAssessmentSheetRowDto supersededRow) {
        String teacherId = resolveTeacherIdExternal(supersededRow);
        String evalId = trimMax(supersededRow.getEvaluationId(), 50);
        Map<String, String> m = new LinkedHashMap<>();
        m.put("code", "superseded_by_later_row");
        m.put("sheetRow", String.valueOf(supersededSheetRow));
        m.put("evaluationId", evalId != null ? evalId : "");
        m.put("teacherId", teacherId != null ? teacherId : "");
        m.put("subject", supersededRow.getSubjects() != null ? supersededRow.getSubjects().trim() : "");
        m.put("grade", supersededRow.getGrade() != null ? supersededRow.getGrade().trim() : "");
        m.put("campus", supersededRow.getCampusCode() != null ? supersededRow.getCampusCode().trim() : "");
        m.put(
                "reason",
                "Earlier row replaced: same Teacher Id + Campus + Subject + Grade repeated; last occurrence in file is kept.");
        return m;
    }

    private static TeacherAssessmentUploadResponse failedResponse(String message) {
        TeacherAssessmentUploadResponse r = new TeacherAssessmentUploadResponse();
        r.setStatus(STATUS_FAILED);
        r.setErrorMessage(message);
        r.setRecordCount(0);
        r.setSkippedCount(0);
        r.setInsertedCount(0);
        r.setUpdatedCount(0);
        return r;
    }

    private static TeacherAssessmentUploadResponse toResponse(TeacherAssessmentUpload upload) {
        TeacherAssessmentUploadResponse r = new TeacherAssessmentUploadResponse();
        r.setTeacherAssessmentUploadId(upload.getTeacherAssessmentUploadId());
        r.setDistrictId(upload.getDistrictId());
        r.setAcademicYearId(upload.getAcademicYearId());
        if (upload.getScoreMultiplier() != null) {
            r.setScoreMultiplier(upload.getScoreMultiplier().stripTrailingZeros().toPlainString());
        }
        r.setFileName(upload.getFileName());
        r.setUploadedAt(upload.getUploadedAt());
        r.setUploadedBy(upload.getUploadedBy());
        r.setRecordCount(upload.getRecordCount());
        r.setSkippedCount(upload.getSkippedCount());
        r.setInsertedCount(upload.getInsertedCount());
        r.setUpdatedCount(upload.getUpdatedCount());
        r.setStatus(upload.getStatus());
        r.setErrorMessage(upload.getErrorMessage());
        return r;
    }
}
