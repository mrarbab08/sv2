package com.simplify.service.ccmr;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simplify.dto.ccmr.CCMRSheetRowDto;
import com.simplify.dto.ccmr.CCMRSheetUploadRequest;
import com.simplify.dto.ccmr.CCMRSheetUploadResponse;
import com.simplify.entity.CCMRSheetUpload;
import com.simplify.entity.DistrictAcademy;
import com.simplify.repository.*;
import com.simplify.service.ccmr.CCMRWorkbookParser.ParsedCcmrRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

@Service
public class CCMRSheetUploadService {

    private static final Logger log = LoggerFactory.getLogger(CCMRSheetUploadService.class);

    private static final int LOCAL_ID_QUERY_CHUNK = 1_500;
    private static final int MAX_SKIPPED_DETAILS = 500;
    private static final int MAX_LEN_UPLOAD_BY = 50;
    private static final int MAX_LEN_CALENDAR_MONTH = 50;
    /** Fallback when dbo.Grades row for code '9' is missing (seed SortOrder for grade 9). */
    private static final int DEFAULT_MIN_GRADE_SORT_ORDER = 10;

    private static final String STATUS_PROCESSING = "Processing";
    private static final String STATUS_COMPLETED = "Completed";
    private static final String STATUS_FAILED = "Failed";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final CCMRSheetUploadRepository uploadRepository;
    private final CCMRRecordRepository recordRepository;
    private final CCMRWorkbookParser parser;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictAcademyRepository districtAcademyRepository;
    private final StudentRepository studentRepository;
    private final GradeRepository gradeRepository;

    public CCMRSheetUploadService(
            CCMRSheetUploadRepository uploadRepository,
            CCMRRecordRepository recordRepository,
            CCMRWorkbookParser parser,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            DistrictAcademyRepository districtAcademyRepository,
            StudentRepository studentRepository,
            GradeRepository gradeRepository) {
        this.uploadRepository = uploadRepository;
        this.recordRepository = recordRepository;
        this.parser = parser;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtAcademyRepository = districtAcademyRepository;
        this.studentRepository = studentRepository;
        this.gradeRepository = gradeRepository;
    }

