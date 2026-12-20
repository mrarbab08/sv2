package com.simplify.repository;

import com.simplify.entity.Campus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

/**
 * Native queries for growth aggregates (campus, category, district). Not a full CRUD repository for {@link Campus}.
 */
public interface GrowthMetricsRepository extends Repository<Campus, Integer> {

    String OPTIONAL_DEMOGRAPHIC_FILTERS = """
                        AND (:specialEducation IS NULL OR s.SpecialEdIndicator = :specialEducation)
                        AND (:economicDisadvantage IS NULL OR s.EconomicDisadvantage = :economicDisadvantage)
                        AND (:emergentBilingual IS NULL OR :emergentBilingual = '' OR s.EmergentBilingual = :emergentBilingual)
                        AND (:ethnicity IS NULL OR :ethnicity = '' OR s.Ethnicity = :ethnicity)
                        AND (:testLanguage IS NULL OR :testLanguage = '' OR sgr.TestLang = :testLanguage)
            """;

    String OPTIONAL_GROWTH_FILTERS = """
                        AND (:grade IS NULL OR :grade = '' OR sgr.GradeCode = :grade)
                        AND (:subject IS NULL OR :subject = '' OR sgr.SubjectCode = :subject)
            """ + OPTIONAL_DEMOGRAPHIC_FILTERS;

    String OPTIONAL_MULTI_CODE_FILTERS = """
                        AND (:filterGrades = 0 OR sgr.GradeCode IN (:grades))
                        AND (:filterSubjects = 0 OR sgr.SubjectCode IN (:subjects))
            """ + OPTIONAL_DEMOGRAPHIC_FILTERS;

    String COMPONENT_SCORE_FILTERS = """
                        WHEN sgr.QuarterScore IS NOT NULL
                        AND sgr.QuarterScore <> 0
            """ + OPTIONAL_GROWTH_FILTERS;

    String COMPONENT_SCORE_MULTI_FILTERS = """
                        WHEN sgr.QuarterScore IS NOT NULL
                        AND sgr.QuarterScore <> 0
            """ + OPTIONAL_MULTI_CODE_FILTERS;

    String GROWTH_FILTERS = """
                        WHEN sgr.STAAR IS NOT NULL
                        AND sgr.QuarterScore IS NOT NULL
                        AND sgr.SubjectCode NOT IN ('BIO', 'SCIENCE', 'SOCIAL', 'USHIST')
            """ + OPTIONAL_GROWTH_FILTERS;

    String GROWTH_MULTI_FILTERS = """
                        WHEN sgr.STAAR IS NOT NULL
                        AND sgr.QuarterScore IS NOT NULL
                        AND sgr.SubjectCode NOT IN ('BIO', 'SCIENCE', 'SOCIAL', 'USHIST')
            """ + OPTIONAL_MULTI_CODE_FILTERS;

    @Query(value = """
            SELECT
                c.CampusId   AS campusId,
                c.CampusCode AS campusCode,
                c.CampusName AS campusName,

                CAST(ROUND(
                    AVG(CASE
            """ + COMPONENT_SCORE_MULTI_FILTERS + """
                        THEN sgr.CS
                    END)
                , 2) AS decimal(18,2)) AS componentScore,

                CAST(ROUND(
                    AVG(CASE
            """ + GROWTH_MULTI_FILTERS + """
                        THEN CONVERT(decimal(18,4), sgr.Growth * 100)
                    END)
                , 2) AS decimal(18,2)) AS growth

            FROM dbo.Campuses c
            OUTER APPLY (
                SELECT TOP 1 *
                FROM dbo.GrowthSheetUploads gsu
                WHERE gsu.DistrictId = c.DistrictId
                AND gsu.AcademicYearId = :academicYearId
                AND gsu.QuarterCode = :quarterCode
                ORDER BY gsu.GrowthSheetUploadId DESC
            ) gsu
            LEFT JOIN dbo.StudentGrowthRecords sgr
                ON sgr.GrowthSheetUploadId = gsu.GrowthSheetUploadId
            AND sgr.CampusCode = c.CampusCode
            LEFT JOIN dbo.Students s
                ON s.CampusId = c.CampusId
               AND s.LocalId = sgr.LocalId
            WHERE c.DistrictId = :districtId
              AND (:campusCategoryId IS NULL OR c.CampusCategoryId = :campusCategoryId)
            GROUP BY c.CampusId, c.CampusCode, c.CampusName
            ORDER BY c.CampusName ASC
            """, nativeQuery = true)
    List<CampusGrowthMetricsProjection> findGrowthMetricsByDistrictYearAndQuarter(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("filterGrades") int filterGrades,
            @Param("grades") List<String> grades,
            @Param("filterSubjects") int filterSubjects,
            @Param("subjects") List<String> subjects,
            @Param("specialEducation") Boolean specialEducation,
            @Param("economicDisadvantage") Boolean economicDisadvantage,
            @Param("emergentBilingual") String emergentBilingual,
            @Param("ethnicity") String ethnicity,
            @Param("testLanguage") String testLanguage,
            @Param("campusCategoryId") Integer campusCategoryId);

