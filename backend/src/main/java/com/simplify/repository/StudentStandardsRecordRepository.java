package com.simplify.repository;

import com.simplify.entity.StudentStandardsRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StudentStandardsRecordRepository
        extends JpaRepository<StudentStandardsRecord, Integer>, StudentStandardsRecordRepositoryCustom {

    void deleteByStudentStandardsUploadId(Integer studentStandardsUploadId);

    @Query(value = """
            SELECT r.StudentStandardsRecordId, r.LocalId, r.GradeCode, r.SubjectCode
            FROM dbo.StudentStandardsRecords r
            WHERE r.DistrictId = :districtId
              AND r.AcademicYearId = :academicYearId
              AND r.QuarterCode = :quarterCode
              AND r.LocalId IN (:localIds)
            """, nativeQuery = true)
    List<Object[]> findRecordKeysByDistrictYearQuarterAndLocalIdIn(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("localIds") List<String> localIds);

    @Query(value = """
            SELECT
                j.[key] AS StandardCode,
                CAST(ROUND(AVG(TRY_CAST(j.[value] AS DECIMAL(10, 2))), 2) AS DECIMAL(10, 2)) AS averageScore
            FROM dbo.StudentStandardsRecords r
            CROSS APPLY OPENJSON(r.StandardsJson) j
            LEFT JOIN dbo.StudentStandardsColumns c
                ON c.DistrictId = r.DistrictId
               AND c.AcademicYearId = r.AcademicYearId
               AND c.QuarterCode = r.QuarterCode
               AND c.GradeCode = r.GradeCode
               AND c.SubjectCode = r.SubjectCode
               AND c.StandardCode COLLATE Latin1_General_CI_AI = j.[key] COLLATE Latin1_General_CI_AI
            WHERE r.DistrictId = :districtId
              AND r.AcademicYearId = :academicYearId
              AND r.QuarterCode = :quarterCode
              AND LTRIM(RTRIM(r.CampusCode)) COLLATE Latin1_General_CI_AI = LTRIM(RTRIM(:campusCode)) COLLATE Latin1_General_CI_AI
              AND LTRIM(RTRIM(r.GradeCode)) COLLATE Latin1_General_CI_AI = LTRIM(RTRIM(:gradeCode)) COLLATE Latin1_General_CI_AI
              AND LTRIM(RTRIM(r.SubjectCode)) COLLATE Latin1_General_CI_AI = LTRIM(RTRIM(:subjectCode)) COLLATE Latin1_General_CI_AI
              AND TRY_CAST(j.[value] AS DECIMAL(10, 2)) IS NOT NULL
              AND (:teacherId IS NULL OR LTRIM(RTRIM(r.TeacherIdExternal)) COLLATE Latin1_General_CI_AI = (
                    SELECT LTRIM(RTRIM(t.TeacherIdExternal)) COLLATE Latin1_General_CI_AI
                    FROM dbo.Teachers t WHERE t.TeacherId = :teacherId))
            GROUP BY j.[key]
            ORDER BY MIN(c.SortOrder), j.[key]
            """, nativeQuery = true)
    List<Object[]> findAverageByStandardCode(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("campusCode") String campusCode,
            @Param("gradeCode") String gradeCode,
            @Param("subjectCode") String subjectCode,
            @Param("teacherId") Integer teacherId);

    @Query(value = """
            SELECT
                (s.LastName + N', ' + s.FirstName) AS studentName,
                r.LocalId,
                r.StandardsJson
            FROM dbo.StudentStandardsRecords r
            INNER JOIN dbo.Students s ON s.StudentId = r.StudentId
            WHERE r.DistrictId = :districtId
              AND r.AcademicYearId = :academicYearId
              AND r.QuarterCode = :quarterCode
              AND LTRIM(RTRIM(r.CampusCode)) COLLATE Latin1_General_CI_AI = LTRIM(RTRIM(:campusCode)) COLLATE Latin1_General_CI_AI
              AND LTRIM(RTRIM(r.GradeCode)) COLLATE Latin1_General_CI_AI = LTRIM(RTRIM(:gradeCode)) COLLATE Latin1_General_CI_AI
              AND LTRIM(RTRIM(r.SubjectCode)) COLLATE Latin1_General_CI_AI = LTRIM(RTRIM(:subjectCode)) COLLATE Latin1_General_CI_AI
              AND (:teacherId IS NULL OR LTRIM(RTRIM(r.TeacherIdExternal)) COLLATE Latin1_General_CI_AI = (
                    SELECT LTRIM(RTRIM(t.TeacherIdExternal)) COLLATE Latin1_General_CI_AI
                    FROM dbo.Teachers t WHERE t.TeacherId = :teacherId))
            ORDER BY studentName
            """, nativeQuery = true)
    List<Object[]> findStudentStandardScoresByScope(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode,
            @Param("campusCode") String campusCode,
            @Param("gradeCode") String gradeCode,
            @Param("subjectCode") String subjectCode,
            @Param("teacherId") Integer teacherId);
}
