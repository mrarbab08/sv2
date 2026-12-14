package com.simplify.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * JDBC batch write payload for {@link TeacherAssessmentRecordRepositoryCustom}.
 * {@code teacherAssessmentRecordId} is set for updates, {@code null} for inserts.
 */
public record TeacherAssessmentRecordWriteRow(
        Integer teacherAssessmentRecordId,
        int teacherAssessmentUploadId,
        int districtId,
        Integer academicYearId,
        String evaluationId,
        String teacherIdExternal,
        String teacherFirstName,
        String teacherLastName,
        String subjects,
        String grade,
        LocalDate evaluationDate,
        String appraiserFirstName,
        String appraiserLastName,
        String appraiserTitle,
        String campusCode,
        BigDecimal walkthrough1Score,
        BigDecimal walkthrough2Score,
        BigDecimal walkthrough3Score,
        BigDecimal observation1Score,
        BigDecimal observation2Score,
        BigDecimal summativeScore,
        BigDecimal averageScore,
        String createdBy,
        String updatedBy) {
}