    @Query(value = """
            SELECT
                cc.CampusCategoryId AS campusCategoryId,
                cc.CategoryCode AS categoryCode,
                cc.CategoryName AS campusCategoryName,

                CAST(ROUND(
                    AVG(CASE
            """ + COMPONENT_SCORE_MULTI_FILTERS + """
                        THEN sgr.CS
                    END)
                , 2) AS decimal(18,2)) AS componentScore,

                CAST(ROUND(
                    AVG(CASE
            """ + GROWTH_MULTI_FILTERS + """
                        THEN CONVERT(decimal(18,4), sgr.Growth * 100)
                    END)
                , 2) AS decimal(18,2)) AS growth

            FROM dbo.CampusCategories cc
            LEFT JOIN dbo.Campuses c
                ON c.CampusCategoryId = cc.CampusCategoryId
               AND c.DistrictId = :districtId
               AND (:campusCode IS NULL OR c.CampusCode = :campusCode)
            OUTER APPLY (
                SELECT TOP 1 *
                FROM dbo.GrowthSheetUploads gsu
                WHERE gsu.DistrictId = :districtId
                AND gsu.AcademicYearId = :academicYearId
                AND gsu.QuarterCode = :quarterCode
                ORDER BY gsu.GrowthSheetUploadId DESC
            ) gsu
            LEFT JOIN dbo.StudentGrowthRecords sgr
                ON sgr.GrowthSheetUploadId = gsu.GrowthSheetUploadId
               AND sgr.CampusCode = c.CampusCode
            LEFT JOIN dbo.Students s
                ON s.CampusId = c.CampusId
               AND s.LocalId = sgr.LocalId
            GROUP BY cc.CampusCategoryId, cc.CategoryCode, cc.CategoryName
            ORDER BY cc.CategoryName ASC
            """, nativeQuery = true)
    List<CampusCategoryGrowthMetricsProjection> findCategoryGrowthMetricsByDistrictYearAndQuarter(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("filterGrades") int filterGrades,
            @Param("grades") List<String> grades,
            @Param("filterSubjects") int filterSubjects,
            @Param("subjects") List<String> subjects,
            @Param("specialEducation") Boolean specialEducation,
            @Param("economicDisadvantage") Boolean economicDisadvantage,
            @Param("emergentBilingual") String emergentBilingual,
            @Param("ethnicity") String ethnicity,
            @Param("testLanguage") String testLanguage,
            @Param("campusCode") String campusCode);

