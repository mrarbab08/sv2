package com.simplify.repository;

import com.simplify.entity.CCMRRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface CCMRRecordRepository extends JpaRepository<CCMRRecord, Integer>, CCMRRecordRepositoryCustom {

    void deleteByCcmrSheetUploadId(Integer ccmrSheetUploadId);

    List<CCMRRecord> findByDistrictIdAndAcademicYearIdAndCalendarMonthAndAcademyCodeIgnoreCaseOrderByLastNameAscFirstNameAscLocalIdAsc(
            Integer districtId,
            Integer academicYearId,
            String calendarMonth,
            String academyCode);

    List<CCMRRecord> findByDistrictIdAndAcademicYearIdAndCalendarMonthIgnoreCaseOrderByAcademyCodeAscLastNameAscFirstNameAscLocalIdAsc(
            Integer districtId,
            Integer academicYearId,
            String calendarMonth);

    @Query(value = """
            SELECT r.CCMRRecordId, r.LocalId, r.CalendarMonth
            FROM dbo.CCMRRecords r
            WHERE r.DistrictId = :districtId
              AND r.AcademicYearId = :academicYearId
            """, nativeQuery = true)
    List<Object[]> findRecordKeysByDistrictIdAndAcademicYearId(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId);

    /**
     * One row per academy for the month: total students, gradRate/onTrack/likely/notLikely percentages, ccmr count (CCMRMET = 1).
     */
    @Query(value = """
            SELECT
                r.AcademyCode,
                CAST(COUNT_BIG(*) AS FLOAT) AS totalStudent,
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.0
                     ELSE 100.0 * SUM(CASE WHEN r.Credits IS NOT NULL AND r.Credits >= :notLikelyCredits THEN 1 ELSE 0 END)
                          / CAST(COUNT_BIG(*) AS FLOAT)
                     END AS FLOAT) AS gradRate,
                CAST(SUM(CASE WHEN r.CCMRMET = 1 THEN 1 ELSE 0 END) AS FLOAT) AS ccmr,
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.0
                     ELSE 100.0 * SUM(CASE WHEN r.Credits IS NOT NULL AND r.Credits >= :onTrackCredits THEN 1 ELSE 0 END)
                          / CAST(COUNT_BIG(*) AS FLOAT)
                     END AS FLOAT) AS onTrack,
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.0
                     ELSE 100.0 * SUM(CASE WHEN r.Credits IS NOT NULL
                          AND r.Credits >= :likelyCreditsMin AND r.Credits <= :likelyCreditsMax THEN 1 ELSE 0 END)
                          / CAST(COUNT_BIG(*) AS FLOAT)
                     END AS FLOAT) AS likely,
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.0
                     ELSE 100.0 * SUM(CASE WHEN r.Credits IS NULL OR r.Credits < :notLikelyCredits THEN 1 ELSE 0 END)
                          / CAST(COUNT_BIG(*) AS FLOAT)
                     END AS FLOAT) AS notLikely
            FROM dbo.CCMRRecords r
            WHERE r.DistrictId = :districtId
              AND r.AcademicYearId = :academicYearId
              AND r.CalendarMonth = :calendarMonth
              AND r.AcademyCode IS NOT NULL
            GROUP BY r.AcademyCode
            ORDER BY r.AcademyCode
            """, nativeQuery = true)
    List<Object[]> findAcademyStatsByDistrictYearMonth(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("calendarMonth") String calendarMonth,
            @Param("notLikelyCredits") BigDecimal notLikelyCredits,
            @Param("onTrackCredits") BigDecimal onTrackCredits,
            @Param("likelyCreditsMin") BigDecimal likelyCreditsMin,
            @Param("likelyCreditsMax") BigDecimal likelyCreditsMax);

    /** One row per academy per month: gradRate (% with credits >= notLikelyCredits) and ccmrRate (% with CCMRMET = 1). */
    @Query(value = """
            SELECT
                r.AcademyCode,
                r.CalendarMonth,
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.0
                     ELSE 100.0 * SUM(CASE WHEN r.Credits IS NOT NULL AND r.Credits >= :notLikelyCredits THEN 1 ELSE 0 END)
                          / CAST(COUNT_BIG(*) AS FLOAT)
                     END AS FLOAT) AS gradRate,
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.0
                     ELSE 100.0 * SUM(CASE WHEN r.CCMRMET = 1 THEN 1 ELSE 0 END)
                          / CAST(COUNT_BIG(*) AS FLOAT)
                     END AS FLOAT) AS ccmrRate
            FROM dbo.CCMRRecords r
            WHERE r.DistrictId = :districtId
              AND r.AcademicYearId = :academicYearId
              AND r.AcademyCode IS NOT NULL
            GROUP BY r.AcademyCode, r.CalendarMonth
            ORDER BY r.AcademyCode, r.CalendarMonth
            """, nativeQuery = true)
    List<Object[]> findAcademyGradRateByDistrictYearAllMonths(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("notLikelyCredits") BigDecimal notLikelyCredits);

    /** One row per month for the district/year: gradeRate and ccmrRate (%). */
    @Query(value = """
            SELECT
                r.CalendarMonth,
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.0
                     ELSE 100.0 * SUM(CASE WHEN r.Credits IS NOT NULL AND r.Credits >= :notLikelyCredits THEN 1 ELSE 0 END)
                          / CAST(COUNT_BIG(*) AS FLOAT)
                     END AS FLOAT) AS gradeRate,
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.0
                     ELSE 100.0 * SUM(CASE WHEN r.CCMRMET = 1 THEN 1 ELSE 0 END)
                          / CAST(COUNT_BIG(*) AS FLOAT)
                     END AS FLOAT) AS ccmrRate
            FROM dbo.CCMRRecords r
            WHERE r.DistrictId = :districtId
              AND r.AcademicYearId = :academicYearId
            GROUP BY r.CalendarMonth
            """, nativeQuery = true)
    List<Object[]> findDistrictMonthlyRatesByDistrictYear(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("notLikelyCredits") BigDecimal notLikelyCredits);

    @Query(value = """
            SELECT
                r.CalendarMonth,
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.0
                     ELSE 100.0 * SUM(CASE WHEN r.Credits IS NOT NULL AND r.Credits >= :notLikelyCredits THEN 1 ELSE 0 END)
                          / CAST(COUNT_BIG(*) AS FLOAT)
                     END AS FLOAT) AS gradeRate,
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.0
                     ELSE 100.0 * SUM(CASE WHEN r.CCMRMET = 1 THEN 1 ELSE 0 END)
                          / CAST(COUNT_BIG(*) AS FLOAT)
                     END AS FLOAT) AS ccmrRate
            FROM dbo.CCMRRecords r
            WHERE r.DistrictId = :districtId
              AND r.AcademicYearId = :academicYearId
              AND r.CalendarMonth = :calendarMonth
            GROUP BY r.CalendarMonth
            """, nativeQuery = true)
    List<Object[]> findDistrictMonthlyRatesByDistrictYearAndMonth(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("calendarMonth") String calendarMonth,
            @Param("notLikelyCredits") BigDecimal notLikelyCredits);

    @Query(value = """
            SELECT DISTINCT r.CalendarMonth
            FROM dbo.CCMRRecords r
            WHERE r.DistrictId = :districtId
              AND r.AcademicYearId = :academicYearId
            """, nativeQuery = true)
    List<String> findDistinctCalendarMonthsByDistrictYear(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId);

    /** Single-row district graduationRate and ccmrRate for one CCMR month tab. */
    @Query(value = """
            SELECT
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.0
                     ELSE 100.0 * SUM(CASE WHEN r.Credits IS NOT NULL AND r.Credits >= :notLikelyCredits THEN 1 ELSE 0 END)
                          / CAST(COUNT_BIG(*) AS FLOAT)
                     END AS FLOAT) AS graduationRate,
                CAST(CASE WHEN COUNT_BIG(*) = 0 THEN 0.0
                     ELSE 100.0 * SUM(CASE WHEN r.CCMRMET = 1 THEN 1 ELSE 0 END)
                          / CAST(COUNT_BIG(*) AS FLOAT)
                     END AS FLOAT) AS ccmrRate
            FROM dbo.CCMRRecords r
            WHERE r.DistrictId = :districtId
              AND r.AcademicYearId = :academicYearId
              AND r.CalendarMonth = :calendarMonth
              AND (:campusCode IS NULL OR EXISTS (
                    SELECT 1
                    FROM dbo.Students s
                    INNER JOIN dbo.Campuses c ON c.CampusId = s.CampusId
                    WHERE s.LocalId = r.LocalId
                      AND c.DistrictId = r.DistrictId
                      AND c.CampusCode = :campusCode))
            """, nativeQuery = true)
    List<Object[]> findDistrictOverallRatesByDistrictYearAndMonth(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("calendarMonth") String calendarMonth,
            @Param("notLikelyCredits") BigDecimal notLikelyCredits,
            @Param("campusCode") String campusCode);
}
