package com.simplify.service.rawscores;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.simplify.dto.rawscores.RawscoresRowDto;
import com.simplify.dto.rawscores.RawscoresUploadResponse;
import com.simplify.entity.Rawscores;
import com.simplify.entity.RawscoresUpload;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.GradeRepository;
import com.simplify.repository.RawscoresRepository;
import com.simplify.repository.RawscoresUploadRepository;
import com.simplify.repository.DistrictSubjectRepository;

/**
 * Parses Rawscores file and creates a new {@link RawscoresUpload}. For each sheet row, updates an existing
 * {@link Rawscores} row for the same district + academic year + subject + grade + test language (if any),
 * or inserts a new row. No bulk delete of {@link Rawscores}.
 */
@Service
public class RawscoresImportService {

    private static final Logger log = LoggerFactory.getLogger(RawscoresImportService.class);
    public static final String STATUS_COMPLETED = "Completed";
    public static final String STATUS_FAILED = "Failed";
    public static final String STATUS_PARTIAL = "Partial";
    private static final String KEY_SEP = "\u0001";
    private static final int MAX_UPLOAD_BY = 50;

    private final RawscoresParser parser;
    private final RawscoresUploadRepository rawscoresUploadRepository;
    private final RawscoresRepository rawscoresRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictSubjectRepository districtSubjectRepository;
    private final GradeRepository gradeRepository;

