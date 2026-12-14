package com.simplify.repository;

import com.simplify.entity.CampusDailyAttendance;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface CampusDailyAttendanceRepository extends JpaRepository<CampusDailyAttendance, Integer>, CampusDailyAttendanceRepositoryCustom {

    void deleteByCampusAttendanceUploadId(Integer campusAttendanceUploadId);

    @Query("SELECT d FROM CampusDailyAttendance d WHERE d.districtId = :districtId AND d.academicYearId = :academicYearId "
            + "AND d.attendanceDate IN :dates")
    List<CampusDailyAttendance> findByDistrictIdAndAcademicYearIdAndAttendanceDateIn(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("dates") Collection<LocalDate> dates);

    /**
     * Distinct attendance dates in the inclusive range, newest first. Use {@link Pageable} (e.g. size 3)
     * to take the latest N dates that actually have rows.
     */
    @Query("SELECT DISTINCT d.attendanceDate FROM CampusDailyAttendance d "
            + "WHERE d.districtId = :districtId AND d.academicYearId = :academicYearId "
            + "AND d.attendanceDate >= :fromDate AND d.attendanceDate <= :toDate "
            + "ORDER BY d.attendanceDate DESC")
    List<LocalDate> findDistinctAttendanceDatesInRangeOrderByDateDesc(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            Pageable pageable);

    /**
     * Up to three rows for district and academic year where {@code MONTH(AttendanceDate)} equals {@code calendarMonth}
     * (1–12; calendar year is not filtered), with non-null {@code CampusADA}, lowest {@code CampusADA} first.
     */
    @Query(value = """
            SELECT TOP (3) *
            FROM dbo.CampusDailyAttendance
            WHERE DistrictId = :districtId
              AND AcademicYearId = :academicYearId
              AND MONTH(AttendanceDate) = :calendarMonth
              AND CampusADA IS NOT NULL
            ORDER BY CampusADA ASC, AttendanceDate DESC, CampusCode ASC
            """, nativeQuery = true)
    List<CampusDailyAttendance> findByDistrictYearAndCalendarMonthOrderByLowestCampusAda(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("calendarMonth") int calendarMonth);

    /**
     * Same as {@link #findByDistrictYearAndCalendarMonthOrderByLowestCampusAda} but restricted to one campus code
     * (case-insensitive, trimmed).
     */
    @Query(value = """
            SELECT TOP (3) *
            FROM dbo.CampusDailyAttendance
            WHERE DistrictId = :districtId
              AND AcademicYearId = :academicYearId
              AND MONTH(AttendanceDate) = :calendarMonth
              AND CampusADA IS NOT NULL
              AND LOWER(LTRIM(RTRIM(CampusCode))) = LOWER(LTRIM(RTRIM(:campusCode)))
            ORDER BY CampusADA ASC, AttendanceDate DESC, CampusCode ASC
            """, nativeQuery = true)
    List<CampusDailyAttendance> findByDistrictYearAndCalendarMonthAndCampusCodeOrderByLowestCampusAda(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("calendarMonth") int calendarMonth,
            @Param("campusCode") String campusCode);

    /**
     * Returns distinct (campusCode, attendanceDate) pairs already stored for this district and year,
     * restricted to the given campus codes and dates (avoids loading the whole table).
     */
    @Query("SELECT DISTINCT d.campusCode, d.attendanceDate FROM CampusDailyAttendance d "
            + "WHERE d.districtId = :districtId AND d.academicYearId = :academicYearId "
            + "AND d.campusCode IN :campusCodes AND d.attendanceDate IN :dates")
    List<Object[]> findDistinctCampusCodeAndAttendanceDateByDistrictYearAndCodesAndDates(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("campusCodes") Collection<String> campusCodes,
            @Param("dates") Collection<LocalDate> dates);

    /**
     * Per calendar month within the academic year window: sum of EstimatedMissed, average of CampusADA.
     * Rows: [year, month, sumEstimatedMissed, avgCampusAda].
     */
    @Query(value = """
            SELECT YEAR(d.AttendanceDate) AS statYear,
                   MONTH(d.AttendanceDate) AS statMonth,
                   COALESCE(SUM(d.EstimatedMissed), 0) AS sumEstimatedMissed,
                   AVG(CAST(d.CampusADA AS FLOAT)) AS avgCampusAda
            FROM dbo.CampusDailyAttendance d
            WHERE d.DistrictId = :districtId
              AND d.AcademicYearId = :academicYearId
              AND d.AttendanceDate >= :startDate
              AND d.AttendanceDate <= :endDate
              AND (:campusCode IS NULL
                   OR LOWER(LTRIM(RTRIM(d.CampusCode))) = LOWER(LTRIM(RTRIM(:campusCode))))
            GROUP BY YEAR(d.AttendanceDate), MONTH(d.AttendanceDate)
            ORDER BY YEAR(d.AttendanceDate), MONTH(d.AttendanceDate)
            """, nativeQuery = true)
    List<Object[]> summarizeFinanceAndAdaByMonth(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("campusCode") String campusCode);

    /**
     * Per campus code: sum of AbsentCount, sum of EstimatedMissed, average CampusADA.
     * Rows: [campusCode, sumAbsentCount, sumEstimatedMissed, avgCampusAda].
     */
    @Query(value = """
            SELECT d.CampusCode AS campusCode,
                   COALESCE(SUM(d.AbsentCount), 0) AS sumAbsentCount,
                   COALESCE(SUM(d.EstimatedMissed), 0) AS sumEstimatedMissed,
                   AVG(CAST(d.CampusADA AS FLOAT)) AS avgCampusAda
            FROM dbo.CampusDailyAttendance d
            WHERE d.DistrictId = :districtId
              AND d.AcademicYearId = :academicYearId
              AND d.AttendanceDate >= :startDate
              AND d.AttendanceDate <= :endDate
              AND (:campusCode IS NULL
                   OR LOWER(LTRIM(RTRIM(d.CampusCode))) = LOWER(LTRIM(RTRIM(:campusCode))))
            GROUP BY d.CampusCode
            ORDER BY d.CampusCode
            """, nativeQuery = true)
    List<Object[]> summarizeAbsentFinanceAndAdaByCampus(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("campusCode") String campusCode);

    /**
     * Per campus category and calendar month: average {@code CampusADA} across matching daily rows.
     * Joins {@code Campuses} on district + campus code (case-insensitive, trimmed) to resolve category.
     * Rows: [categoryName, statYear, statMonth, avgCampusAda].
     */
    @Query(value = """
            SELECT MAX(LTRIM(RTRIM(cc.CategoryName))) AS categoryName,
                   YEAR(d.AttendanceDate) AS statYear,
                   MONTH(d.AttendanceDate) AS statMonth,
                   AVG(CAST(d.CampusADA AS FLOAT)) AS avgCampusAda
            FROM dbo.CampusDailyAttendance d
            INNER JOIN dbo.Campuses c
                ON c.DistrictId = d.DistrictId
                AND LOWER(LTRIM(RTRIM(c.CampusCode))) = LOWER(LTRIM(RTRIM(d.CampusCode)))
            INNER JOIN dbo.CampusCategories cc ON cc.CampusCategoryId = c.CampusCategoryId
            WHERE d.DistrictId = :districtId
              AND d.AcademicYearId = :academicYearId
              AND d.AttendanceDate >= :startDate
              AND d.AttendanceDate <= :endDate
              AND (:campusCode IS NULL
                   OR LOWER(LTRIM(RTRIM(c.CampusCode))) = LOWER(LTRIM(RTRIM(:campusCode))))
              AND LTRIM(RTRIM(cc.CategoryName)) IS NOT NULL
              AND LTRIM(RTRIM(cc.CategoryName)) <> ''
            GROUP BY cc.CampusCategoryId, YEAR(d.AttendanceDate), MONTH(d.AttendanceDate)
            ORDER BY MAX(LTRIM(RTRIM(cc.CategoryName))), YEAR(d.AttendanceDate), MONTH(d.AttendanceDate)
            """, nativeQuery = true)
    List<Object[]> summarizeAverageAdaByCampusCategoryAndMonth(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("campusCode") String campusCode);

    /**
     * Single row for the district and academic year window:
     * [noStudentAbsents, avgCampusAdaAllRows, totalStudents].
     * {@code noStudentAbsents} = average of {@code AbsentCount}; {@code totalStudents} = average of {@code Enrollment}.
     */
    @Query(value = """
            SELECT COALESCE(AVG(CAST(d.AbsentCount AS FLOAT)), 0) AS noStudentAbsents,
                   AVG(CAST(d.CampusADA AS FLOAT)) AS avgCampusAdaAll,
                   COALESCE(AVG(CAST(d.Enrollment AS FLOAT)), 0) AS totalStudents
            FROM dbo.CampusDailyAttendance d
            WHERE d.DistrictId = :districtId
              AND d.AcademicYearId = :academicYearId
              AND d.AttendanceDate >= :startDate
              AND d.AttendanceDate <= :endDate
              AND (:campusCode IS NULL
                   OR LOWER(LTRIM(RTRIM(d.CampusCode))) = LOWER(LTRIM(RTRIM(:campusCode))))
            """, nativeQuery = true)
    List<Object[]> summarizeDistrictWideRollups(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("campusCode") String campusCode);

    @Query(value = """
            SELECT *
            FROM dbo.CampusDailyAttendance
            WHERE DistrictId = :districtId
              AND AcademicYearId = :academicYearId
              AND LOWER(LTRIM(RTRIM(CampusCode))) = LOWER(LTRIM(RTRIM(:campusCode)))
            ORDER BY AttendanceDate ASC
            """, nativeQuery = true)
    List<CampusDailyAttendance> findByDistrictYearAndCampusCodeOrderByAttendanceDateAsc(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("campusCode") String campusCode);
}
