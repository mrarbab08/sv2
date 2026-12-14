package com.simplify.service.attendance;

import com.simplify.dto.attendance.CampusAttendanceUploadResponse;
import com.simplify.entity.Campus;
import com.simplify.entity.CampusAttendanceUpload;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CampusAttendanceUploadRepository;
import com.simplify.repository.CampusDailyAttendanceRepository;
import com.simplify.repository.CampusDailyAttendanceWriteRow;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Imports campus daily attendance from a multi-tab Excel workbook (one tab per campus code).
 * Header row is <strong>row 6</strong>; data begins at <strong>row 7</strong> (1-based Excel).
 */
@Service
public class CampusAttendanceImportService {

    private static final Logger log = LoggerFactory.getLogger(CampusAttendanceImportService.class);

    private static final int MAX_UPLOADED_BY_LEN = 50;
    private static final int MAX_CAMPUS_CODE_LEN = 50;
    private static final String STATUS_PROCESSING = "Processing";
    private static final String STATUS_COMPLETED = "Completed";
    private static final String STATUS_FAILED = "Failed";

    private final CampusAttendanceExcelParser parser;
    private final CampusAttendanceUploadRepository uploadRepository;
    private final CampusDailyAttendanceRepository dailyRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final CampusRepository campusRepository;

    public CampusAttendanceImportService(
            CampusAttendanceExcelParser parser,
            CampusAttendanceUploadRepository uploadRepository,
            CampusDailyAttendanceRepository dailyRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            CampusRepository campusRepository) {
        this.parser = parser;
        this.uploadRepository = uploadRepository;
        this.dailyRepository = dailyRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.campusRepository = campusRepository;
    }