    public RawscoresImportService(RawscoresParser parser,
                                  RawscoresUploadRepository rawscoresUploadRepository,
                                  RawscoresRepository rawscoresRepository,
                                  DistrictRepository districtRepository,
                                  AcademicYearRepository academicYearRepository,
                                  DistrictSubjectRepository districtSubjectRepository,
                                  GradeRepository gradeRepository) {
        this.parser = parser;
        this.rawscoresUploadRepository = rawscoresUploadRepository;
        this.rawscoresRepository = rawscoresRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtSubjectRepository = districtSubjectRepository;
        this.gradeRepository = gradeRepository;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteUploadAndRows(Integer rawscoresUploadId) {
        rawscoresRepository.deleteByRawscoresUploadId(rawscoresUploadId);
        rawscoresUploadRepository.deleteById(rawscoresUploadId);
    }

    public Optional<String> validateUploadRequest(Integer districtId, Integer academicYearId) {
        if (districtId == null || districtRepository.findById(districtId).isEmpty())
            return Optional.of("District not found: " + districtId);
        if (academicYearId == null || academicYearRepository.findById(academicYearId).isEmpty())
            return Optional.of("Academic year not found: " + academicYearId);
        return Optional.empty();
    }

    /**
     * Parses the file, saves a new upload, upserts {@link Rawscores} for the district + academic year.
     */
    @Transactional(rollbackFor = Exception.class)
    public RawscoresUploadResponse importSheet(MultipartFile file, Integer districtId, Integer academicYearId, String uploadedBy)
            throws IOException {
        Optional<String> validationError = validateUploadRequest(districtId, academicYearId);
        if (validationError.isPresent())
            return failedResponse(validationError.get());

        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "rawscores";
        List<RawscoresRowDto> parsed = parser.parseAll(file.getInputStream(), fileName);
        if (parsed.isEmpty())
            return failedResponse("No valid data rows (each row needs Subject, Grade, Test Lang)");

        Map<String, String> subjectByLower =
                districtSubjectRepository.findActiveSubjectsForDistrictOrdered(districtId).stream()
                .collect(Collectors.toMap(s -> s.getSubjectCode().trim().toLowerCase(Locale.ROOT),
                        s -> s.getSubjectCode(), (a, b) -> a));
        Map<String, String> gradeByLower = gradeRepository.findAll().stream()
                .collect(Collectors.toMap(g -> g.getGradeCode().trim().toLowerCase(Locale.ROOT),
                        g -> g.getGradeCode(), (a, b) -> a));

        List<String> issues = new ArrayList<>();
        Map<String, Rawscores> dedupe = new LinkedHashMap<>();
        int rowNum = 2;
        for (RawscoresRowDto d : parsed) {
            String sc = subjectByLower.get(d.getSubjectCode().trim().toLowerCase(Locale.ROOT));
            String gc = gradeByLower.get(d.getGradeCode().trim().toLowerCase(Locale.ROOT));
            if (sc == null) {
                issues.add("row " + rowNum + ": subject not in database: " + d.getSubjectCode());
                rowNum++;
                continue;
            }
            if (gc == null) {
                issues.add("row " + rowNum + ": grade not in database: " + d.getGradeCode());
                rowNum++;
                continue;
            }
            String tl = d.getTestLang().trim();
            if (tl.length() > 50) tl = tl.substring(0, 50);
            String key = sc + KEY_SEP + gc + KEY_SEP + tl.toLowerCase(Locale.ROOT);
            Rawscores r = new Rawscores();
            r.setSubjectCode(sc);
            r.setGradeCode(gc);
            r.setTestLang(tl);
            r.setHighNotMeetGL(d.getHighNotMeetGL());
            r.setApproachGL(d.getApproachGL());
            r.setHighApproachGL(d.getHighApproachGL());
            r.setMeetGL(d.getMeetGL());
            r.setMasterGL(d.getMasterGL());
            r.setHighNotMeetGLLatest(d.getHighNotMeetGLLatest());
            r.setApproachGLLatest(d.getApproachGLLatest());
            r.setHighApproachGLLatest(d.getHighApproachGLLatest());
            r.setMeetGLLatest(d.getMeetGLLatest());
            r.setMasterGLLatest(d.getMasterGLLatest());
            dedupe.put(key, r);
            rowNum++;
        }

        if (dedupe.isEmpty()) {
            String summary = issues.isEmpty() ? "" : String.join("; ", issues.subList(0, Math.min(5, issues.size())));
            return failedResponse("No rows could be saved (unknown Subject or Grade). " + summary);
        }

        RawscoresUpload upload = new RawscoresUpload();
        upload.setDistrictId(districtId);
        upload.setAcademicYearId(academicYearId);
        upload.setFileName(trimFileName(fileName));
        upload.setUploadedBy(trimUploadedBy(uploadedBy));
        upload.setStatus(STATUS_COMPLETED);
        upload = rawscoresUploadRepository.save(upload);
        int uploadId = upload.getRawscoresUploadId();

        List<Rawscores> toInsert = new ArrayList<>();
        int updatedRowCount = 0;
        for (Rawscores fromSheet : dedupe.values()) {
            List<Rawscores> matches = rawscoresRepository.findByDistrictYearSubjectGradeTestLang(
                    districtId, academicYearId,
                    fromSheet.getSubjectCode(), fromSheet.getGradeCode(), fromSheet.getTestLang());
            if (!matches.isEmpty()) {
                Rawscores keeper = matches.getFirst();
                copyCutScores(fromSheet, keeper);
                keeper.setRawscoresUploadId(uploadId);
                rawscoresRepository.save(keeper);
                updatedRowCount++;
            } else {
                fromSheet.setRawscoresUploadId(uploadId);
                toInsert.add(fromSheet);
            }
        }
        if (!toInsert.isEmpty()) {
            rawscoresRepository.saveAll(toInsert);
        }

        int totalApplied = dedupe.size();
        upload.setRecordCount(totalApplied);
        upload.setSkippedRowCount(issues.size());
        upload.setUpdatedRowCount(updatedRowCount);
        upload.setStatus(issues.isEmpty() ? STATUS_COMPLETED : STATUS_PARTIAL);
        if (issues.isEmpty()) {
            upload.setErrorMessage(null);
        } else {
            String summary = String.join("; ", issues.subList(0, Math.min(5, issues.size())));
            upload.setErrorMessage("Some sheet rows skipped: " + summary);
        }
        upload = rawscoresUploadRepository.save(upload);

        log.info("Rawscores import completed: uploadId={}, districtId={}, academicYearId={}, applied={}, updated={}, inserted={}, skippedInvalid={}, status={}",
                uploadId, districtId, academicYearId, totalApplied, updatedRowCount, toInsert.size(), issues.size(), upload.getStatus());

        return toResponse(upload);
    }

    private static void copyCutScores(Rawscores from, Rawscores to) {
        to.setHighNotMeetGL(from.getHighNotMeetGL());
        to.setApproachGL(from.getApproachGL());
        to.setHighApproachGL(from.getHighApproachGL());
        to.setMeetGL(from.getMeetGL());
        to.setMasterGL(from.getMasterGL());
        to.setHighNotMeetGLLatest(from.getHighNotMeetGLLatest());
        to.setApproachGLLatest(from.getApproachGLLatest());
        to.setHighApproachGLLatest(from.getHighApproachGLLatest());
        to.setMeetGLLatest(from.getMeetGLLatest());
        to.setMasterGLLatest(from.getMasterGLLatest());
    }

    private static String trimUploadedBy(String s) {
        if (s == null) return null;
        String t = s.trim();
        if (t.isEmpty()) return null;
        return t.length() <= MAX_UPLOAD_BY ? t : t.substring(0, MAX_UPLOAD_BY);
    }

    private static String trimFileName(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() <= 500 ? t : t.substring(0, 500);
    }

    private static RawscoresUploadResponse toResponse(RawscoresUpload u) {
        RawscoresUploadResponse r = new RawscoresUploadResponse();
        r.setRawscoresUploadId(u.getRawscoresUploadId());
        r.setDistrictId(u.getDistrictId());
        r.setAcademicYearId(u.getAcademicYearId());
        r.setFileName(u.getFileName());
        r.setUploadedAt(u.getUploadedAt());
        r.setUploadedBy(u.getUploadedBy());
        r.setRecordCount(u.getRecordCount());
        r.setSkippedRowCount(u.getSkippedRowCount());
        r.setUpdatedRowCount(u.getUpdatedRowCount());
        r.setStatus(u.getStatus());
        r.setErrorMessage(u.getErrorMessage());
        return r;
    }

    private static RawscoresUploadResponse failedResponse(String message) {
        RawscoresUploadResponse r = new RawscoresUploadResponse();
        r.setStatus(STATUS_FAILED);
        r.setErrorMessage(message);
        return r;
    }
}