    @Query(value = """
            SELECT
                CAST(AVG(CASE
            """ + COMPONENT_SCORE_MULTI_FILTERS + """
                        AND sgr.App IS NOT NULL
                        THEN CAST(sgr.App AS float) * 100.0
                    END) AS decimal(18,4)) AS app,
                CAST(AVG(CASE
            """ + COMPONENT_SCORE_MULTI_FILTERS + """
                        AND sgr.Meets IS NOT NULL
                        THEN CAST(sgr.Meets AS float) * 100.0
                    END) AS decimal(18,4)) AS meet,
                CAST(AVG(CASE
            """ + COMPONENT_SCORE_MULTI_FILTERS + """
                        AND sgr.Masters IS NOT NULL
                        THEN CAST(sgr.Masters AS float) * 100.0
                    END) AS decimal(18,4)) AS master,
                CAST(AVG(CASE
            """ + COMPONENT_SCORE_MULTI_FILTERS + """
                        THEN sgr.CS
                    END) AS decimal(18,4)) AS cs,
                CAST(AVG(CASE
            """ + GROWTH_MULTI_FILTERS + """
                        THEN CONVERT(decimal(18,4), sgr.Growth * 100.0)
                    END) AS decimal(18,4)) AS growth
            FROM (
                SELECT TOP 1 GrowthSheetUploadId
                FROM dbo.GrowthSheetUploads
                WHERE DistrictId = :districtId
                  AND AcademicYearId = :academicYearId
                  AND QuarterCode = :quarterCode
                ORDER BY GrowthSheetUploadId DESC
            ) gsu
            INNER JOIN dbo.StudentGrowthRecords sgr
                ON sgr.GrowthSheetUploadId = gsu.GrowthSheetUploadId
            LEFT JOIN dbo.Campuses c
                ON c.CampusCode = sgr.CampusCode
               AND c.DistrictId = :districtId
            LEFT JOIN dbo.Students s
                ON s.CampusId = c.CampusId
               AND s.LocalId = sgr.LocalId
            WHERE (:campusCode IS NULL OR sgr.CampusCode = :campusCode)
              AND (:campusCategoryId IS NULL OR c.CampusCategoryId = :campusCategoryId)
              AND (:teacherId IS NULL OR sgr.TeacherId = (
                    SELECT t.TeacherIdExternal FROM dbo.Teachers t WHERE t.TeacherId = :teacherId))
            """, nativeQuery = true)
    List<DistrictOverallGrowthProjection> findDistrictOverallGrowthMetrics(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("filterGrades") int filterGrades,
            @Param("grades") List<String> grades,
            @Param("filterSubjects") int filterSubjects,
            @Param("subjects") List<String> subjects,
            @Param("specialEducation") Boolean specialEducation,
            @Param("economicDisadvantage") Boolean economicDisadvantage,
            @Param("emergentBilingual") String emergentBilingual,
            @Param("ethnicity") String ethnicity,
            @Param("testLanguage") String testLanguage,
            @Param("campusCode") String campusCode,
            @Param("campusCategoryId") Integer campusCategoryId,
            @Param("teacherId") Integer teacherId);

    @Query(value = """
            SELECT
                t.TeacherId AS teacherId,
                sgr.TeacherId AS teacherIdExternal,
                COALESCE(t.FirstName, N'') AS firstName,
                COALESCE(t.LastName, N'') AS lastName,

                CAST(ROUND(
                    AVG(CASE
            """ + COMPONENT_SCORE_MULTI_FILTERS + """
                        THEN sgr.CS
                    END)
                , 2) AS decimal(18,2)) AS componentScore,

                CAST(ROUND(
                    AVG(CASE
            """ + GROWTH_MULTI_FILTERS + """
                        THEN CONVERT(decimal(18,4), sgr.Growth * 100)
                    END)
                , 2) AS decimal(18,2)) AS growth

            FROM (
                SELECT TOP 1 GrowthSheetUploadId
                FROM dbo.GrowthSheetUploads
                WHERE DistrictId = :districtId
                  AND AcademicYearId = :academicYearId
                  AND QuarterCode = :quarterCode
                ORDER BY GrowthSheetUploadId DESC
            ) gsu
            INNER JOIN dbo.StudentGrowthRecords sgr
                ON sgr.GrowthSheetUploadId = gsu.GrowthSheetUploadId
            INNER JOIN dbo.Campuses c
                ON c.CampusCode = sgr.CampusCode
               AND c.DistrictId = :districtId
            LEFT JOIN dbo.Teachers t
                ON t.TeacherIdExternal = sgr.TeacherId
            LEFT JOIN dbo.Students s
                ON s.CampusId = c.CampusId
               AND s.LocalId = sgr.LocalId
            WHERE c.CampusCode = :campusCode
            GROUP BY sgr.TeacherId, t.TeacherId, t.FirstName, t.LastName
            ORDER BY COALESCE(t.LastName, sgr.TeacherId) ASC, COALESCE(t.FirstName, N'') ASC
            """, nativeQuery = true)
    List<TeacherGrowthMetricsProjection> findTeacherGrowthMetricsByCampusAndUpload(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("campusCode") String campusCode,
            @Param("filterGrades") int filterGrades,
            @Param("grades") List<String> grades,
            @Param("filterSubjects") int filterSubjects,
            @Param("subjects") List<String> subjects,
            @Param("specialEducation") Boolean specialEducation,
            @Param("economicDisadvantage") Boolean economicDisadvantage,
            @Param("emergentBilingual") String emergentBilingual,
            @Param("ethnicity") String ethnicity,
            @Param("testLanguage") String testLanguage);

