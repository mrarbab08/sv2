package com.simplify.service.standards;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simplify.dto.standards.StudentStandardsSheetRowDto;
import com.simplify.dto.standards.StudentStandardsUploadRequest;
import com.simplify.dto.standards.StudentStandardsUploadResponse;
import com.simplify.entity.StudentStandardsUpload;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.StudentGrowthRecordRepository;
import com.simplify.repository.StudentStandardsColumnRepository;
import com.simplify.repository.StudentStandardsColumnWriteRow;
import com.simplify.repository.StudentStandardsRecordRepository;
import com.simplify.repository.StudentStandardsRecordWriteRow;
import com.simplify.repository.StudentStandardsUploadRepository;
import com.simplify.repository.StudentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;

@Service
public class StudentStandardsUploadService {

    private static final Logger log = LoggerFactory.getLogger(StudentStandardsUploadService.class);

    private static final int LOCAL_ID_QUERY_CHUNK = 1_500;
    private static final int MAX_MISSED_ENTRIES = 100;
    private static final int MAX_LEN_QUARTER_CODE = 20;
    private static final int MAX_LEN_UPLOAD_BY = 50;
    private static final int MAX_LEN_CAMPUS = 50;
    private static final int MAX_LEN_TEACHER = 50;
    private static final char KEY_SEP = '\u001F';

    private static final String STATUS_PROCESSING = "Processing";
    private static final String STATUS_COMPLETED = "Completed";
    private static final String STATUS_FAILED = "Failed";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final StudentStandardsUploadRepository uploadRepository;
    private final StudentStandardsRecordRepository recordRepository;
    private final StudentStandardsColumnRepository columnRepository;
    private final StudentStandardsSheetParser parser;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final StudentRepository studentRepository;
    private final StudentGrowthRecordRepository growthRecordRepository;

    public StudentStandardsUploadService(
            StudentStandardsUploadRepository uploadRepository,
            StudentStandardsRecordRepository recordRepository,
            StudentStandardsColumnRepository columnRepository,
            StudentStandardsSheetParser parser,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            DistrictQuarterRepository districtQuarterRepository,
            StudentRepository studentRepository,
            StudentGrowthRecordRepository growthRecordRepository) {
        this.uploadRepository = uploadRepository;
        this.recordRepository = recordRepository;
        this.columnRepository = columnRepository;
        this.parser = parser;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtQuarterRepository = districtQuarterRepository;
        this.studentRepository = studentRepository;
        this.growthRecordRepository = growthRecordRepository;
    }