    /**
     * Deletes campus attendance upload and its CampusDailyAttendance rows only.
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteUploadAndAssociatedData(Integer campusAttendanceUploadId) {
        if (uploadRepository.findById(campusAttendanceUploadId).isEmpty()) {
            throw new IllegalArgumentException("Campus attendance upload not found: " + campusAttendanceUploadId);
        }
        dailyRepository.deleteByCampusAttendanceUploadId(campusAttendanceUploadId);
        uploadRepository.deleteById(campusAttendanceUploadId);
    }

    public Optional<String> validateRequest(Integer districtId, Integer academicYearId, BigDecimal districtGoal, BigDecimal estimatedDollarsPerStudent) {
        if (districtId == null || districtRepository.findById(districtId).isEmpty()) {
            return Optional.of("District not found: " + districtId);
        }
        if (academicYearId == null || academicYearRepository.findById(academicYearId).isEmpty()) {
            return Optional.of("Academic year not found: " + academicYearId);
        }
        if (districtGoal == null || districtGoal.compareTo(BigDecimal.ZERO) < 0) {
            return Optional.of("districtGoal is required and must be >= 0");
        }
        if (estimatedDollarsPerStudent == null || estimatedDollarsPerStudent.compareTo(BigDecimal.ZERO) < 0) {
            return Optional.of("estimatedDollarsPerStudent is required and must be >= 0");
        }
        return Optional.empty();
    }

    @Transactional(rollbackFor = Exception.class)
    public CampusAttendanceUploadResponse importWorkbook(
            MultipartFile file,
            Integer districtId,
            Integer academicYearId,
            BigDecimal districtGoal,
            BigDecimal estimatedDollarsPerStudent,
            String uploadedBy) throws IOException {

        Optional<String> err = validateRequest(districtId, academicYearId, districtGoal, estimatedDollarsPerStudent);
        if (err.isPresent()) {
            return failed(null, err.get(), districtId, academicYearId, districtGoal, estimatedDollarsPerStudent, file.getOriginalFilename(), uploadedBy);
        }

        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload.xlsx";
        String uploadedByTrim = trimMax(uploadedBy, MAX_UPLOADED_BY_LEN);

        CampusAttendanceUpload upload = new CampusAttendanceUpload();
        upload.setDistrictId(districtId);
        upload.setAcademicYearId(academicYearId);
        upload.setFileName(trimMax(fileName, 500));
        upload.setUploadedAt(Instant.now());
        upload.setUploadedBy(uploadedByTrim);
        upload.setDistrictGoal(districtGoal);
        upload.setEstimatedDollarsPerStudent(estimatedDollarsPerStudent);
        upload.setStatus(STATUS_PROCESSING);
        upload = uploadRepository.save(upload);
        Integer uploadId = upload.getCampusAttendanceUploadId();

        List<String> sheetMessages = new ArrayList<>();
        List<CampusDailyAttendanceWriteRow> toSave = new ArrayList<>();

        long tCampus = System.nanoTime();
        Map<String, Campus> campusByCodeKey = loadCampusByCodeKey(districtId);
        long campusMs = elapsedMs(tCampus);

        try (InputStream in = file.getInputStream()) {
            long tParse = System.nanoTime();
            List<CampusAttendanceExcelParser.ParsedCampusSheet> sheets;
            try {
                sheets = parser.parseWorkbook(in);
            } catch (IOException parseEx) {
                log.error("Campus attendance parse failed uploadId={}", uploadId, parseEx);
                upload.setStatus(STATUS_FAILED);
                upload.setRecordCount(0);
                upload.setErrorMessage(parseEx.getMessage());
                uploadRepository.save(upload);
                return toResponse(upload, List.of());
            }
            long parseMs = elapsedMs(tParse);

            long tMap = System.nanoTime();
            for (CampusAttendanceExcelParser.ParsedCampusSheet sheet : sheets) {
                String tab = sheet.sheetTabName().trim();
                if (tab.isEmpty()) {
                    continue;
                }
                Campus campus = campusByCodeKey.get(tab.toUpperCase(Locale.ROOT));
                if (campus == null) {
                    sheetMessages.add("Sheet \"" + tab + "\": no campus with CampusCode matching tab name for district " + districtId + " — skipped.");
                    continue;
                }
                String canonicalCode = trimMax(campus.getCampusCode(), MAX_CAMPUS_CODE_LEN);
                Map<LocalDate, CampusAttendanceExcelParser.ParsedAttendanceRow> byDate = dedupeByDate(sheet.rows());
                for (CampusAttendanceExcelParser.ParsedAttendanceRow row : byDate.values()) {
                    Integer absGoal = computeAbsGoal(row.enrollment(), districtGoal);
                    toSave.add(new CampusDailyAttendanceWriteRow(
                            uploadId,
                            districtId,
                            academicYearId,
                            canonicalCode,
                            row.attendanceDate(),
                            trimMax(row.dayOfWeek(), 20),
                            row.campusAda(),
                            row.enrollment(),
                            row.absentCount(),
                            resolveEstimatedMissed(row, estimatedDollarsPerStudent),
                            absGoal,
                            computeStudentsAbsent(absGoal, row.absentCount()),
                            uploadedByTrim,
                            uploadedByTrim));
                }
            }
            long mapMs = elapsedMs(tMap);

            if (toSave.isEmpty()) {
                upload.setStatus(STATUS_FAILED);
                upload.setRecordCount(0);
                upload.setErrorMessage("No attendance rows imported. Check sheet names match CampusCode and row 6 headers.");
                uploadRepository.save(upload);
                CampusAttendanceUploadResponse resp = toResponse(upload, sheetMessages);
                resp.setErrorMessage(upload.getErrorMessage());
                return resp;
            }

            toSave = dedupeWithinIncomingUpload(toSave);

            long tExisting = System.nanoTime();
            int sizeBeforeExistingCheck = toSave.size();
            toSave = filterToRowsNotAlreadyStored(districtId, academicYearId, toSave);
            int skippedExisting = sizeBeforeExistingCheck - toSave.size();
            long existingMs = elapsedMs(tExisting);

            if (skippedExisting > 0) {
                sheetMessages.add("Skipped " + skippedExisting + " row(s): same district, academic year, campus code, and attendance date already exists (no delete; not re-inserted).");
            }

            if (toSave.isEmpty()) {
                upload.setStatus(STATUS_COMPLETED);
                upload.setRecordCount(0);
                upload.setErrorMessage(sheetMessages.isEmpty() ? null : String.join("; ", sheetMessages));
                uploadRepository.save(upload);
                log.info(
                        "Campus attendance upload id={} rows=0 skippedExisting={} timingMs campus={} parse={} map={} existing={} total={}",
                        uploadId, skippedExisting, campusMs, parseMs, mapMs, existingMs,
                        campusMs + parseMs + mapMs + existingMs);
                return toResponse(upload, sheetMessages);
            }

            long tPersist = System.nanoTime();
            dailyRepository.batchInsertRecords(toSave);
            long persistMs = elapsedMs(tPersist);

            upload.setStatus(STATUS_COMPLETED);
            upload.setRecordCount(toSave.size());
            upload.setErrorMessage(sheetMessages.isEmpty() ? null : String.join("; ", sheetMessages));
            uploadRepository.save(upload);

            log.info(
                    "Campus attendance upload id={} rows={} skippedExisting={} timingMs campus={} parse={} map={} existing={} persist={} total={}",
                    uploadId,
                    toSave.size(),
                    skippedExisting,
                    campusMs,
                    parseMs,
                    mapMs,
                    existingMs,
                    persistMs,
                    campusMs + parseMs + mapMs + existingMs + persistMs);

            return toResponse(upload, sheetMessages);
        } catch (RuntimeException e) {
            log.error("Campus attendance import failed uploadId={}", uploadId, e);
            upload.setStatus(STATUS_FAILED);
            upload.setErrorMessage(e.getMessage());
            uploadRepository.save(upload);
            throw e;
        }
    }

    /** One query: campus code (uppercase) and external id → {@link Campus} for the district. */
    private Map<String, Campus> loadCampusByCodeKey(Integer districtId) {
        Map<String, Campus> map = new HashMap<>();
        for (Campus c : campusRepository.findByDistrictIdAndIsActiveTrueOrderByCampusNameAsc(districtId)) {
            String code = c.getCampusCode();
            if (code != null && !code.isBlank()) {
                map.putIfAbsent(code.trim().toUpperCase(Locale.ROOT), c);
            }
            String external = c.getCampusIdExternal();
            if (external != null && !external.isBlank()) {
                map.putIfAbsent(external.trim().toUpperCase(Locale.ROOT), c);
            }
        }
        return map;
    }