    /**
     * Student growth metrics for one teacher on the latest upload for district, year, quarter, and campus.
     */
    @Query(value = """
            SELECT
                c.CampusName AS campusName,
                COALESCE(MAX(s.LastName + N', ' + s.FirstName), MAX(sgr.LocalId)) AS studentName,
                sgr.GradeCode AS grade,
                sgr.SubjectCode AS subjectCode,
                CAST(ROUND(
                    AVG(CASE
            """ + COMPONENT_SCORE_MULTI_FILTERS + """
                        THEN sgr.CS
                    END)
                , 2) AS decimal(18,2)) AS componentScore,
                CAST(ROUND(
                    AVG(CASE
            """ + GROWTH_MULTI_FILTERS + """
                        THEN CONVERT(decimal(18,4), sgr.Growth * 100)
                    END)
                , 2) AS decimal(18,2)) AS growth
            FROM (
                SELECT TOP 1 GrowthSheetUploadId
                FROM dbo.GrowthSheetUploads
                WHERE DistrictId = :districtId
                  AND AcademicYearId = :academicYearId
                  AND QuarterCode = :quarterCode
                ORDER BY GrowthSheetUploadId DESC
            ) gsu
            INNER JOIN dbo.StudentGrowthRecords sgr
                ON sgr.GrowthSheetUploadId = gsu.GrowthSheetUploadId
            INNER JOIN dbo.Campuses c
                ON c.CampusCode = sgr.CampusCode
               AND c.DistrictId = :districtId
            LEFT JOIN dbo.Students s
                ON s.CampusId = c.CampusId
               AND s.LocalId = sgr.LocalId
            WHERE c.CampusCode = :campusCode
              AND sgr.TeacherId = (
                    SELECT t.TeacherIdExternal FROM dbo.Teachers t WHERE t.TeacherId = :teacherId)
            """ + OPTIONAL_MULTI_CODE_FILTERS + """
            GROUP BY sgr.LocalId, sgr.GradeCode, sgr.SubjectCode, c.CampusName
            HAVING AVG(CASE
            """ + GROWTH_MULTI_FILTERS + """
                        THEN CONVERT(decimal(18, 4), sgr.Growth * 100)
                    END) IS NOT NULL
               OR AVG(CASE
            """ + COMPONENT_SCORE_MULTI_FILTERS + """
                        THEN sgr.CS
                    END) IS NOT NULL
            ORDER BY studentName ASC, grade ASC, subjectCode ASC
            """, nativeQuery = true)
    List<TeacherStudentGrowthMetricsProjection> findStudentGrowthMetricsByCampusTeacherAndUpload(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("campusCode") String campusCode,
            @Param("teacherId") Integer teacherId,
            @Param("filterGrades") int filterGrades,
            @Param("grades") List<String> grades,
            @Param("filterSubjects") int filterSubjects,
            @Param("subjects") List<String> subjects,
            @Param("specialEducation") Boolean specialEducation,
            @Param("economicDisadvantage") Boolean economicDisadvantage,
            @Param("emergentBilingual") String emergentBilingual,
            @Param("ethnicity") String ethnicity,
            @Param("testLanguage") String testLanguage);

    interface TeacherStudentGrowthMetricsProjection {
        String getCampusName();

        String getStudentName();

        String getGrade();

        String getSubjectCode();

        BigDecimal getComponentScore();

        BigDecimal getGrowth();
    }

