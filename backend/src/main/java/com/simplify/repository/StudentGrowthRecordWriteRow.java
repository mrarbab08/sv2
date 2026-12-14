package com.simplify.repository;

import java.math.BigDecimal;

/**
 * JDBC batch write payload for {@link StudentGrowthRecordRepositoryCustom}.
 * {@code studentGrowthRecordId} is set for updates, {@code null} for inserts.
 */
public record StudentGrowthRecordWriteRow(
        Integer studentGrowthRecordId,
        int growthSheetUploadId,
        int academicYearId,
        String quarterCode,
        String localId,
        int districtId,
        String campusCode,
        String gradeCode,
        String subjectCode,
        String teacherId,
        String testLang,
        BigDecimal staar,
        Integer staarPerLevel,
        BigDecimal quarterScore,
        Integer quarterPerLevel,
        Integer app,
        Integer meets,
        Integer masters,
        BigDecimal cs,
        Integer delta,
        BigDecimal growth,
        BigDecimal hb1416,
        BigDecimal hb1416Delta,
        BigDecimal totalGrowthForQuarter) {
}