    private static List<CampusDailyAttendanceWriteRow> dedupeWithinIncomingUpload(List<CampusDailyAttendanceWriteRow> rows) {
        Map<AttendanceNaturalKey, CampusDailyAttendanceWriteRow> byKey = new LinkedHashMap<>();
        for (CampusDailyAttendanceWriteRow d : rows) {
            if (d.campusCode() == null || d.attendanceDate() == null) {
                continue;
            }
            byKey.put(new AttendanceNaturalKey(d.campusCode(), d.attendanceDate()), d);
        }
        return new ArrayList<>(byKey.values());
    }

    private List<CampusDailyAttendanceWriteRow> filterToRowsNotAlreadyStored(
            Integer districtId, Integer academicYearId, List<CampusDailyAttendanceWriteRow> rows) {
        Set<String> campusCodes = new LinkedHashSet<>();
        Set<LocalDate> dates = new LinkedHashSet<>();
        for (CampusDailyAttendanceWriteRow d : rows) {
            if (d.campusCode() != null && d.attendanceDate() != null) {
                campusCodes.add(d.campusCode());
                dates.add(d.attendanceDate());
            }
        }
        if (campusCodes.isEmpty() || dates.isEmpty()) {
            return List.of();
        }
        List<Object[]> existingTuples = dailyRepository.findDistinctCampusCodeAndAttendanceDateByDistrictYearAndCodesAndDates(
                districtId, academicYearId, campusCodes, dates);
        Set<AttendanceNaturalKey> existingKeys = new HashSet<>();
        for (Object[] tuple : existingTuples) {
            existingKeys.add(tupleToNaturalKey(tuple));
        }
        List<CampusDailyAttendanceWriteRow> out = new ArrayList<>();
        for (CampusDailyAttendanceWriteRow d : rows) {
            if (d.campusCode() == null || d.attendanceDate() == null) {
                continue;
            }
            AttendanceNaturalKey key = new AttendanceNaturalKey(d.campusCode(), d.attendanceDate());
            if (!existingKeys.contains(key)) {
                out.add(d);
            }
        }
        return out;
    }

