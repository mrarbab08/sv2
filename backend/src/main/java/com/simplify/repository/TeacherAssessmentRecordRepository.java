package com.simplify.repository;

import com.simplify.entity.TeacherAssessmentRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TeacherAssessmentRecordRepository
        extends JpaRepository<TeacherAssessmentRecord, Integer>, TeacherAssessmentRecordRepositoryCustom {

    void deleteByTeacherAssessmentUploadId(Integer teacherAssessmentUploadId);

    String TEACHER_ASSESSMENT_LIST_FILTERS = """
                      AND (:gradeCode IS NULL OR :gradeCode = ''
                           OR (tar.Grade IS NOT NULL
                               AND LTRIM(RTRIM(tar.Grade)) COLLATE Latin1_General_CI_AI
                                   = LTRIM(RTRIM(:gradeCode)) COLLATE Latin1_General_CI_AI))
                      AND (:subjectCode IS NULL OR :subjectCode = ''
                           OR (tar.Subjects IS NOT NULL
                               AND LTRIM(RTRIM(tar.Subjects)) COLLATE Latin1_General_CI_AI
                                   = LTRIM(RTRIM(:subjectCode)) COLLATE Latin1_General_CI_AI))
                      AND (:teacherIdExternal IS NULL OR :teacherIdExternal = ''
                           OR LOWER(LTRIM(RTRIM(tar.TeacherIdExternal)))
                               = LOWER(LTRIM(RTRIM(:teacherIdExternal))))
                      AND ((:averageScoreMin IS NULL AND :averageScoreMax IS NULL)
                           OR (tar.AverageScore IS NOT NULL
                               AND (:averageScoreMin IS NULL OR tar.AverageScore >= :averageScoreMin)
                               AND (:averageScoreMax IS NULL OR tar.AverageScore <= :averageScoreMax)))
                      AND (:campusCode IS NULL OR :campusCode = ''
                           OR EXISTS (
                               SELECT 1
                               FROM dbo.StudentGrowthRecords g
                               WHERE g.DistrictId = tar.DistrictId
                                 AND g.TeacherId = tar.TeacherIdExternal
                                 AND LTRIM(RTRIM(g.CampusCode)) COLLATE Latin1_General_CI_AI
                                     = LTRIM(RTRIM(:campusCode)) COLLATE Latin1_General_CI_AI))
            """;

    /** Lightweight bulk lookup for upsert keyed by business natural key. */
    @Query(value = """
            SELECT r.TeacherAssessmentRecordId, r.TeacherIdExternal, r.CampusCode, r.Subjects, r.Grade
            FROM dbo.TeacherAssessmentRecords r
            WHERE r.DistrictId = :districtId AND r.AcademicYearId = :academicYearId
            """, nativeQuery = true)
    List<Object[]> findRecordKeysByDistrictIdAndAcademicYearId(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId);

    /** Same as above when upload academic year is null. */
    @Query(value = """
            SELECT r.TeacherAssessmentRecordId, r.TeacherIdExternal, r.CampusCode, r.Subjects, r.Grade
            FROM dbo.TeacherAssessmentRecords r
            WHERE r.DistrictId = :districtId AND r.AcademicYearId IS NULL
            """, nativeQuery = true)
    List<Object[]> findRecordKeysByDistrictIdAndNullAcademicYear(@Param("districtId") Integer districtId);

    @Query(
            value =
                    """
                    SELECT tar.* FROM dbo.TeacherAssessmentRecords tar
                    WHERE tar.DistrictId = :districtId AND tar.AcademicYearId = :academicYearId
            """ + TEACHER_ASSESSMENT_LIST_FILTERS + """
                    ORDER BY tar.UpdatedAt DESC
                    OFFSET :offset ROWS FETCH NEXT :lim ROWS ONLY
                    """,
            nativeQuery = true)
    List<TeacherAssessmentRecord> findRecordsByDistrictIdAndAcademicYearId(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("teacherIdExternal") String teacherIdExternal,
            @Param("gradeCode") String gradeCode,
            @Param("subjectCode") String subjectCode,
            @Param("averageScoreMin") BigDecimal averageScoreMin,
            @Param("averageScoreMax") BigDecimal averageScoreMax,
            @Param("campusCode") String campusCode,
            @Param("offset") int offset,
            @Param("lim") int limit);

    @Query(
            value =
                    """
                    SELECT COUNT(*) FROM dbo.TeacherAssessmentRecords tar
                    WHERE tar.DistrictId = :districtId AND tar.AcademicYearId = :academicYearId
            """ + TEACHER_ASSESSMENT_LIST_FILTERS,
            nativeQuery = true)
    long countByDistrictIdAndAcademicYearId(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("teacherIdExternal") String teacherIdExternal,
            @Param("gradeCode") String gradeCode,
            @Param("subjectCode") String subjectCode,
            @Param("averageScoreMin") BigDecimal averageScoreMin,
            @Param("averageScoreMax") BigDecimal averageScoreMax,
            @Param("campusCode") String campusCode);

    @Query(
            value =
                    """
                    SELECT
                        tar.TeacherAssessmentRecordId AS teacherAssessmentRecordId,
                        CAST(ROUND(AVG(CASE
                            WHEN sgr.STAAR IS NOT NULL
                             AND sgr.QuarterScore IS NOT NULL
                             AND sgr.SubjectCode NOT IN ('BIO', 'SCIENCE', 'SOCIAL', 'USHIST')
                            THEN CONVERT(decimal(18, 4), sgr.Growth * 100)
                        END), 2) AS decimal(18, 2)) AS growth
                    FROM dbo.TeacherAssessmentRecords tar
                    CROSS APPLY (
                        SELECT TOP 1 gsu.GrowthSheetUploadId
                        FROM dbo.GrowthSheetUploads gsu
                        WHERE gsu.DistrictId = :districtId
                          AND gsu.AcademicYearId = :academicYearId
                          AND gsu.QuarterCode = :quarterCode
                        ORDER BY gsu.GrowthSheetUploadId DESC
                    ) latest_upload
                    INNER JOIN dbo.StudentGrowthRecords sgr
                        ON sgr.GrowthSheetUploadId = latest_upload.GrowthSheetUploadId
                       AND sgr.TeacherId = tar.TeacherIdExternal
                       AND tar.CampusCode IS NOT NULL
                       AND LTRIM(RTRIM(sgr.CampusCode)) COLLATE Latin1_General_CI_AI
                           = LTRIM(RTRIM(tar.CampusCode)) COLLATE Latin1_General_CI_AI
                       AND tar.Grade IS NOT NULL
                       AND LTRIM(RTRIM(sgr.GradeCode)) COLLATE Latin1_General_CI_AI
                           = LTRIM(RTRIM(tar.Grade)) COLLATE Latin1_General_CI_AI
                       AND tar.Subjects IS NOT NULL
                       AND LTRIM(RTRIM(sgr.SubjectCode)) COLLATE Latin1_General_CI_AI
                           = LTRIM(RTRIM(tar.Subjects)) COLLATE Latin1_General_CI_AI
                    WHERE tar.DistrictId = :districtId
                      AND tar.AcademicYearId = :assessmentAcademicYearId
                      AND tar.TeacherAssessmentRecordId IN (:recordIds)
                    GROUP BY tar.TeacherAssessmentRecordId
                    """,
            nativeQuery = true)
    List<TeacherAssessmentGrowthProjection> findGrowthByRecordIds(
            @Param("districtId") Integer districtId,
            @Param("assessmentAcademicYearId") Integer assessmentAcademicYearId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("recordIds") Collection<Integer> recordIds);

    interface TeacherAssessmentGrowthProjection {
        Integer getTeacherAssessmentRecordId();

        BigDecimal getGrowth();
    }

    Optional<TeacherAssessmentRecord> findFirstByDistrictIdAndAcademicYearIdAndTeacherIdExternalAndCampusCodeAndSubjectsAndGrade(
            Integer districtId,
            Integer academicYearId,
            String teacherIdExternal,
            String campusCode,
            String subjects,
            String grade);

    Optional<TeacherAssessmentRecord> findFirstByDistrictIdAndTeacherIdExternalAndCampusCodeAndSubjectsAndGradeAndAcademicYearIdIsNull(
            Integer districtId,
            String teacherIdExternal,
            String campusCode,
            String subjects,
            String grade);

    /**
     * Top teachers from dbo.TeacherAssessmentRecords by average AverageScore per teacher and subject.
     * Optional campusCategoryCode, gradeCode, and subjectCode filter assessment rows before ranking.
     * gradeCode and subjectCode accept multiple values (SQL IN).
     */
    @Query(value = """
            SELECT teacherId, teacherIdExternal, firstName, lastName, subject, averageScore
            FROM (
                SELECT
                    aggregated.teacherId,
                    aggregated.teacherIdExternal,
                    aggregated.firstName,
                    aggregated.lastName,
                    aggregated.subject,
                    aggregated.averageScore,
                    ROW_NUMBER() OVER (
                        ORDER BY aggregated.averageScore DESC,
                                 aggregated.lastName ASC,
                                 aggregated.firstName ASC
                    ) AS rowNum
                FROM (
                    SELECT
                        MAX(t.TeacherId) AS teacherId,
                        tar.TeacherIdExternal AS teacherIdExternal,
                        MAX(COALESCE(tar.TeacherFirstName, N'')) AS firstName,
                        MAX(COALESCE(tar.TeacherLastName, N'')) AS lastName,
                        MAX(COALESCE(NULLIF(LTRIM(RTRIM(s.SubjectName)), N''), tar.Subjects)) AS subject,
                        CAST(ROUND(AVG(tar.AverageScore), 2) AS decimal(18,2)) AS averageScore
                    FROM dbo.TeacherAssessmentRecords tar
                    LEFT JOIN dbo.Subjects s
                        ON LTRIM(RTRIM(s.SubjectCode)) COLLATE Latin1_General_CI_AI
                           = LTRIM(RTRIM(tar.Subjects)) COLLATE Latin1_General_CI_AI
                    LEFT JOIN dbo.Campuses c
                        ON c.DistrictId = tar.DistrictId
                       AND tar.CampusCode IS NOT NULL
                       AND LTRIM(RTRIM(c.CampusCode)) COLLATE Latin1_General_CI_AI
                           = LTRIM(RTRIM(tar.CampusCode)) COLLATE Latin1_General_CI_AI
                    LEFT JOIN dbo.CampusCategories cc
                        ON cc.CampusCategoryId = c.CampusCategoryId
                    LEFT JOIN dbo.Teachers t
                        ON t.TeacherIdExternal = tar.TeacherIdExternal
                       AND t.IsActive = 1
                    WHERE tar.DistrictId = :districtId
                      AND tar.AcademicYearId = :academicYearId
                      AND tar.AverageScore IS NOT NULL
                      AND (:campusCategoryCode IS NULL OR :campusCategoryCode = ''
                           OR (cc.CategoryCode IS NOT NULL
                               AND LTRIM(RTRIM(cc.CategoryCode)) COLLATE Latin1_General_CI_AI
                                   = LTRIM(RTRIM(:campusCategoryCode)) COLLATE Latin1_General_CI_AI))
                      AND (:filterGrades = 0 OR LTRIM(RTRIM(tar.Grade)) IN (:gradeCodes))
                      AND (:filterSubjects = 0 OR LTRIM(RTRIM(tar.Subjects)) IN (:subjectCodes))
                      AND (:campusCode IS NULL OR :campusCode = ''
                           OR EXISTS (
                               SELECT 1
                               FROM dbo.StudentGrowthRecords g
                               WHERE g.DistrictId = tar.DistrictId
                                 AND g.TeacherId = tar.TeacherIdExternal
                                 AND LTRIM(RTRIM(g.CampusCode)) COLLATE Latin1_General_CI_AI
                                     = LTRIM(RTRIM(:campusCode)) COLLATE Latin1_General_CI_AI))
                    GROUP BY tar.TeacherIdExternal, tar.Subjects
                ) aggregated
            ) ranked
            WHERE ranked.rowNum <= :top
            ORDER BY ranked.rowNum
            """, nativeQuery = true)
    List<TopTeacherProjection> findTopTeachersByDistrictAndYear(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("campusCategoryCode") String campusCategoryCode,
            @Param("filterGrades") int filterGrades,
            @Param("gradeCodes") List<String> gradeCodes,
            @Param("filterSubjects") int filterSubjects,
            @Param("subjectCodes") List<String> subjectCodes,
            @Param("campusCode") String campusCode,
            @Param("top") int top);

    interface TopTeacherProjection {
        Integer getTeacherId();

        String getTeacherIdExternal();

        String getFirstName();

        String getLastName();

        String getSubject();

        BigDecimal getAverageScore();
    }

    @Query(value = """
            SELECT CAST(ROUND(AVG(tar.AverageScore), 2) AS decimal(18, 2))
            FROM dbo.TeacherAssessmentRecords tar
            WHERE tar.DistrictId = :districtId
              AND tar.AcademicYearId = :academicYearId
              AND tar.AverageScore IS NOT NULL
              AND (:campusCode IS NULL OR :campusCode = ''
                   OR EXISTS (
                       SELECT 1
                       FROM dbo.StudentGrowthRecords g
                       WHERE g.DistrictId = tar.DistrictId
                         AND g.TeacherId = tar.TeacherIdExternal
                         AND LTRIM(RTRIM(g.CampusCode)) COLLATE Latin1_General_CI_AI
                             = LTRIM(RTRIM(:campusCode)) COLLATE Latin1_General_CI_AI))
            """, nativeQuery = true)
    BigDecimal findDistrictAverageTeacherScore(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("campusCode") String campusCode);
}
