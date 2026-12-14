package com.simplify.repository;

import com.simplify.entity.StudentGrowthRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface StudentGrowthRecordRepository extends JpaRepository<StudentGrowthRecord, Integer>, StudentGrowthRecordRepositoryCustom {

    String STUDENT_GROWTH_RECORD_LIST_JOINS = """
                    INNER JOIN dbo.Campuses c
                        ON c.DistrictId = sgr.DistrictId
                       AND LTRIM(RTRIM(c.CampusCode)) COLLATE Latin1_General_CI_AI
                           = LTRIM(RTRIM(sgr.CampusCode)) COLLATE Latin1_General_CI_AI
                    LEFT JOIN dbo.Students s
                        ON s.CampusId = c.CampusId
                       AND s.LocalId = sgr.LocalId
            """;

    String STUDENT_GROWTH_RECORD_LIST_FILTERS = """
                      AND (:campusCode IS NULL OR :campusCode = ''
                           OR LTRIM(RTRIM(sgr.CampusCode)) COLLATE Latin1_General_CI_AI
                               = LTRIM(RTRIM(:campusCode)) COLLATE Latin1_General_CI_AI)
                      AND (:gradeCode IS NULL OR :gradeCode = ''
                           OR LTRIM(RTRIM(sgr.GradeCode)) COLLATE Latin1_General_CI_AI
                               = LTRIM(RTRIM(:gradeCode)) COLLATE Latin1_General_CI_AI)
                      AND (:subjectCode IS NULL OR :subjectCode = ''
                           OR LTRIM(RTRIM(sgr.SubjectCode)) COLLATE Latin1_General_CI_AI
                               = LTRIM(RTRIM(:subjectCode)) COLLATE Latin1_General_CI_AI)
                      AND (:teacherId IS NULL OR :teacherId = ''
                           OR LTRIM(RTRIM(sgr.TeacherId)) COLLATE Latin1_General_CI_AI
                               = LTRIM(RTRIM(:teacherId)) COLLATE Latin1_General_CI_AI)
                      AND (:specialEducation IS NULL OR s.SpecialEdIndicator = :specialEducation)
                      AND (:economicDisadvantage IS NULL OR s.EconomicDisadvantage = :economicDisadvantage)
                      AND (:emergentBilingual IS NULL OR :emergentBilingual = ''
                           OR s.EmergentBilingual = :emergentBilingual)
                      AND (:ethnicity IS NULL OR :ethnicity = ''
                           OR s.Ethnicity = :ethnicity)
                      AND (:testLanguage IS NULL OR :testLanguage = ''
                           OR sgr.TestLang = :testLanguage)
            """;

    String STUDENT_GROWTH_RECORD_TEACHER_SCOPE_FILTERS = """
                      AND LTRIM(RTRIM(sgr.CampusCode)) COLLATE Latin1_General_CI_AI
                          = LTRIM(RTRIM(:campusCode)) COLLATE Latin1_General_CI_AI
                      AND sgr.TeacherId = (
                            SELECT t.TeacherIdExternal FROM dbo.Teachers t WHERE t.TeacherId = :teacherId)
            """;

    String STUDENT_GROWTH_RECORD_TEACHER_OPTIONAL_FILTERS = """
                      AND (:filterGradeCodes = 0 OR sgr.GradeCode IN (:gradeCodes))
                      AND (:filterSubjectCodes = 0 OR sgr.SubjectCode IN (:subjectCodes))
                      AND (:specialEducation IS NULL OR s.SpecialEdIndicator = :specialEducation)
                      AND (:economicDisadvantage IS NULL OR s.EconomicDisadvantage = :economicDisadvantage)
                      AND (:emergentBilingual IS NULL OR :emergentBilingual = ''
                           OR s.EmergentBilingual = :emergentBilingual)
                      AND (:ethnicity IS NULL OR :ethnicity = ''
                           OR s.Ethnicity = :ethnicity)
                      AND (:testLanguage IS NULL OR :testLanguage = ''
                           OR sgr.TestLang = :testLanguage)
            """;

    List<StudentGrowthRecord> findByGrowthSheetUploadId(Integer growthSheetUploadId);

    List<StudentGrowthRecord> findAllByDistrictIdAndAcademicYearIdAndQuarterCodeAndLocalIdIn(
            Integer districtId, Integer academicYearId, String quarterCode, Collection<String> localIds);

    @Query(
            value = """
                    SELECT sgr.* FROM dbo.StudentGrowthRecords sgr
            """ + STUDENT_GROWTH_RECORD_LIST_JOINS + """
                    WHERE sgr.DistrictId = :districtId
                      AND sgr.AcademicYearId = :academicYearId
                      AND LTRIM(RTRIM(sgr.QuarterCode)) COLLATE Latin1_General_CI_AI
                          = LTRIM(RTRIM(:quarterCode)) COLLATE Latin1_General_CI_AI
            """ + STUDENT_GROWTH_RECORD_LIST_FILTERS + """
                    ORDER BY sgr.StudentGrowthRecordId ASC
                    OFFSET :offset ROWS FETCH NEXT :lim ROWS ONLY
                    """,
            nativeQuery = true)
    List<StudentGrowthRecord> findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("campusCode") String campusCode,
            @Param("gradeCode") String gradeCode,
            @Param("subjectCode") String subjectCode,
            @Param("teacherId") String teacherId,
            @Param("specialEducation") Boolean specialEducation,
            @Param("economicDisadvantage") Boolean economicDisadvantage,
            @Param("emergentBilingual") String emergentBilingual,
            @Param("ethnicity") String ethnicity,
            @Param("testLanguage") String testLanguage,
            @Param("offset") int offset,
            @Param("lim") int limit);

    @Query(
            value = """
                    SELECT COUNT(*) FROM dbo.StudentGrowthRecords sgr
            """ + STUDENT_GROWTH_RECORD_LIST_JOINS + """
                    WHERE sgr.DistrictId = :districtId
                      AND sgr.AcademicYearId = :academicYearId
                      AND LTRIM(RTRIM(sgr.QuarterCode)) COLLATE Latin1_General_CI_AI
                          = LTRIM(RTRIM(:quarterCode)) COLLATE Latin1_General_CI_AI
            """ + STUDENT_GROWTH_RECORD_LIST_FILTERS,
            nativeQuery = true)
    long countByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("campusCode") String campusCode,
            @Param("gradeCode") String gradeCode,
            @Param("subjectCode") String subjectCode,
            @Param("teacherId") String teacherId,
            @Param("specialEducation") Boolean specialEducation,
            @Param("economicDisadvantage") Boolean economicDisadvantage,
            @Param("emergentBilingual") String emergentBilingual,
            @Param("ethnicity") String ethnicity,
            @Param("testLanguage") String testLanguage);

    @Query(
            value = """
                    SELECT sgr.* FROM dbo.StudentGrowthRecords sgr
            """ + STUDENT_GROWTH_RECORD_LIST_JOINS + """
                    WHERE sgr.DistrictId = :districtId
                      AND sgr.AcademicYearId = :academicYearId
                      AND LTRIM(RTRIM(sgr.QuarterCode)) COLLATE Latin1_General_CI_AI
                          = LTRIM(RTRIM(:quarterCode)) COLLATE Latin1_General_CI_AI
            """ + STUDENT_GROWTH_RECORD_TEACHER_SCOPE_FILTERS + STUDENT_GROWTH_RECORD_TEACHER_OPTIONAL_FILTERS + """
                    ORDER BY sgr.StudentGrowthRecordId ASC
                    """,
            nativeQuery = true)
    List<StudentGrowthRecord> findAllByDistrictYearQuarterCampusAndTeacher(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("campusCode") String campusCode,
            @Param("teacherId") Integer teacherId,
            @Param("filterGradeCodes") int filterGradeCodes,
            @Param("gradeCodes") List<String> gradeCodes,
            @Param("filterSubjectCodes") int filterSubjectCodes,
            @Param("subjectCodes") List<String> subjectCodes,
            @Param("specialEducation") Boolean specialEducation,
            @Param("economicDisadvantage") Boolean economicDisadvantage,
            @Param("emergentBilingual") String emergentBilingual,
            @Param("ethnicity") String ethnicity,
            @Param("testLanguage") String testLanguage);

    /** StudentGrowthRecordId, studentName, teacherName for list response enrichment. */
    @Query(value = """
            SELECT
                sgr.StudentGrowthRecordId,
                COALESCE(s.LastName + N', ' + s.FirstName, sgr.LocalId) AS studentName,
                COALESCE(NULLIF(LTRIM(RTRIM(t.LastName + N', ' + t.FirstName)), N''), sgr.TeacherId) AS teacherName
            FROM dbo.StudentGrowthRecords sgr
            INNER JOIN dbo.Campuses c
                ON c.DistrictId = sgr.DistrictId
               AND LTRIM(RTRIM(c.CampusCode)) COLLATE Latin1_General_CI_AI
                   = LTRIM(RTRIM(sgr.CampusCode)) COLLATE Latin1_General_CI_AI
            LEFT JOIN dbo.Students s
                ON s.CampusId = c.CampusId
               AND s.LocalId = sgr.LocalId
            LEFT JOIN dbo.Teachers t
                ON t.TeacherIdExternal = sgr.TeacherId
            WHERE sgr.StudentGrowthRecordId IN (:recordIds)
            """, nativeQuery = true)
    List<Object[]> findDisplayNamesByStudentGrowthRecordIdIn(@Param("recordIds") Collection<Integer> recordIds);

    /** LocalId, CampusCode, SubjectCode, TestLang, QuarterCode, QuarterScore for year-wide progression. */
    @Query(value = """
            SELECT
                sgr.LocalId,
                sgr.CampusCode,
                sgr.SubjectCode,
                sgr.TestLang,
                sgr.QuarterCode,
                sgr.QuarterScore
            FROM dbo.StudentGrowthRecords sgr
            WHERE sgr.DistrictId = :districtId
              AND sgr.AcademicYearId = :academicYearId
              AND sgr.LocalId IN (:localIds)
            """, nativeQuery = true)
    List<Object[]> findQuarterScoresByDistrictYearAndLocalIdIn(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("localIds") Collection<String> localIds);

    /** LocalId, GradeCode, SubjectCode, CampusCode, TeacherId (MIN when multiple TestLang rows). */
    @Query(value = """
            SELECT sgr.LocalId, sgr.GradeCode, sgr.SubjectCode, sgr.CampusCode, MIN(sgr.TeacherId) AS TeacherId
            FROM dbo.StudentGrowthRecords sgr
            WHERE sgr.DistrictId = :districtId
              AND sgr.AcademicYearId = :academicYearId
              AND sgr.QuarterCode = :quarterCode
              AND sgr.LocalId IN (:localIds)
            GROUP BY sgr.LocalId, sgr.GradeCode, sgr.SubjectCode, sgr.CampusCode
            """, nativeQuery = true)
    List<Object[]> findTeacherRosterByDistrictYearQuarterAndLocalIdIn(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("localIds") Collection<String> localIds);

    /** Distinct teachers (dbo.Teachers.TeacherId + display name) for a class scope from growth roster. */
    @Query(value = """
            SELECT
                MAX(t.TeacherId) AS teacherId,
                sgr.TeacherId AS teacherIdExternal,
                COALESCE(MAX(t.FirstName), N'') AS firstName,
                COALESCE(MAX(t.LastName), N'') AS lastName
            FROM dbo.StudentGrowthRecords sgr
            LEFT JOIN dbo.Teachers t
                ON t.TeacherIdExternal = sgr.TeacherId
               AND t.IsActive = 1
            WHERE sgr.DistrictId = :districtId
              AND sgr.AcademicYearId = :academicYearId
              AND LTRIM(RTRIM(sgr.CampusCode)) COLLATE Latin1_General_CI_AI = LTRIM(RTRIM(:campusCode)) COLLATE Latin1_General_CI_AI
              AND (:gradeCode IS NULL OR LTRIM(RTRIM(sgr.GradeCode)) COLLATE Latin1_General_CI_AI
                  = LTRIM(RTRIM(:gradeCode)) COLLATE Latin1_General_CI_AI)
              AND (:subjectCode IS NULL OR LTRIM(RTRIM(sgr.SubjectCode)) COLLATE Latin1_General_CI_AI
                  = LTRIM(RTRIM(:subjectCode)) COLLATE Latin1_General_CI_AI)
              AND sgr.TeacherId IS NOT NULL
              AND LTRIM(RTRIM(sgr.TeacherId)) <> N''
              AND (:quarterCode IS NULL OR LTRIM(RTRIM(sgr.QuarterCode)) COLLATE Latin1_General_CI_AI
                  = LTRIM(RTRIM(:quarterCode)) COLLATE Latin1_General_CI_AI)
            GROUP BY sgr.TeacherId
            ORDER BY COALESCE(MAX(t.LastName), sgr.TeacherId) ASC, COALESCE(MAX(t.FirstName), N'') ASC
            """, nativeQuery = true)
    List<Object[]> findTeacherSummariesByScope(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("campusCode") String campusCode,
            @Param("gradeCode") String gradeCode,
            @Param("subjectCode") String subjectCode,
            @Param("quarterCode") String quarterCode);

    /** Distinct teachers at a campus (all years/quarters) from growth roster. */
    @Query(value = """
            SELECT
                MAX(t.TeacherId) AS teacherId,
                sgr.TeacherId AS teacherIdExternal,
                COALESCE(MAX(t.FirstName), N'') AS firstName,
                COALESCE(MAX(t.LastName), N'') AS lastName
            FROM dbo.StudentGrowthRecords sgr
            LEFT JOIN dbo.Teachers t
                ON t.TeacherIdExternal = sgr.TeacherId
               AND t.IsActive = 1
            WHERE sgr.DistrictId = :districtId
              AND LTRIM(RTRIM(sgr.CampusCode)) COLLATE Latin1_General_CI_AI = LTRIM(RTRIM(:campusCode)) COLLATE Latin1_General_CI_AI
              AND sgr.TeacherId IS NOT NULL
              AND LTRIM(RTRIM(sgr.TeacherId)) <> N''
            GROUP BY sgr.TeacherId
            ORDER BY COALESCE(MAX(t.LastName), sgr.TeacherId) ASC, COALESCE(MAX(t.FirstName), N'') ASC
            """, nativeQuery = true)
    List<Object[]> findTeacherSummariesByCampus(
            @Param("districtId") Integer districtId,
            @Param("campusCode") String campusCode);

    long countByGrowthSheetUploadId(Integer growthSheetUploadId);

    void deleteByGrowthSheetUploadId(Integer growthSheetUploadId);

    /**
     * Compares distinct LocalIds between current and previous quarter growth sheets.
     * Columns: currentTotal, previousTotal, incoming, outgoing, retained.
     * <p>
     * Scoped to the latest {@code GrowthSheetUploads} row per quarter (same convention as growth metrics)
     * and uses sargable equality so {@code IX_StudentGrowthRecords_Upload} / upload+campus indexes can seek.
     * When previousQuarterCode is blank/null, previous set is empty (totals 0; incoming = current).
     * Pass already-normalized quarter/campus codes from the service (trim; campus = DB CampusCode).
     */
    @Query(
            value = """
                    WITH current_upload AS (
                        SELECT TOP (1) gsu.GrowthSheetUploadId
                        FROM dbo.GrowthSheetUploads gsu
                        WHERE gsu.DistrictId = :districtId
                          AND gsu.AcademicYearId = :academicYearId
                          AND gsu.QuarterCode = :currentQuarterCode
                        ORDER BY gsu.GrowthSheetUploadId DESC
                    ),
                    previous_upload AS (
                        SELECT TOP (1) gsu.GrowthSheetUploadId
                        FROM dbo.GrowthSheetUploads gsu
                        WHERE :previousQuarterCode IS NOT NULL
                          AND :previousQuarterCode <> N''
                          AND gsu.DistrictId = :districtId
                          AND gsu.AcademicYearId = :academicYearId
                          AND gsu.QuarterCode = :previousQuarterCode
                        ORDER BY gsu.GrowthSheetUploadId DESC
                    ),
                    current_students AS (
                        SELECT DISTINCT sgr.LocalId
                        FROM dbo.StudentGrowthRecords sgr
                        INNER JOIN current_upload u
                            ON u.GrowthSheetUploadId = sgr.GrowthSheetUploadId
                        WHERE sgr.LocalId <> N''
                          AND (:campusCode IS NULL OR sgr.CampusCode = :campusCode)
                    ),
                    previous_students AS (
                        SELECT DISTINCT sgr.LocalId
                        FROM dbo.StudentGrowthRecords sgr
                        INNER JOIN previous_upload u
                            ON u.GrowthSheetUploadId = sgr.GrowthSheetUploadId
                        WHERE sgr.LocalId <> N''
                          AND (:campusCode IS NULL OR sgr.CampusCode = :campusCode)
                    )
                    SELECT
                        (SELECT COUNT_BIG(*) FROM current_students) AS currentTotal,
                        (SELECT COUNT_BIG(*) FROM previous_students) AS previousTotal,
                        (SELECT COUNT_BIG(*) FROM (
                            SELECT LocalId FROM current_students
                            EXCEPT
                            SELECT LocalId FROM previous_students
                        ) incoming) AS incoming,
                        (SELECT COUNT_BIG(*) FROM (
                            SELECT LocalId FROM previous_students
                            EXCEPT
                            SELECT LocalId FROM current_students
                        ) outgoing) AS outgoing,
                        (SELECT COUNT_BIG(*) FROM (
                            SELECT LocalId FROM current_students
                            INTERSECT
                            SELECT LocalId FROM previous_students
                        ) retained) AS retained
                    """,
            nativeQuery = true)
    List<Object[]> findQuarterStudentMobilityCounts(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("currentQuarterCode") String currentQuarterCode,
            @Param("previousQuarterCode") String previousQuarterCode,
            @Param("campusCode") String campusCode);
}