    private static AttendanceNaturalKey tupleToNaturalKey(Object[] tuple) {
        String code = (String) tuple[0];
        LocalDate date = toLocalDate(tuple[1]);
        return new AttendanceNaturalKey(code, date);
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate ld) {
            return ld;
        }
        if (value instanceof java.sql.Date sql) {
            return sql.toLocalDate();
        }
        if (value instanceof java.util.Date util) {
            return util.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        }
        throw new IllegalStateException("Unexpected attendance date type: " + (value == null ? "null" : value.getClass()));
    }

    private record AttendanceNaturalKey(String campusCode, LocalDate attendanceDate) {}

    private static Map<LocalDate, CampusAttendanceExcelParser.ParsedAttendanceRow> dedupeByDate(
            List<CampusAttendanceExcelParser.ParsedAttendanceRow> rows) {
        Map<LocalDate, CampusAttendanceExcelParser.ParsedAttendanceRow> map = new LinkedHashMap<>();
        for (CampusAttendanceExcelParser.ParsedAttendanceRow r : rows) {
            map.putIfAbsent(r.attendanceDate(), r);
        }
        return map;
    }

    private static long elapsedMs(long startNano) {
        return (System.nanoTime() - startNano) / 1_000_000L;
    }

    /** {@code StudentsAbsent = AbsGoal − AbsentCount} when both are non-null. */
    private static Integer computeStudentsAbsent(Integer absGoal, Integer absentCount) {
        if (absGoal == null || absentCount == null) {
            return null;
        }
        return absGoal - absentCount;
    }

    /** {@code AbsGoal = enrollment − (enrollment × districtGoal / 100)} using row enrollment and API {@code districtGoal}. */
    private static Integer computeAbsGoal(Integer enrollment, BigDecimal districtGoal) {
        if (enrollment == null || districtGoal == null) {
            return null;
        }
        BigDecimal e = BigDecimal.valueOf(enrollment);
        BigDecimal g = districtGoal.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
        return e.subtract(e.multiply(g)).setScale(0, RoundingMode.HALF_UP).intValue();
    }

    /** Always {@code AbsentCount × estimatedDollarsPerStudent}; sheet column is not used. */
    private static BigDecimal resolveEstimatedMissed(
            CampusAttendanceExcelParser.ParsedAttendanceRow row,
            BigDecimal estimatedDollarsPerStudent) {
        if (row.absentCount() == null) {
            return null;
        }
        return estimatedDollarsPerStudent
                .multiply(BigDecimal.valueOf(row.absentCount()))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private static CampusAttendanceUploadResponse failed(
            Integer uploadId,
            String message,
            Integer districtId,
            Integer academicYearId,
            BigDecimal districtGoal,
            BigDecimal estimatedDollarsPerStudent,
            String fileName,
            String uploadedBy) {
        CampusAttendanceUploadResponse r = new CampusAttendanceUploadResponse();
        r.setCampusAttendanceUploadId(uploadId);
        r.setDistrictId(districtId);
        r.setAcademicYearId(academicYearId);
        if (districtGoal != null) {
            r.setDistrictGoal(districtGoal.stripTrailingZeros().toPlainString());
        }
        if (estimatedDollarsPerStudent != null) {
            r.setEstimatedDollarsPerStudent(estimatedDollarsPerStudent.stripTrailingZeros().toPlainString());
        }
        r.setFileName(fileName);
        r.setUploadedBy(trimMax(uploadedBy, MAX_UPLOADED_BY_LEN));
        r.setStatus(STATUS_FAILED);
        r.setErrorMessage(message);
        r.setRecordCount(0);
        return r;
    }

    private static CampusAttendanceUploadResponse toResponse(
            CampusAttendanceUpload upload,
            List<String> sheetMessages) {
        CampusAttendanceUploadResponse r = new CampusAttendanceUploadResponse();
        r.setCampusAttendanceUploadId(upload.getCampusAttendanceUploadId());
        r.setDistrictId(upload.getDistrictId());
        r.setAcademicYearId(upload.getAcademicYearId());
        r.setDistrictGoal(upload.getDistrictGoal() != null
                ? upload.getDistrictGoal().stripTrailingZeros().toPlainString()
                : null);
        if (upload.getEstimatedDollarsPerStudent() != null) {
            r.setEstimatedDollarsPerStudent(
                    upload.getEstimatedDollarsPerStudent().stripTrailingZeros().toPlainString());
        }
        r.setFileName(upload.getFileName());
        r.setUploadedAt(upload.getUploadedAt());
        r.setUploadedBy(upload.getUploadedBy());
        r.setRecordCount(upload.getRecordCount());
        r.setStatus(upload.getStatus());
        r.setErrorMessage(upload.getErrorMessage());
        r.setSheetMessages(sheetMessages.isEmpty() ? null : sheetMessages);
        return r;
    }

    private static String trimMax(String s, int max) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }
}
