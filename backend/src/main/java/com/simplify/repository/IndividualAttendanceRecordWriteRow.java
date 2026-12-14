package com.simplify.repository;

import java.math.BigDecimal;

/**
 * JDBC batch write payload for {@link IndividualAttendanceRecordRepositoryCustom}.
 * {@code individualAttendanceRecordId} is set for updates, {@code null} for inserts.
 */
public record IndividualAttendanceRecordWriteRow(
        Integer individualAttendanceRecordId,
        int individualAttendanceUploadId,
        int districtId,
        int academicYearId,
        String quarterCode,
        Integer studentId,
        String localId,
        String firstName,
        String lastName,
        String middleName,
        Integer totalDaysMembership,
        Integer totalDaysAbsent,
        BigDecimal totalPia,
        String createdBy,
        String updatedBy) {
}