    /**
     * Top classrooms (teacher + campus + grade + subject) by average growth on the latest growth upload
     * for the district, year, and quarter.
     */
    @Query(value = """
            SELECT teacherId, teacherIdExternal, firstName, lastName, grade, componentScore, growth
            FROM (
                SELECT
                    aggregated.teacherId,
                    aggregated.teacherIdExternal,
                    aggregated.firstName,
                    aggregated.lastName,
                    aggregated.grade,
                    aggregated.componentScore,
                    aggregated.growth,
                    ROW_NUMBER() OVER (
                        ORDER BY aggregated.growth DESC,
                                 aggregated.lastName ASC,
                                 aggregated.firstName ASC
                    ) AS rowNum
                FROM (
                    SELECT
                        MAX(t.TeacherId) AS teacherId,
                        sgr.TeacherId AS teacherIdExternal,
                        MAX(COALESCE(t.FirstName, N'')) AS firstName,
                        MAX(COALESCE(t.LastName, N'')) AS lastName,
                        MAX(sgr.GradeCode) AS grade,
                        CAST(ROUND(
                            AVG(CASE
            """ + COMPONENT_SCORE_MULTI_FILTERS + """
                                THEN sgr.CS
                            END)
                        , 2) AS decimal(18,2)) AS componentScore,
                        CAST(ROUND(
                            AVG(CASE
            """ + GROWTH_MULTI_FILTERS + """
                                THEN CONVERT(decimal(18,4), sgr.Growth * 100)
                            END)
                        , 2) AS decimal(18,2)) AS growth
                    FROM (
                        SELECT TOP 1 GrowthSheetUploadId
                        FROM dbo.GrowthSheetUploads
                        WHERE DistrictId = :districtId
                          AND AcademicYearId = :academicYearId
                          AND QuarterCode = :quarterCode
                        ORDER BY GrowthSheetUploadId DESC
                    ) gsu
                    INNER JOIN dbo.StudentGrowthRecords sgr
                        ON sgr.GrowthSheetUploadId = gsu.GrowthSheetUploadId
                    INNER JOIN dbo.Campuses c
                        ON c.CampusCode = sgr.CampusCode
                       AND c.DistrictId = :districtId
                    LEFT JOIN dbo.CampusCategories cc
                        ON cc.CampusCategoryId = c.CampusCategoryId
                    LEFT JOIN dbo.Teachers t
                        ON t.TeacherIdExternal = sgr.TeacherId
                       AND t.IsActive = 1
                    LEFT JOIN dbo.Students s
                        ON s.CampusId = c.CampusId
                       AND s.LocalId = sgr.LocalId
                    WHERE sgr.TeacherId IS NOT NULL
                      AND LTRIM(RTRIM(sgr.TeacherId)) <> N''
                      AND (:campusCategoryCode IS NULL OR :campusCategoryCode = ''
                           OR (cc.CategoryCode IS NOT NULL
                               AND LTRIM(RTRIM(cc.CategoryCode)) COLLATE Latin1_General_CI_AI
                                   = LTRIM(RTRIM(:campusCategoryCode)) COLLATE Latin1_General_CI_AI))
                      AND (:campusCode IS NULL OR :campusCode = ''
                           OR LTRIM(RTRIM(sgr.CampusCode)) COLLATE Latin1_General_CI_AI
                               = LTRIM(RTRIM(:campusCode)) COLLATE Latin1_General_CI_AI)
                    GROUP BY sgr.TeacherId, sgr.CampusCode, sgr.GradeCode, sgr.SubjectCode
                    HAVING AVG(CASE
            """ + GROWTH_MULTI_FILTERS + """
                                THEN CONVERT(decimal(18, 4), sgr.Growth * 100)
                            END) IS NOT NULL
                ) aggregated
            ) ranked
            WHERE ranked.rowNum <= :top
            ORDER BY ranked.rowNum
            """, nativeQuery = true)
    List<TopClassroomProjection> findTopClassrooms(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("campusCategoryCode") String campusCategoryCode,
            @Param("campusCode") String campusCode,
            @Param("filterGrades") int filterGrades,
            @Param("grades") List<String> grades,
            @Param("filterSubjects") int filterSubjects,
            @Param("subjects") List<String> subjects,
            @Param("specialEducation") Boolean specialEducation,
            @Param("economicDisadvantage") Boolean economicDisadvantage,
            @Param("emergentBilingual") String emergentBilingual,
            @Param("ethnicity") String ethnicity,
            @Param("testLanguage") String testLanguage,
            @Param("top") int top);

