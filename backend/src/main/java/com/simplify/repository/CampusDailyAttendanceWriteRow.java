package com.simplify.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

/** JDBC batch insert payload for {@link CampusDailyAttendanceRepositoryCustom}. */
public record CampusDailyAttendanceWriteRow(
        int campusAttendanceUploadId,
        int districtId,
        Integer academicYearId,
        String campusCode,
        LocalDate attendanceDate,
        String dayOfWeek,
        BigDecimal campusAda,
        Integer enrollment,
        Integer absentCount,
        BigDecimal estimatedMissed,
        Integer absGoal,
        Integer studentsAbsent,
        String createdBy,
        String updatedBy) {
}
