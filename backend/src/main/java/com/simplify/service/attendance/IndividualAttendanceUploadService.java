package com.simplify.service.attendance;

import com.simplify.dto.attendance.IndividualAttendanceSheetRowDto;
import com.simplify.dto.attendance.IndividualAttendanceUploadRequest;
import com.simplify.dto.attendance.IndividualAttendanceUploadResponse;
import com.simplify.entity.IndividualAttendanceUpload;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.IndividualAttendanceRecordRepository;
import com.simplify.repository.IndividualAttendanceRecordWriteRow;
import com.simplify.repository.IndividualAttendanceUploadRepository;
import com.simplify.repository.StudentRepository;
import com.simplify.service.common.DistrictQuarterLookup;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class IndividualAttendanceUploadService {

    private static final Logger log = LoggerFactory.getLogger(IndividualAttendanceUploadService.class);

    private static final int LOCAL_ID_QUERY_CHUNK = 1_500;
    private static final int MAX_MISSED_ENTRIES = 100;
    private static final int MAX_LEN_QUARTER_CODE = 20;
    private static final int MAX_LEN_UPLOAD_BY = 50;

    private static final String STATUS_PROCESSING = "Processing";
    private static final String STATUS_COMPLETED = "Completed";
    private static final String STATUS_FAILED = "Failed";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final IndividualAttendanceUploadRepository uploadRepository;
    private final IndividualAttendanceRecordRepository recordRepository;
    private final IndividualAttendanceSheetParser parser;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final StudentRepository studentRepository;

    public IndividualAttendanceUploadService(
            IndividualAttendanceUploadRepository uploadRepository,
            IndividualAttendanceRecordRepository recordRepository,
            IndividualAttendanceSheetParser parser,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            DistrictQuarterRepository districtQuarterRepository,
            StudentRepository studentRepository) {
        this.uploadRepository = uploadRepository;
        this.recordRepository = recordRepository;
        this.parser = parser;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtQuarterRepository = districtQuarterRepository;
        this.studentRepository = studentRepository;
    }

    /**
     * Deletes individual attendance upload and its records only. Does not delete Students.
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteUploadAndAssociatedData(Integer individualAttendanceUploadId) {
        if (uploadRepository.findById(individualAttendanceUploadId).isEmpty()) {
            throw new IllegalArgumentException("Individual attendance upload not found: " + individualAttendanceUploadId);
        }
        recordRepository.deleteByIndividualAttendanceUploadId(individualAttendanceUploadId);
        uploadRepository.deleteById(individualAttendanceUploadId);
    }

    public Optional<String> validateRequest(IndividualAttendanceUploadRequest request) {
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
        if (!DistrictQuarterLookup.quarterExists(districtQuarterRepository, request.getDistrictId(), request.getAcademicYearId(), qc)) {
            return Optional.of("District quarter not found for code: " + qc);
        }
        return Optional.empty();
    }

    private static String trimMax(String s, int max) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    @Transactional(rollbackFor = Exception.class)
    public IndividualAttendanceUploadResponse upload(MultipartFile file, IndividualAttendanceUploadRequest request) throws IOException {
        Optional<String> validationError = validateRequest(request);
        if (validationError.isPresent()) {
            return failedResponse(validationError.get());
        }

        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload";
        long tParse = System.nanoTime();
        List<IndividualAttendanceSheetRowDto> rows = parser.parseAll(file.getInputStream(), fileName);
        long parseMs = elapsedMs(tParse);
        if (rows.isEmpty()) {
            return failedResponse("No valid data rows found (each row needs a Local ID column)");
        }

        Integer districtId = request.getDistrictId();
        Integer academicYearId = request.getAcademicYearId();
        String quarterCode = DistrictQuarterLookup.resolveQuarterCode(
                districtQuarterRepository, districtId, academicYearId, trimMax(request.getQuarterCode(), MAX_LEN_QUARTER_CODE));
        String uploadedBy = trimMax(request.getUploadedBy(), MAX_LEN_UPLOAD_BY);

        IndividualAttendanceUpload upload = new IndividualAttendanceUpload();
        upload.setDistrictId(districtId);
        upload.setAcademicYearId(academicYearId);
        upload.setQuarterCode(quarterCode);
        upload.setFileName(fileName);
        upload.setUploadedBy(uploadedBy);
        upload.setStatus(STATUS_PROCESSING);
        upload = uploadRepository.save(upload);
        int uploadId = upload.getIndividualAttendanceUploadId();

        try {
            long tDedupe = System.nanoTime();
            List<Map<String, String>> missed = new ArrayList<>();
            int missedTruncated = 0;
            LinkedHashMap<String, IndividualAttendanceSheetRowDto> firstRowByLocalId = new LinkedHashMap<>();
            int skipped = 0;
            for (IndividualAttendanceSheetRowDto row : rows) {
                String lid = row.getLocalId() != null ? row.getLocalId().trim() : "";
                if (lid.isEmpty()) {
                    skipped++;
                    missedTruncated = addMissed(
                            missed,
                            missedTruncated,
                            sheetMiss("", row.resolveDisplayName(), "Missing Local ID"));
                    continue;
                }
                if (firstRowByLocalId.containsKey(lid)) {
                    skipped++;
                    missedTruncated = addMissed(
                            missed,
                            missedTruncated,
                            sheetMiss(
                                    lid,
                                    row.resolveDisplayName(),
                                    "Duplicate Local ID in file (first row was kept)"));
                    continue;
                }
                firstRowByLocalId.put(lid, row);
            }
            long dedupeMs = elapsedMs(tDedupe);

            List<String> distinctLocalIds = new ArrayList<>(firstRowByLocalId.keySet());

            long tStudents = System.nanoTime();
            Map<String, Integer> studentIdByLocalId = loadStudentIdsByDistrictAndLocalIds(districtId, distinctLocalIds);
            long studentsMs = elapsedMs(tStudents);

            long tExisting = System.nanoTime();
            Map<String, Integer> existingRecordIdByLocalId =
                    loadExistingRecordIdsByDistrictYearQuarterAndLocalIds(districtId, academicYearId, quarterCode, distinctLocalIds);
            long existingMs = elapsedMs(tExisting);

            List<IndividualAttendanceRecordWriteRow> toInsert = new ArrayList<>();
            List<IndividualAttendanceRecordWriteRow> toUpdate = new ArrayList<>();
            int updatedCount = 0;
            int insertedCount = 0;
            for (Map.Entry<String, IndividualAttendanceSheetRowDto> e : firstRowByLocalId.entrySet()) {
                String lid = e.getKey();
                Integer studentId = studentIdByLocalId.get(lid);
                if (studentId == null) {
                    skipped++;
                    IndividualAttendanceSheetRowDto row = e.getValue();
                    missedTruncated = addMissed(
                            missed,
                            missedTruncated,
                            sheetMiss(
                                    lid,
                                    row.resolveDisplayName(),
                                    "Student not found in district for Local ID"));
                    continue;
                }
                IndividualAttendanceSheetRowDto row = e.getValue();
                Integer existingId = existingRecordIdByLocalId.get(lid);
                String localIdStored = trimMax(lid, 50);
                String firstName = trimMax(row.getFirstName(), 100);
                String lastName = trimMax(row.getLastName(), 100);
                String middleName = trimMax(row.getMiddleName(), 100);
                Integer membership = row.getTotalDaysMembership();
                Integer absent = row.getTotalDaysAbsent();
                BigDecimal totalPia = computeTotalPia(membership, absent);

                IndividualAttendanceRecordWriteRow writeRow = new IndividualAttendanceRecordWriteRow(
                        existingId,
                        uploadId,
                        districtId,
                        academicYearId,
                        quarterCode,
                        studentId,
                        localIdStored,
                        firstName,
                        lastName,
                        middleName,
                        membership,
                        absent,
                        totalPia,
                        uploadedBy,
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
                String reason = distinctLocalIds.isEmpty()
                        ? "No records saved: no usable Local IDs remained after reading the file. "
                                + "Use a recognized \"Local ID\" column header and non-empty values per row."
                        : String.format(
                                "No records saved: none of the %d distinct Local ID(s) in the file matched a student in district %d. "
                                        + "Each value must match dbo.Students.LocalId for a campus in that district.",
                                distinctLocalIds.size(), districtId);
                return failPersistedUpload(upload, reason, skipped, totalSheetRows, missed, missedTruncated, 0);
            }

            long tPersist = System.nanoTime();
            List<IndividualAttendanceRecordWriteRow> duplicateRows = new ArrayList<>();
            recordRepository.batchInsertRecords(toInsert, duplicateRows);
            if (!duplicateRows.isEmpty()) {
                Map<String, Integer> dupExisting = loadExistingRecordIdsByDistrictYearQuarterAndLocalIds(
                        districtId, academicYearId, quarterCode,
                        duplicateRows.stream().map(row -> row.localId()).distinct().toList());
                List<IndividualAttendanceRecordWriteRow> dupUpdates = new ArrayList<>();
                for (IndividualAttendanceRecordWriteRow dup : duplicateRows) {
                    Integer id = dupExisting.get(dup.localId());
                    if (id != null) {
                        dupUpdates.add(new IndividualAttendanceRecordWriteRow(
                                id,
                                dup.individualAttendanceUploadId(),
                                dup.districtId(),
                                dup.academicYearId(),
                                dup.quarterCode(),
                                dup.studentId(),
                                dup.localId(),
                                dup.firstName(),
                                dup.lastName(),
                                dup.middleName(),
                                dup.totalDaysMembership(),
                                dup.totalDaysAbsent(),
                                dup.totalPia(),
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
            upload.setSkippedCount(skipped);
            upload.setInsertedCount(insertedCount);
            upload.setUpdatedCount(updatedCount);
            upload.setErrorMessage(missed.isEmpty() ? null : encodeMissedPayload(null, missed, missedTruncated));
            uploadRepository.save(upload);

            log.info(
                    "Individual attendance upload id={} rows={} inserted={} updated={} skipped={} timingMs parse={} dedupe={} students={} existing={} persist={} total={}",
                    uploadId,
                    totalSheetRows,
                    insertedCount,
                    updatedCount,
                    skipped,
                    parseMs,
                    dedupeMs,
                    studentsMs,
                    existingMs,
                    persistMs,
                    parseMs + dedupeMs + studentsMs + existingMs + persistMs);

            return toResponse(upload);
        } catch (RuntimeException e) {
            log.error("Individual attendance upload failed: id={}", uploadId, e);
            upload.setStatus(STATUS_FAILED);
            upload.setErrorMessage(e.getMessage());
            uploadRepository.save(upload);
            throw new RuntimeException("Upload failed: " + e.getMessage(), e);
        }
    }

    /**
     * For each LocalId in the district, returns one StudentId (deterministic: smallest StudentId when duplicates exist).
     */
    private Map<String, Integer> loadStudentIdsByDistrictAndLocalIds(Integer districtId, List<String> localIds) {
        Map<String, Integer> out = new HashMap<>();
        if (localIds.isEmpty()) {
            return out;
        }
        for (int i = 0; i < localIds.size(); i += LOCAL_ID_QUERY_CHUNK) {
            List<String> chunk = localIds.subList(i, Math.min(i + LOCAL_ID_QUERY_CHUNK, localIds.size()));
            for (Object[] row : studentRepository.findStudentIdAndLocalIdByDistrictAndLocalIdIn(districtId, chunk)) {
                Integer studentId = ((Number) row[0]).intValue();
                String lid = row[1] != null ? row[1].toString().trim() : "";
                if (lid.isEmpty()) {
                    continue;
                }
                out.merge(lid, studentId, (a, b) -> a <= b ? a : b);
            }
        }
        return out;
    }

    /**
     * Loads existing record ids for same district/year/quarter keyed by LocalId.
     */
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
            for (Object[] row : recordRepository.findRecordIdsByDistrictYearQuarterAndLocalIdIn(
                    districtId, academicYearId, quarterCode, chunk)) {
                Integer recordId = ((Number) row[0]).intValue();
                String lid = row[1] != null ? row[1].toString().trim() : "";
                if (lid.isEmpty()) {
                    continue;
                }
                out.merge(lid, recordId, (a, b) -> a >= b ? a : b);
            }
        }
        return out;
    }

    private static int addMissed(List<Map<String, String>> missed, int missedTruncated, Map<String, String> entry) {
        if (missed.size() < MAX_MISSED_ENTRIES) {
            missed.add(entry);
            return missedTruncated;
        }
        return missedTruncated + 1;
    }

    private static long elapsedMs(long startNano) {
        return (System.nanoTime() - startNano) / 1_000_000L;
    }

    /**
     * Total PIA % = ((Total Days Membership − Total Days Absent) / Total Days Membership) × 100.
     * Null if membership or absent is null, or membership is 0. Negative net days treated as 0 in the numerator.
     */
    private static BigDecimal computeTotalPia(Integer totalDaysMembership, Integer totalDaysAbsent) {
        if (totalDaysMembership == null || totalDaysAbsent == null || totalDaysMembership == 0) {
            return null;
        }
        int present = totalDaysMembership - totalDaysAbsent;
        if (present < 0) {
            present = 0;
        }
        return BigDecimal.valueOf(present)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(totalDaysMembership), 2, RoundingMode.HALF_UP);
    }

    private static IndividualAttendanceUploadResponse failedResponse(String message) {
        IndividualAttendanceUploadResponse r = new IndividualAttendanceUploadResponse();
        r.setStatus(STATUS_FAILED);
        r.setErrorMessage(message);
        r.setRecordCount(0);
        r.setSkippedCount(0);
        r.setInsertedCount(0);
        r.setUpdatedCount(0);
        return r;
    }

    private IndividualAttendanceUploadResponse failPersistedUpload(
            IndividualAttendanceUpload upload,
            String reason,
            int skipped,
            int totalSheetRows,
            List<Map<String, String>> missed,
            int missedTruncated,
            int inserted) {
        upload.setStatus(STATUS_FAILED);
        upload.setRecordCount(totalSheetRows);
        upload.setSkippedCount(skipped);
        upload.setInsertedCount(inserted);
        upload.setUpdatedCount(0);
        upload.setErrorMessage(encodeMissedPayload(reason, missed, missedTruncated));
        uploadRepository.save(upload);
        return toResponse(upload);
    }

    /** JSON object: optional {@code reason}, {@code missed} array, optional {@code missedTruncated}. */
    private String encodeMissedPayload(String reason, List<Map<String, String>> missed, int missedTruncated) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            if (reason != null && !reason.isBlank()) {
                body.put("reason", reason);
            }
            if (missed != null && !missed.isEmpty()) {
                body.put("missed", missed);
            }
            if (missedTruncated > 0) {
                body.put("missedTruncated", missedTruncated);
            }
            if (body.isEmpty()) {
                return reason;
            }
            return JSON.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            log.warn("Failed to encode missed payload", e);
            return reason != null ? reason : "Upload failed";
        }
    }

    private static Map<String, String> sheetMiss(String localId, String name, String reason) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("localId", localId == null ? "" : localId);
        m.put("name", name == null ? "" : name);
        m.put("reason", reason == null ? "" : reason);
        return m;
    }

    private static IndividualAttendanceUploadResponse toResponse(IndividualAttendanceUpload upload) {
        IndividualAttendanceUploadResponse r = new IndividualAttendanceUploadResponse();
        r.setIndividualAttendanceUploadId(upload.getIndividualAttendanceUploadId());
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