    /**
     * Top students by average growth on the latest growth upload for district, year, quarter, and campus.
     */
    @Query(value = """
            SELECT campusName, studentName, grade, componentScore, growth
            FROM (
                SELECT
                    aggregated.campusName,
                    aggregated.studentName,
                    aggregated.grade,
                    aggregated.componentScore,
                    aggregated.growth,
                    ROW_NUMBER() OVER (
                        ORDER BY aggregated.growth DESC,
                                 aggregated.studentName ASC
                    ) AS rowNum
                FROM (
                    SELECT
                        MAX(c.CampusName) AS campusName,
                        COALESCE(MAX(s.LastName + N', ' + s.FirstName), MAX(sgr.LocalId)) AS studentName,
                        sgr.GradeCode AS grade,
                        CAST(ROUND(
                            AVG(CASE
            """ + COMPONENT_SCORE_MULTI_FILTERS + """
                                THEN sgr.CS
                            END)
                        , 2) AS decimal(18,2)) AS componentScore,
                        CAST(ROUND(
                            AVG(CASE
            """ + GROWTH_MULTI_FILTERS + """
                                THEN CONVERT(decimal(18,4), sgr.Growth * 100)
                            END)
                        , 2) AS decimal(18,2)) AS growth
                    FROM (
                        SELECT TOP 1 GrowthSheetUploadId
                        FROM dbo.GrowthSheetUploads
                        WHERE DistrictId = :districtId
                          AND AcademicYearId = :academicYearId
                          AND QuarterCode = :quarterCode
                        ORDER BY GrowthSheetUploadId DESC
                    ) gsu
                    INNER JOIN dbo.StudentGrowthRecords sgr
                        ON sgr.GrowthSheetUploadId = gsu.GrowthSheetUploadId
                    INNER JOIN dbo.Campuses c
                        ON c.CampusCode = sgr.CampusCode
                       AND c.DistrictId = :districtId
                    LEFT JOIN dbo.Students s
                        ON s.CampusId = c.CampusId
                       AND s.LocalId = sgr.LocalId
                    WHERE LTRIM(RTRIM(sgr.CampusCode)) COLLATE Latin1_General_CI_AI
                          = LTRIM(RTRIM(:campusCode)) COLLATE Latin1_General_CI_AI
                    GROUP BY sgr.LocalId, sgr.GradeCode
                    HAVING AVG(CASE
            """ + GROWTH_MULTI_FILTERS + """
                                THEN CONVERT(decimal(18, 4), sgr.Growth * 100)
                            END) IS NOT NULL
                ) aggregated
            ) ranked
            WHERE ranked.rowNum <= :top
            ORDER BY ranked.rowNum
            """, nativeQuery = true)
    List<TopStudentProjection> findTopStudents(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("campusCode") String campusCode,
            @Param("filterGrades") int filterGrades,
            @Param("grades") List<String> grades,
            @Param("filterSubjects") int filterSubjects,
            @Param("subjects") List<String> subjects,
            @Param("specialEducation") Boolean specialEducation,
            @Param("economicDisadvantage") Boolean economicDisadvantage,
            @Param("emergentBilingual") String emergentBilingual,
            @Param("ethnicity") String ethnicity,
            @Param("testLanguage") String testLanguage,
            @Param("top") int top);

    interface TopStudentProjection {
        String getCampusName();

        String getStudentName();

        String getGrade();

        BigDecimal getComponentScore();

        BigDecimal getGrowth();
    }

    interface TopClassroomProjection {
        Integer getTeacherId();

        String getTeacherIdExternal();

        String getFirstName();

        String getLastName();

        String getGrade();

        BigDecimal getComponentScore();

        BigDecimal getGrowth();
    }

    interface CampusGrowthMetricsProjection {
        Integer getCampusId();
        String getCampusCode();
        String getCampusName();
        BigDecimal getComponentScore();
        BigDecimal getGrowth();
    }

    interface CampusCategoryGrowthMetricsProjection {
        Integer getCampusCategoryId();
        String getCategoryCode();
        String getCampusCategoryName();
        BigDecimal getComponentScore();
        BigDecimal getGrowth();
    }

    interface DistrictOverallGrowthProjection {
        BigDecimal getApp();
        BigDecimal getMeet();
        BigDecimal getMaster();
        BigDecimal getCs();
        BigDecimal getGrowth();
    }

    interface TeacherGrowthMetricsProjection {
        Integer getTeacherId();
        String getTeacherIdExternal();
        String getFirstName();
        String getLastName();
        BigDecimal getComponentScore();
        BigDecimal getGrowth();
    }
}
