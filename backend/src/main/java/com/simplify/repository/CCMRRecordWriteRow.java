package com.simplify.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * JDBC batch write payload for {@link CCMRRecordRepositoryCustom}.
 * {@code ccmrRecordId} is set for updates, {@code null} for inserts.
 */
public record CCMRRecordWriteRow(
        Integer ccmrRecordId,
        int ccmrSheetUploadId,
        int districtId,
        int academicYearId,
        String calendarMonth,
        String localId,
        String firstName,
        String lastName,
        LocalDate dateEntered,
        String academyCode,
        BigDecimal credits,
        Boolean ccmrMet,
        String planA,
        String planB,
        String createdBy,
        String updatedBy) {
}
