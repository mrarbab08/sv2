package com.simplify.repository;

import com.simplify.entity.IndividualAttendanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface IndividualAttendanceRecordRepository
        extends JpaRepository<IndividualAttendanceRecord, Integer>, IndividualAttendanceRecordRepositoryCustom {

    void deleteByIndividualAttendanceUploadId(Integer individualAttendanceUploadId);

    List<IndividualAttendanceRecord> findByDistrictIdAndAcademicYearIdAndQuarterCodeAndLocalIdIn(
            Integer districtId,
            Integer academicYearId,
            String quarterCode,
            List<String> localIds);

    /** Lightweight lookup for upsert: record id + LocalId for district/year/quarter. */
    @Query(value = """
            SELECT r.IndividualAttendanceRecordId, r.LocalId
            FROM dbo.IndividualAttendanceRecords r
            WHERE r.DistrictId = :districtId
              AND r.AcademicYearId = :academicYearId
              AND r.QuarterCode = :quarterCode
              AND r.LocalId IN (:localIds)
            """, nativeQuery = true)
    List<Object[]> findRecordIdsByDistrictYearQuarterAndLocalIdIn(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("localIds") List<String> localIds);

    /**
     * One row: total students (with PIA data), then red/yellow/green as % of that total for one quarter
     * ({@code TotalPIA} per student; red &lt; 90, yellow 90–95, green &gt; 95).
     */
    @Query(value = """
            SELECT
                CAST(COUNT_BIG(*) AS BIGINT),
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.00
                     ELSE ROUND(100.0 * SUM(CASE WHEN av.pia < 90 THEN 1 ELSE 0 END) / CAST(COUNT_BIG(*) AS FLOAT), 2)
                     END AS DECIMAL(9, 2)),
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.00
                     ELSE ROUND(100.0 * SUM(CASE WHEN av.pia >= 90 AND av.pia <= 95 THEN 1 ELSE 0 END) / CAST(COUNT_BIG(*) AS FLOAT), 2)
                     END AS DECIMAL(9, 2)),
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.00
                     ELSE ROUND(100.0 * SUM(CASE WHEN av.pia > 95 THEN 1 ELSE 0 END) / CAST(COUNT_BIG(*) AS FLOAT), 2)
                     END AS DECIMAL(9, 2))
            FROM (
                SELECT CAST(r.TotalPIA AS DECIMAL(18, 4)) AS pia
                FROM dbo.IndividualAttendanceRecords r
                INNER JOIN dbo.Students s ON s.StudentId = r.StudentId
                INNER JOIN dbo.Campuses cp ON cp.CampusId = s.CampusId AND cp.DistrictId = :districtId
                WHERE r.DistrictId = :districtId
                  AND r.AcademicYearId = :academicYearId
                  AND LTRIM(RTRIM(r.QuarterCode)) COLLATE Latin1_General_CI_AI
                      = LTRIM(RTRIM(:quarterCode)) COLLATE Latin1_General_CI_AI
                  AND r.StudentId IS NOT NULL
                  AND r.TotalPIA IS NOT NULL
                  AND (:campusId IS NULL OR cp.CampusId = :campusId)
            ) AS av
            """, nativeQuery = true)
    List<Object[]> findStudentAttendanceScorePercentagesByQuarter(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("campusId") Integer campusId);

    /**
     * One row per campus for one quarter: same red/yellow/green % logic as district rollup,
     * scoped by each student’s {@code Students.CampusId} ({@code TotalPIA} for that quarter).
     */
    @Query(value = """
            SELECT
                c.CampusId,
                c.CampusCode,
                c.CampusName,
                CAST(COUNT_BIG(*) AS BIGINT),
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.00
                     ELSE ROUND(100.0 * SUM(CASE WHEN x.pia < 90 THEN 1 ELSE 0 END) / CAST(COUNT_BIG(*) AS FLOAT), 2)
                     END AS DECIMAL(9, 2)),
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.00
                     ELSE ROUND(100.0 * SUM(CASE WHEN x.pia >= 90 AND x.pia <= 95 THEN 1 ELSE 0 END) / CAST(COUNT_BIG(*) AS FLOAT), 2)
                     END AS DECIMAL(9, 2)),
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.00
                     ELSE ROUND(100.0 * SUM(CASE WHEN x.pia > 95 THEN 1 ELSE 0 END) / CAST(COUNT_BIG(*) AS FLOAT), 2)
                     END AS DECIMAL(9, 2))
            FROM (
                SELECT s.CampusId, CAST(r.TotalPIA AS DECIMAL(18, 4)) AS pia
                FROM dbo.IndividualAttendanceRecords r
                INNER JOIN dbo.Students s ON s.StudentId = r.StudentId
                INNER JOIN dbo.Campuses cp ON cp.CampusId = s.CampusId AND cp.DistrictId = :districtId
                WHERE r.DistrictId = :districtId
                  AND r.AcademicYearId = :academicYearId
                  AND LTRIM(RTRIM(r.QuarterCode)) COLLATE Latin1_General_CI_AI
                      = LTRIM(RTRIM(:quarterCode)) COLLATE Latin1_General_CI_AI
                  AND r.StudentId IS NOT NULL
                  AND r.TotalPIA IS NOT NULL
                  AND (:campusId IS NULL OR cp.CampusId = :campusId)
            ) AS x
            INNER JOIN dbo.Campuses c ON c.CampusId = x.CampusId
            GROUP BY c.CampusId, c.CampusCode, c.CampusName
            ORDER BY c.CampusCode
            """, nativeQuery = true)
    List<Object[]> findStudentAttendanceScorePercentagesByCampusAndQuarter(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("campusId") Integer campusId);

    @Query(value = """
            SELECT *
            FROM dbo.IndividualAttendanceRecords r
            WHERE r.DistrictId = :districtId
              AND r.AcademicYearId = :academicYearId
              AND LTRIM(RTRIM(r.QuarterCode)) COLLATE Latin1_General_CI_AI
                  = LTRIM(RTRIM(:quarterCode)) COLLATE Latin1_General_CI_AI
              AND ((:piaMin IS NULL AND :piaMax IS NULL)
                   OR (r.TotalPIA IS NOT NULL
                       AND (:piaMin IS NULL OR r.TotalPIA >= :piaMin)
                       AND (:piaMax IS NULL OR r.TotalPIA <= :piaMax)))
              AND (:campusCode IS NULL OR EXISTS (
                  SELECT 1
                  FROM dbo.Students s
                  INNER JOIN dbo.Campuses c ON c.CampusId = s.CampusId AND c.DistrictId = r.DistrictId
                  WHERE s.StudentId = r.StudentId
                    AND LOWER(LTRIM(RTRIM(c.CampusCode))) = LOWER(LTRIM(RTRIM(:campusCode)))
              ))
            ORDER BY r.LastName ASC, r.FirstName ASC, r.LocalId ASC
            """, nativeQuery = true)
    List<IndividualAttendanceRecord> findByDistrictYearQuarterAndPiaRangeOrderByName(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("campusCode") String campusCode,
            @Param("piaMin") BigDecimal piaMin,
            @Param("piaMax") BigDecimal piaMax);
}