    /**
     * Deletes student standards upload, columns, and records only. Does not delete Students or Teachers.
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteUploadAndAssociatedData(Integer studentStandardsUploadId) {
        if (uploadRepository.findById(studentStandardsUploadId).isEmpty()) {
            throw new IllegalArgumentException("Student standards upload not found: " + studentStandardsUploadId);
        }
        // Columns have no ON DELETE CASCADE — must remove before upload row.
        columnRepository.deleteByStudentStandardsUploadId(studentStandardsUploadId);
        recordRepository.deleteByStudentStandardsUploadId(studentStandardsUploadId);
        uploadRepository.deleteById(studentStandardsUploadId);
    }

    public Optional<String> validateRequest(StudentStandardsUploadRequest request) {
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
        if (districtQuarterRepository.findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                request.getDistrictId(), request.getAcademicYearId(), qc).isEmpty()) {
            return Optional.of("District quarter not found for code: " + qc);
        }
        return Optional.empty();
    }

    @Transactional(rollbackFor = Exception.class)
    public StudentStandardsUploadResponse upload(MultipartFile file, StudentStandardsUploadRequest request) throws IOException {
        Optional<String> validationError = validateRequest(request);
        if (validationError.isPresent()) {
            return failedResponse(validationError.get());
        }

        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload";
        List<StudentStandardsSheetRowDto> rows = parser.parseAll(file.getInputStream(), fileName);
        if (rows.isEmpty()) {
            return failedResponse(
                    "No valid data rows found. Header must include Local ID, Grade Code, Subject Code, and at least one standard column.");
        }

        String quarterCode = resolveQuarterCode(request);
        Integer districtId = request.getDistrictId();
        Integer academicYearId = request.getAcademicYearId();
        String uploadedBy = trimMax(request.getUploadedBy(), MAX_LEN_UPLOAD_BY);

        StudentStandardsUpload upload = new StudentStandardsUpload();
        upload.setDistrictId(districtId);
        upload.setAcademicYearId(academicYearId);
        upload.setQuarterCode(quarterCode);
        upload.setFileName(fileName);
        upload.setUploadedBy(uploadedBy);
        upload.setStatus(STATUS_PROCESSING);
        upload = uploadRepository.save(upload);
        int uploadId = upload.getStudentStandardsUploadId();

        try {
            List<Map<String, String>> skippedRows = new ArrayList<>();
            int skippedTruncated = 0;
            LinkedHashMap<String, StudentStandardsSheetRowDto> firstRowByKey = new LinkedHashMap<>();
            int skipped = 0;
            for (StudentStandardsSheetRowDto row : rows) {
                String rowKey = sheetRowKey(row);
                if (rowKey == null) {
                    skipped++;
                    skippedTruncated = addSkipped(skippedRows, skippedTruncated, skippedEntry("", "", "", "missing LocalId, GradeCode, or SubjectCode"));
                    continue;
                }
                if (firstRowByKey.containsKey(rowKey)) {
                    skipped++;
                    skippedTruncated = addSkipped(skippedRows, skippedTruncated, skippedEntry(
                            row.getLocalId(), row.getGradeCode(), row.getSubjectCode(), "duplicate sheet row"));
                    continue;
                }
                firstRowByKey.put(rowKey, row);
            }

            List<StudentStandardsColumnWriteRow> columnRows = buildColumnCatalog(
                    uploadId, districtId, academicYearId, quarterCode, firstRowByKey.values());
            upsertColumnCatalog(uploadId, districtId, academicYearId, quarterCode, columnRows);

            List<String> distinctLocalIds = firstRowByKey.values().stream()
                    .map(row -> row.getLocalId())
                    .distinct()
                    .toList();

            Map<String, StudentContext> studentContextByLocalId = loadStudentContextByLocalId(districtId, distinctLocalIds);
            Map<String, String> teacherExternalByRosterKey = loadTeacherExternalByRosterKey(
                    districtId, academicYearId, quarterCode, distinctLocalIds);

            LinkedHashMap<String, StudentStandardsSheetRowDto> matchedRows = new LinkedHashMap<>();
            for (StudentStandardsSheetRowDto row : firstRowByKey.values()) {
                if (studentContextByLocalId.containsKey(row.getLocalId())) {
                    matchedRows.put(sheetRowKey(row), row);
                } else {
                    skipped++;
                    skippedTruncated = addSkipped(skippedRows, skippedTruncated, skippedEntry(
                            row.getLocalId(), row.getGradeCode(), row.getSubjectCode(),
                            "LocalId not found in dbo.Students for district"));
                }
            }

            List<String> matchedLocalIds = matchedRows.values().stream()
                    .map(row -> row.getLocalId())
                    .distinct()
                    .toList();

            Map<String, Integer> existingRecordIdByKey =
                    loadExistingRecordIdsByDistrictYearQuarterAndLocalIds(
                            districtId, academicYearId, quarterCode, matchedLocalIds);

            List<StudentStandardsRecordWriteRow> toInsert = new ArrayList<>();
            List<StudentStandardsRecordWriteRow> toUpdate = new ArrayList<>();
            int insertedCount = 0;
            int updatedCount = 0;

            for (StudentStandardsSheetRowDto row : matchedRows.values()) {
                StudentContext ctx = studentContextByLocalId.get(row.getLocalId());
                String teacherExternal = teacherExternalByRosterKey.get(rosterKey(
                        row.getLocalId(), row.getGradeCode(), row.getSubjectCode(), ctx.campusCode()));
                String recordKey = recordKey(row.getLocalId(), row.getGradeCode(), row.getSubjectCode());
                Integer existingId = existingRecordIdByKey.get(recordKey);
                StudentStandardsRecordWriteRow writeRow = buildWriteRow(
                        existingId,
                        uploadId,
                        districtId,
                        academicYearId,
                        quarterCode,
                        ctx,
                        row,
                        teacherExternal,
                        uploadedBy);
                if (existingId == null) {
                    toInsert.add(writeRow);
                    insertedCount++;
                } else {
                    toUpdate.add(writeRow);
                    updatedCount++;
                }
            }

            int totalSheetRows = rows.size();
            if (toInsert.isEmpty() && toUpdate.isEmpty()) {
                String reason = matchedRows.isEmpty() && !distinctLocalIds.isEmpty()
                        ? String.format(
                                "No records saved: none of the %d distinct Local ID(s) in the file matched a student in district %d. "
                                        + "Each value must match dbo.Students.LocalId for a campus in that district.",
                                distinctLocalIds.size(), districtId)
                        : "No records saved: no usable sheet rows remained after validation.";
                return failPersistedUpload(upload, reason, skipped, totalSheetRows, skippedRows, skippedTruncated, 0, 0);
            }

            List<StudentStandardsRecordWriteRow> duplicateRows = new ArrayList<>();
            recordRepository.batchInsertRecords(toInsert, duplicateRows);
            if (!duplicateRows.isEmpty()) {
                List<String> dupLocalIds = duplicateRows.stream().map(row -> row.localId()).distinct().toList();
                Map<String, Integer> dupExisting = loadExistingRecordIdsByDistrictYearQuarterAndLocalIds(
                        districtId, academicYearId, quarterCode, dupLocalIds);
                List<StudentStandardsRecordWriteRow> dupUpdates = new ArrayList<>();
                for (StudentStandardsRecordWriteRow dup : duplicateRows) {
                    String key = recordKey(dup.localId(), dup.gradeCode(), dup.subjectCode());
                    Integer id = dupExisting.get(key);
                    if (id != null) {
                        dupUpdates.add(new StudentStandardsRecordWriteRow(
                                id,
                                dup.studentStandardsUploadId(),
                                dup.districtId(),
                                dup.academicYearId(),
                                dup.quarterCode(),
                                dup.campusCode(),
                                dup.studentId(),
                                dup.localId(),
                                dup.gradeCode(),
                                dup.subjectCode(),
                                dup.teacherIdExternal(),
                                dup.standardsJson(),
                                dup.createdBy(),
                                dup.updatedBy()));
                    }
                }
                recordRepository.batchUpdateRecords(dupUpdates);
            }
            recordRepository.batchUpdateRecords(toUpdate);

            upload.setStatus(STATUS_COMPLETED);
            upload.setRecordCount(totalSheetRows);
            upload.setSkippedCount(skipped);
            upload.setInsertedCount(insertedCount);
            upload.setUpdatedCount(updatedCount);
            upload.setErrorMessage(skippedRows.isEmpty() ? null : encodeSkippedPayload(null, skippedRows, skippedTruncated));
            uploadRepository.save(upload);

            log.info(
                    "Student standards upload id={} sheetRows={} studentInserted={} studentUpdated={} columns={} skipped={}",
                    uploadId, totalSheetRows, insertedCount, updatedCount, columnRows.size(), skipped);

            return toResponse(upload);
        } catch (RuntimeException e) {
            log.error("Student standards upload failed: id={}", uploadId, e);
            upload.setStatus(STATUS_FAILED);
            upload.setErrorMessage(e.getMessage());
            uploadRepository.save(upload);
            throw new RuntimeException("Upload failed: " + e.getMessage(), e);
        }
    }

    private void upsertColumnCatalog(
            int uploadId,
            int districtId,
            int academicYearId,
            String quarterCode,
            List<StudentStandardsColumnWriteRow> columnRows) {
        Map<String, Integer> existingColumnIdByKey =
                loadExistingColumnIdsByDistrictYearQuarter(districtId, academicYearId, quarterCode);

        List<StudentStandardsColumnWriteRow> toInsert = new ArrayList<>();
        List<StudentStandardsColumnWriteRow> toUpdate = new ArrayList<>();
        for (StudentStandardsColumnWriteRow row : columnRows) {
            String key = scopeColumnKey(row.gradeCode(), row.subjectCode(), row.standardCode());
            Integer existingId = existingColumnIdByKey.get(key);
            if (existingId == null) {
                toInsert.add(row);
            } else {
                toUpdate.add(new StudentStandardsColumnWriteRow(
                        existingId,
                        uploadId,
                        row.districtId(),
                        row.academicYearId(),
                        row.quarterCode(),
                        row.gradeCode(),
                        row.subjectCode(),
                        row.standardCode(),
                        row.sortOrder(),
                        row.columnIndex()));
            }
        }

        List<StudentStandardsColumnWriteRow> duplicateRows = new ArrayList<>();
        columnRepository.batchInsertColumns(toInsert, duplicateRows);
        if (!duplicateRows.isEmpty()) {
            Map<String, Integer> refreshed = loadExistingColumnIdsByDistrictYearQuarter(
                    districtId, academicYearId, quarterCode);
            List<StudentStandardsColumnWriteRow> dupUpdates = new ArrayList<>();
            for (StudentStandardsColumnWriteRow dup : duplicateRows) {
                String key = scopeColumnKey(dup.gradeCode(), dup.subjectCode(), dup.standardCode());
                Integer id = refreshed.get(key);
                if (id != null) {
                    dupUpdates.add(new StudentStandardsColumnWriteRow(
                            id,
                            dup.studentStandardsUploadId(),
                            dup.districtId(),
                            dup.academicYearId(),
                            dup.quarterCode(),
                            dup.gradeCode(),
                            dup.subjectCode(),
                            dup.standardCode(),
                            dup.sortOrder(),
                            dup.columnIndex()));
                }
            }
            columnRepository.batchUpdateColumns(dupUpdates);
        }
        columnRepository.batchUpdateColumns(toUpdate);
    }

    private Map<String, Integer> loadExistingColumnIdsByDistrictYearQuarter(
            Integer districtId,
            Integer academicYearId,
            String quarterCode) {
        Map<String, Integer> out = new HashMap<>();
        for (Object[] row : columnRepository.findColumnKeysByDistrictYearQuarter(
                districtId, academicYearId, quarterCode)) {
            Integer columnId = ((Number) row[0]).intValue();
            String gradeCode = row[1] != null ? row[1].toString().trim() : "";
            String subjectCode = row[2] != null ? row[2].toString().trim() : "";
            String standardCode = row[3] != null ? row[3].toString().trim() : "";
            if (gradeCode.isEmpty() || subjectCode.isEmpty() || standardCode.isEmpty()) {
                continue;
            }
            out.put(scopeColumnKey(gradeCode, subjectCode, standardCode), columnId);
        }
        return out;
    }

    private List<StudentStandardsColumnWriteRow> buildColumnCatalog(
            int uploadId,
            int districtId,
            int academicYearId,
            String quarterCode,
            Collection<StudentStandardsSheetRowDto> rows) {
        Map<String, ColumnDef> byKey = new LinkedHashMap<>();
        for (StudentStandardsSheetRowDto row : rows) {
            for (StudentStandardsSheetRowDto.StandardCell cell : row.getStandards()) {
                String key = scopeColumnKey(row.getGradeCode(), row.getSubjectCode(), cell.standardCode());
                byKey.merge(key, new ColumnDef(row.getGradeCode(), row.getSubjectCode(), cell.standardCode(), cell.sortOrder()),
                        (a, b) -> a.sortOrder() <= b.sortOrder() ? a : b);
            }
        }
        Map<String, List<ColumnDef>> byScope = new LinkedHashMap<>();
        for (ColumnDef def : byKey.values()) {
            String scopeKey = def.gradeCode() + KEY_SEP + def.subjectCode();
            byScope.computeIfAbsent(scopeKey, k -> new ArrayList<>()).add(def);
        }
        List<StudentStandardsColumnWriteRow> out = new ArrayList<>(byKey.size());
        for (List<ColumnDef> scopeColumns : byScope.values()) {
            scopeColumns.sort(Comparator.comparingInt(col -> col.sortOrder()));
            for (short i = 0; i < scopeColumns.size(); i++) {
                ColumnDef def = scopeColumns.get(i);
                out.add(new StudentStandardsColumnWriteRow(
                        null,
                        uploadId,
                        districtId,
                        academicYearId,
                        quarterCode,
                        def.gradeCode(),
                        def.subjectCode(),
                        def.standardCode(),
                        i,
                        null));
            }
        }
        return out;
    }

    private String resolveQuarterCode(StudentStandardsUploadRequest request) {
        String raw = request.getQuarterCode() != null ? request.getQuarterCode().trim() : "";
        String qc = raw.length() <= MAX_LEN_QUARTER_CODE ? raw : raw.substring(0, MAX_LEN_QUARTER_CODE);
        return districtQuarterRepository
                .findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                        request.getDistrictId(), request.getAcademicYearId(), qc)
                .map(dq -> dq.getQuarterCode())
                .orElse(qc);
    }

    private Map<String, Integer> loadExistingRecordIdsByDistrictYearQuarterAndLocalIds(
            Integer districtId,
            Integer academicYearId,
            String quarterCode,
            List<String> localIds) {
        Map<String, Integer> out = new HashMap<>();
        if (localIds.isEmpty()) {
            return out;
        }
        for (int i = 0; i < localIds.size(); i += LOCAL_ID_QUERY_CHUNK) {
            List<String> chunk = localIds.subList(i, Math.min(i + LOCAL_ID_QUERY_CHUNK, localIds.size()));
            for (Object[] row : recordRepository.findRecordKeysByDistrictYearQuarterAndLocalIdIn(
                    districtId, academicYearId, quarterCode, chunk)) {
                Integer recordId = ((Number) row[0]).intValue();
                String localId = row[1] != null ? row[1].toString().trim() : "";
                String gradeCode = row[2] != null ? row[2].toString().trim() : "";
                String subjectCode = row[3] != null ? row[3].toString().trim() : "";
                if (localId.isEmpty() || gradeCode.isEmpty() || subjectCode.isEmpty()) {
                    continue;
                }
                String key = recordKey(localId, gradeCode, subjectCode);
                out.merge(key, recordId, (a, b) -> a >= b ? a : b);
            }
        }
        return out;
    }

    private Map<String, StudentContext> loadStudentContextByLocalId(Integer districtId, List<String> localIds) {
        Map<String, StudentContext> out = new HashMap<>();
        if (localIds.isEmpty()) {
            return out;
        }
        for (int i = 0; i < localIds.size(); i += LOCAL_ID_QUERY_CHUNK) {
            List<String> chunk = localIds.subList(i, Math.min(i + LOCAL_ID_QUERY_CHUNK, localIds.size()));
            for (Object[] row : studentRepository.findStudentContextByDistrictAndLocalIdIn(districtId, chunk)) {
                Integer studentId = ((Number) row[0]).intValue();
                String lid = row[1] != null ? row[1].toString().trim() : "";
                String campusCode = row[2] != null ? trimMax(row[2].toString(), MAX_LEN_CAMPUS) : "";
                if (lid.isEmpty() || campusCode == null || campusCode.isBlank()) {
                    continue;
                }
                out.merge(lid, new StudentContext(studentId, lid, campusCode),
                        (a, b) -> a.studentId() <= b.studentId() ? a : b);
            }
        }
        return out;
    }

    private Map<String, String> loadTeacherExternalByRosterKey(
            Integer districtId,
            Integer academicYearId,
            String quarterCode,
            List<String> localIds) {
        Map<String, String> out = new HashMap<>();
        if (localIds.isEmpty()) {
            return out;
        }
        for (int i = 0; i < localIds.size(); i += LOCAL_ID_QUERY_CHUNK) {
            List<String> chunk = localIds.subList(i, Math.min(i + LOCAL_ID_QUERY_CHUNK, localIds.size()));
            for (Object[] row : growthRecordRepository.findTeacherRosterByDistrictYearQuarterAndLocalIdIn(
                    districtId, academicYearId, quarterCode, chunk)) {
                String localId = row[0] != null ? row[0].toString().trim() : "";
                String gradeCode = row[1] != null ? row[1].toString().trim() : "";
                String subjectCode = row[2] != null ? row[2].toString().trim() : "";
                String campusCode = row[3] != null ? trimMax(row[3].toString(), MAX_LEN_CAMPUS) : "";
                String teacherExternal = row[4] != null ? trimMax(row[4].toString(), MAX_LEN_TEACHER) : null;
                if (localId.isEmpty() || gradeCode.isEmpty() || subjectCode.isEmpty()
                        || campusCode == null || campusCode.isBlank() || teacherExternal == null) {
                    continue;
                }
                out.putIfAbsent(rosterKey(localId, gradeCode, subjectCode, campusCode), teacherExternal);
            }
        }
        return out;
    }

    private static StudentStandardsRecordWriteRow buildWriteRow(
            Integer existingId,
            int uploadId,
            int districtId,
            int academicYearId,
            String quarterCode,
            StudentContext ctx,
            StudentStandardsSheetRowDto row,
            String teacherExternal,
            String uploadedBy) {
        return new StudentStandardsRecordWriteRow(
                existingId,
                uploadId,
                districtId,
                academicYearId,
                quarterCode,
                ctx.campusCode(),
                ctx.studentId(),
                row.getLocalId(),
                row.getGradeCode(),
                row.getSubjectCode(),
                teacherExternal,
                buildStandardsJson(row),
                uploadedBy,
                uploadedBy);
    }

    static String buildStandardsJson(StudentStandardsSheetRowDto row) {
        LinkedHashMap<String, BigDecimal> scores = new LinkedHashMap<>();
        for (StudentStandardsSheetRowDto.StandardCell cell : row.getStandards()) {
            BigDecimal numeric = StudentStandardsValueParser.parseNumeric(cell.standardValue());
            if (numeric != null) {
                scores.put(cell.standardCode(), numeric);
            }
        }
        try {
            return JSON.writeValueAsString(scores);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize standards JSON for LocalId=" + row.getLocalId(), e);
        }
    }

    private static String rosterKey(String localId, String gradeCode, String subjectCode, String campusCode) {
        return localId + KEY_SEP + gradeCode + KEY_SEP + subjectCode + KEY_SEP + campusCode;
    }

    private record StudentContext(int studentId, String localId, String campusCode) {
    }

    private record ColumnDef(String gradeCode, String subjectCode, String standardCode, int sortOrder) {
    }

    private static String scopeColumnKey(String gradeCode, String subjectCode, String standardCode) {
        return gradeCode + KEY_SEP + subjectCode + KEY_SEP + standardCode;
    }

    private static String sheetRowKey(StudentStandardsSheetRowDto row) {
        if (row.getLocalId() == null || row.getLocalId().isBlank()
                || row.getGradeCode() == null || row.getGradeCode().isBlank()
                || row.getSubjectCode() == null || row.getSubjectCode().isBlank()) {
            return null;
        }
        return row.getLocalId() + KEY_SEP + row.getGradeCode() + KEY_SEP + row.getSubjectCode();
    }

    private static String recordKey(String localId, String gradeCode, String subjectCode) {
        return localId + KEY_SEP + gradeCode + KEY_SEP + subjectCode;
    }

    private static int addSkipped(List<Map<String, String>> skipped, int skippedTruncated, Map<String, String> entry) {
        if (skipped.size() < MAX_MISSED_ENTRIES) {
            skipped.add(entry);
            return skippedTruncated;
        }
        return skippedTruncated + 1;
    }

    private static String trimMax(String s, int max) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    private static StudentStandardsUploadResponse failedResponse(String message) {
        StudentStandardsUploadResponse r = new StudentStandardsUploadResponse();
        r.setStatus(STATUS_FAILED);
        r.setErrorMessage(message);
        r.setRecordCount(0);
        r.setSkippedCount(0);
        r.setInsertedCount(0);
        r.setUpdatedCount(0);
        return r;
    }

    private StudentStandardsUploadResponse failPersistedUpload(
            StudentStandardsUpload upload,
            String reason,
            int skipped,
            int totalSheetRows,
            List<Map<String, String>> skippedRows,
            int skippedTruncated,
            int inserted,
            int updated) {
        upload.setStatus(STATUS_FAILED);
        upload.setRecordCount(totalSheetRows);
        upload.setSkippedCount(skipped);
        upload.setInsertedCount(inserted);
        upload.setUpdatedCount(updated);
        upload.setErrorMessage(encodeSkippedPayload(reason, skippedRows, skippedTruncated));
        uploadRepository.save(upload);
        return toResponse(upload);
    }

    private String encodeSkippedPayload(String reason, List<Map<String, String>> skippedRows, int skippedTruncated) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            if (reason != null && !reason.isBlank()) {
                body.put("reason", reason);
            }
            if (skippedRows != null && !skippedRows.isEmpty()) {
                body.put("skipped", skippedRows);
            }
            if (skippedTruncated > 0) {
                body.put("skippedTruncated", skippedTruncated);
            }
            if (body.isEmpty()) {
                return reason;
            }
            return JSON.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            log.warn("Failed to encode skipped payload", e);
            return reason != null ? reason : "Upload failed";
        }
    }

    private static Map<String, String> skippedEntry(String localId, String gradeCode, String subjectCode, String reason) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("localId", localId == null ? "" : localId);
        m.put("gradeCode", gradeCode == null ? "" : gradeCode);
        m.put("subjectCode", subjectCode == null ? "" : subjectCode);
        m.put("reason", reason == null ? "" : reason);
        return m;
    }

    private static StudentStandardsUploadResponse toResponse(StudentStandardsUpload upload) {
        StudentStandardsUploadResponse r = new StudentStandardsUploadResponse();
        r.setStudentStandardsUploadId(upload.getStudentStandardsUploadId());
        r.setDistrictId(upload.getDistrictId());
        r.setAcademicYearId(upload.getAcademicYearId());
        r.setQuarterCode(upload.getQuarterCode());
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