    /**
     * Deletes CCMR sheet upload and its CCMRRecords only. Does not touch Students or other uploads.
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteUploadAndAssociatedData(Integer ccmrSheetUploadId) {
        if (uploadRepository.findById(ccmrSheetUploadId).isEmpty()) {
            throw new IllegalArgumentException("CCMR sheet upload not found: " + ccmrSheetUploadId);
        }
        recordRepository.deleteByCcmrSheetUploadId(ccmrSheetUploadId);
        uploadRepository.deleteById(ccmrSheetUploadId);
    }

    public Optional<String> validateRequest(CCMRSheetUploadRequest request) {
        if (request.getDistrictId() == null || districtRepository.findById(request.getDistrictId()).isEmpty()) {
            return Optional.of("District not found: " + request.getDistrictId());
        }
        if (request.getAcademicYearId() == null || academicYearRepository.findById(request.getAcademicYearId()).isEmpty()) {
            return Optional.of("Academic year not found: " + request.getAcademicYearId());
        }
        return Optional.empty();
    }

    @Transactional(rollbackFor = Exception.class)
    public CCMRSheetUploadResponse upload(MultipartFile file, CCMRSheetUploadRequest request) throws IOException {
        Optional<String> validationError = validateRequest(request);
        if (validationError.isPresent()) {
            return failedResponse(validationError.get());
        }

        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload";
        long tParse = System.nanoTime();
        List<ParsedCcmrRow> parsedRows = parser.parseWorkbook(file.getInputStream());
        long parseMs = elapsedMs(tParse);
        if (parsedRows.isEmpty()) {
            return failedResponse(
                    "No valid data rows found. Each month tab needs a Local ID column and at least one data row.");
        }

        Integer districtId = request.getDistrictId();
        Integer academicYearId = request.getAcademicYearId();
        String uploadedBy = trimMax(request.getUploadedBy(), MAX_LEN_UPLOAD_BY);
        int minGradeSortOrder = resolveMinGradeSortOrder();

        CCMRSheetUpload upload = new CCMRSheetUpload();
        upload.setDistrictId(districtId);
        upload.setAcademicYearId(academicYearId);
        upload.setFileName(fileName);
        upload.setUploadedBy(uploadedBy);
        upload.setStatus(STATUS_PROCESSING);
        upload = uploadRepository.save(upload);
        int uploadId = upload.getCcmrSheetUploadId();

        try {
            Map<String, String> academyCodeByKey = loadAcademyCodeByKey(districtId);

            long tDedupe = System.nanoTime();
            LinkedHashMap<String, ParsedCcmrRow> lastRowByKey = new LinkedHashMap<>();
            Map<String, Integer> sheetRowByKey = new HashMap<>();
            int validationSkipped = 0;
            int supersededByLaterRow = 0;
            List<Map<String, String>> skipEvents = new ArrayList<>();

            for (ParsedCcmrRow parsed : parsedRows) {
                CCMRSheetRowDto row = parsed.row();
                int sheetRow = parsed.sheetRow();
                String calendarMonth = trimMax(parsed.calendarMonth(), MAX_LEN_CALENDAR_MONTH);
                String localId = row.getLocalId() != null ? row.getLocalId().trim() : "";

                if (localId.isEmpty()) {
                    validationSkipped++;
                    skipEvents.add(skipEvent("blank_local_id", sheetRow, calendarMonth, "", "Local ID is missing or blank."));
                    continue;
                }

                String academyRaw = row.getAcademyCode() != null ? row.getAcademyCode().trim() : "";
                if (!academyRaw.isEmpty() && !academyCodeByKey.containsKey(academyRaw.toUpperCase(Locale.ROOT))) {
                    validationSkipped++;
                    skipEvents.add(skipEvent(
                            "invalid_academy",
                            sheetRow,
                            calendarMonth,
                            localId,
                            "Academy code not configured for district: " + academyRaw));
                    continue;
                }

                String businessKey = businessKey(localId, calendarMonth);
                if (lastRowByKey.containsKey(businessKey)) {
                    supersededByLaterRow++;
                    ParsedCcmrRow superseded = lastRowByKey.get(businessKey);
                    skipEvents.add(supersededEvent(superseded, sheetRowByKey.get(businessKey)));
                }
                lastRowByKey.put(businessKey, new ParsedCcmrRow(calendarMonth, sheetRow, row));
                sheetRowByKey.put(businessKey, sheetRow);
            }
            long dedupeMs = elapsedMs(tDedupe);

            List<String> distinctLocalIds = lastRowByKey.values().stream()
                    .map(p -> p.row().getLocalId().trim())
                    .distinct()
                    .toList();

            long tStudents = System.nanoTime();
            Map<String, Integer> maxGradeSortByLocalId = loadMaxGradeSortByLocalId(districtId, distinctLocalIds);
            long studentsMs = elapsedMs(tStudents);

            long tExisting = System.nanoTime();
            Map<String, Integer> existingRecordIdByKey = loadExistingRecordIdsByBusinessKey(districtId, academicYearId);
            long existingMs = elapsedMs(tExisting);

            List<CCMRRecordWriteRow> toInsert = new ArrayList<>();
            List<CCMRRecordWriteRow> toUpdate = new ArrayList<>();
            int inserted = 0;
            int updated = 0;
            int studentSkipped = 0;

            for (Map.Entry<String, ParsedCcmrRow> e : lastRowByKey.entrySet()) {
                String key = e.getKey();
                ParsedCcmrRow parsed = e.getValue();
                CCMRSheetRowDto row = parsed.row();
                String localId = row.getLocalId().trim();
                Integer maxSort = maxGradeSortByLocalId.get(norm(localId));

                if (maxSort == null) {
                    studentSkipped++;
                    skipEvents.add(skipEvent(
                            "student_not_found",
                            parsed.sheetRow(),
                            parsed.calendarMonth(),
                            localId,
                            "Local ID not found in dbo.Students for district " + districtId));
                    continue;
                }
                if (maxSort < minGradeSortOrder) {
                    studentSkipped++;
                    skipEvents.add(skipEvent(
                            "grade_below_9",
                            parsed.sheetRow(),
                            parsed.calendarMonth(),
                            localId,
                            "Student grade is below 9 (Grades.SortOrder=" + maxSort + ", required>=" + minGradeSortOrder + ")"));
                    continue;
                }

                String calendarMonth = trimMax(parsed.calendarMonth(), MAX_LEN_CALENDAR_MONTH);
                String localIdStored = trimMax(localId, 50);
                String academyStored = resolveStoredAcademyCode(row.getAcademyCode(), academyCodeByKey);

                Integer existingId = existingRecordIdByKey.get(key);
                CCMRRecordWriteRow writeRow = new CCMRRecordWriteRow(
                        existingId,
                        uploadId,
                        districtId,
                        academicYearId,
                        calendarMonth,
                        localIdStored,
                        trimMax(row.getFirstName(), 100),
                        trimMax(row.getLastName(), 100),
                        row.getDateEntered(),
                        academyStored,
                        row.getCredits(),
                        row.getCcmrMet(),
                        trimMax(row.getPlanA(), 200),
                        trimMax(row.getPlanB(), 200),
                        uploadedBy,
                        uploadedBy);

                if (existingId == null) {
                    toInsert.add(writeRow);
                    inserted++;
                } else {
                    toUpdate.add(writeRow);
                    updated++;
                }
            }

            int totalSkipped = validationSkipped + supersededByLaterRow + studentSkipped;
            int totalSheetRows = parsedRows.size();

            if (toInsert.isEmpty() && toUpdate.isEmpty()) {
                String reason = distinctLocalIds.isEmpty()
                        ? "No records saved: no usable rows remained after reading the workbook."
                        : String.format(
                                "No records saved: none of the %d distinct Local ID(s) matched dbo.Students with grade 9+ "
                                        + "or all rows failed academy validation.",
                                distinctLocalIds.size());
                return failPersistedUpload(upload, reason, totalSkipped, totalSheetRows, skipEvents, inserted);
            }

            long tPersist = System.nanoTime();
            List<CCMRRecordWriteRow> duplicateRows = new ArrayList<>();
            recordRepository.batchInsertRecords(toInsert, duplicateRows);
            if (!duplicateRows.isEmpty()) {
                Map<String, Integer> dupExisting = loadExistingRecordIdsByBusinessKey(districtId, academicYearId);
                List<CCMRRecordWriteRow> dupUpdates = new ArrayList<>();
                for (CCMRRecordWriteRow dup : duplicateRows) {
                    String dupKey = businessKey(dup.localId(), dup.calendarMonth());
                    Integer id = dupExisting.get(dupKey);
                    if (id != null) {
                        dupUpdates.add(new CCMRRecordWriteRow(
                                id,
                                dup.ccmrSheetUploadId(),
                                dup.districtId(),
                                dup.academicYearId(),
                                dup.calendarMonth(),
                                dup.localId(),
                                dup.firstName(),
                                dup.lastName(),
                                dup.dateEntered(),
                                dup.academyCode(),
                                dup.credits(),
                                dup.ccmrMet(),
                                dup.planA(),
                                dup.planB(),
                                dup.createdBy(),
                                dup.updatedBy()));
                    }
                }
                recordRepository.batchUpdateRecords(dupUpdates);
            }
            recordRepository.batchUpdateRecords(toUpdate);
            long persistMs = elapsedMs(tPersist);

            upload.setStatus(STATUS_COMPLETED);
            upload.setRecordCount(totalSheetRows);
            upload.setSkippedCount(totalSkipped);
            upload.setInsertedCount(inserted);
            upload.setUpdatedCount(updated);
            upload.setErrorMessage(encodeSkippedPayload(totalSkipped, skipEvents));
            uploadRepository.save(upload);

            log.info(
                    "CCMR upload id={} rows={} inserted={} updated={} skipped={} timingMs parse={} dedupe={} students={} existing={} persist={} total={}",
                    uploadId,
                    totalSheetRows,
                    inserted,
                    updated,
                    totalSkipped,
                    parseMs,
                    dedupeMs,
                    studentsMs,
                    existingMs,
                    persistMs,
                    parseMs + dedupeMs + studentsMs + existingMs + persistMs);

            return toResponse(upload);
        } catch (RuntimeException e) {
            log.error("CCMR upload failed: id={}", uploadId, e);
            upload.setStatus(STATUS_FAILED);
            upload.setErrorMessage(e.getMessage());
            uploadRepository.save(upload);
            throw new RuntimeException("Upload failed: " + e.getMessage(), e);
        }
    }

    private int resolveMinGradeSortOrder() {
        return gradeRepository.findByGradeCode("9")
                .map(g -> g.getSortOrder())
                .orElse(DEFAULT_MIN_GRADE_SORT_ORDER);
    }

    private Map<String, Integer> loadMaxGradeSortByLocalId(Integer districtId, List<String> localIds) {
        Map<String, Integer> out = new HashMap<>();
        if (localIds.isEmpty()) {
            return out;
        }
        for (int i = 0; i < localIds.size(); i += LOCAL_ID_QUERY_CHUNK) {
            List<String> chunk = localIds.subList(i, Math.min(i + LOCAL_ID_QUERY_CHUNK, localIds.size()));
            for (Object[] row : studentRepository.findMaxGradeSortOrderByDistrictAndLocalIdIn(districtId, chunk)) {
                String lid = row[0] != null ? row[0].toString().trim() : "";
                if (lid.isEmpty()) {
                    continue;
                }
                int maxSort = row[1] != null ? ((Number) row[1]).intValue() : 0;
                out.merge(norm(lid), maxSort, (a, b) -> Math.max(a, b));
            }
        }
        return out;
    }

    private Map<String, Integer> loadExistingRecordIdsByBusinessKey(Integer districtId, Integer academicYearId) {
        Map<String, Integer> out = new HashMap<>();
        for (Object[] row : recordRepository.findRecordKeysByDistrictIdAndAcademicYearId(districtId, academicYearId)) {
            Integer recordId = ((Number) row[0]).intValue();
            String localId = row[1] != null ? row[1].toString() : "";
            String calendarMonth = row[2] != null ? row[2].toString() : "";
            out.merge(businessKey(localId, calendarMonth), recordId, (a, b) -> Math.max(a, b));
        }
        return out;
    }

    private Map<String, String> loadAcademyCodeByKey(Integer districtId) {
        Map<String, String> map = new HashMap<>();
        for (DistrictAcademy a : districtAcademyRepository.findByDistrictIdAndIsActiveTrueOrderBySortOrderAscAcademyCodeAsc(districtId)) {
            String code = a.getAcademyCode();
            if (code != null && !code.isBlank()) {
                map.putIfAbsent(code.trim().toUpperCase(Locale.ROOT), code.trim());
            }
        }
        return map;
    }

    private static String resolveStoredAcademyCode(String raw, Map<String, String> academyCodeByKey) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return academyCodeByKey.get(raw.trim().toUpperCase(Locale.ROOT));
    }

    private static String businessKey(String localId, String calendarMonth) {
        return norm(localId) + "|" + norm(calendarMonth);
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
    }

    private static String trimMax(String s, int max) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    private static long elapsedMs(long startNano) {
        return (System.nanoTime() - startNano) / 1_000_000L;
    }

    private static CCMRSheetUploadResponse failedResponse(String message) {
        CCMRSheetUploadResponse r = new CCMRSheetUploadResponse();
        r.setStatus(STATUS_FAILED);
        r.setErrorMessage(message);
        r.setRecordCount(0);
        r.setSkippedCount(0);
        r.setInsertedCount(0);
        r.setUpdatedCount(0);
        return r;
    }

    private CCMRSheetUploadResponse failPersistedUpload(
            CCMRSheetUpload upload,
            String reason,
            int skipped,
            int totalSheetRows,
            List<Map<String, String>> skipEvents,
            int inserted) {
        upload.setStatus(STATUS_FAILED);
        upload.setRecordCount(totalSheetRows);
        upload.setSkippedCount(skipped);
        upload.setInsertedCount(inserted);
        upload.setUpdatedCount(0);
        upload.setErrorMessage(encodeSkippedPayload(skipped, skipEvents, reason));
        uploadRepository.save(upload);
        return toResponse(upload);
    }

    private static String encodeSkippedPayload(int skippedCount, List<Map<String, String>> skippedEvents) {
        return encodeSkippedPayload(skippedCount, skippedEvents, null);
    }

    private static String encodeSkippedPayload(int skippedCount, List<Map<String, String>> skippedEvents, String reason) {
        if (skippedCount <= 0 && (reason == null || reason.isBlank())) {
            return null;
        }
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            if (reason != null && !reason.isBlank()) {
                body.put("reason", reason);
            }
            body.put("skippedCount", skippedCount);
            if (skippedEvents != null && !skippedEvents.isEmpty()) {
                boolean truncated = skippedEvents.size() > MAX_SKIPPED_DETAILS;
                if (truncated) {
                    body.put("skippedDetailsTruncated", true);
                    body.put("skipped", skippedEvents.subList(0, MAX_SKIPPED_DETAILS));
                } else {
                    body.put("skipped", skippedEvents);
                }
            }
            return JSON.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            return reason != null ? reason : "Upload failed";
        }
    }

    private static Map<String, String> skipEvent(
            String code,
            int sheetRow,
            String calendarMonth,
            String localId,
            String message) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("sheetRow", String.valueOf(sheetRow));
        m.put("calendarMonth", calendarMonth != null ? calendarMonth : "");
        m.put("localId", localId != null ? localId : "");
        m.put("reason", message);
        return m;
    }

    private static Map<String, String> supersededEvent(ParsedCcmrRow superseded, int supersededSheetRow) {
        CCMRSheetRowDto row = superseded.row();
        return skipEvent(
                "superseded_by_later_row",
                supersededSheetRow,
                superseded.calendarMonth(),
                row.getLocalId(),
                "Earlier row replaced by a later row with the same Local ID and month tab.");
    }

    private static CCMRSheetUploadResponse toResponse(CCMRSheetUpload upload) {
        CCMRSheetUploadResponse r = new CCMRSheetUploadResponse();
        r.setCcmrSheetUploadId(upload.getCcmrSheetUploadId());
        r.setDistrictId(upload.getDistrictId());
        r.setAcademicYearId(upload.getAcademicYearId());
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
