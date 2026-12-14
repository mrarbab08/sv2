package com.simplify.repository;

import com.simplify.entity.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StudentRepository extends JpaRepository<Student, Integer> {

    /** Clears upload-origin tracking only; does not delete Student rows. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Student s SET s.growthSheetUploadId = NULL WHERE s.growthSheetUploadId = :uploadId")
    int clearGrowthSheetUploadId(@Param("uploadId") Integer uploadId);

    Optional<Student> findByCampusIdAndLocalId(Integer campusId, String localId);

    List<Student> findByCampusIdAndLocalIdIn(Integer campusId, List<String> localIds);

    @Query("SELECT s FROM Student s WHERE s.campusId IN (SELECT c.campusId FROM Campus c WHERE c.districtId = :districtId) AND s.localId IN :localIds")
    List<Student> findByDistrictIdAndLocalIdIn(
            @Param("districtId") Integer districtId,
            @Param("localIds") Collection<String> localIds);

    /** District-scoped student lookup via campus join (avoids JPQL subquery at scale). */
    @Query(value = """
            SELECT s.StudentId, s.LocalId
            FROM dbo.Students s
            INNER JOIN dbo.Campuses c ON c.CampusId = s.CampusId AND c.DistrictId = :districtId
            WHERE s.LocalId IN (:localIds)
            """, nativeQuery = true)
    List<Object[]> findStudentIdAndLocalIdByDistrictAndLocalIdIn(
            @Param("districtId") Integer districtId,
            @Param("localIds") Collection<String> localIds);

    /** StudentId, LocalId, CampusCode for district-scoped upload enrichment. */
    @Query(value = """
            SELECT s.StudentId, s.LocalId, c.CampusCode
            FROM dbo.Students s
            INNER JOIN dbo.Campuses c ON c.CampusId = s.CampusId AND c.DistrictId = :districtId
            WHERE s.LocalId IN (:localIds)
            ORDER BY s.StudentId
            """, nativeQuery = true)
    List<Object[]> findStudentContextByDistrictAndLocalIdIn(
            @Param("districtId") Integer districtId,
            @Param("localIds") Collection<String> localIds);

    /** Max grade SortOrder per LocalId in district (for CCMR grade 9+ gate). */
    @Query(value = """
            SELECT s.LocalId, MAX(g.SortOrder) AS maxSortOrder
            FROM dbo.Students s
            INNER JOIN dbo.Campuses c ON c.CampusId = s.CampusId AND c.DistrictId = :districtId
            INNER JOIN dbo.Grades g ON g.GradeId = s.GradeId
            WHERE s.LocalId IN (:localIds)
            GROUP BY s.LocalId
            """, nativeQuery = true)
    List<Object[]> findMaxGradeSortOrderByDistrictAndLocalIdIn(
            @Param("districtId") Integer districtId,
            @Param("localIds") Collection<String> localIds);

    /**
     * LocalId, CampusCode, CampusName, GradeCode for district students — one row per LocalId using highest grade SortOrder
     * (same gate as CCMR upload); ties broken by campus code then student id.
     */
    @Query(value = """
            WITH ranked AS (
                SELECT s.LocalId, c.CampusCode, c.CampusName, g.GradeCode,
                       ROW_NUMBER() OVER (
                           PARTITION BY s.LocalId
                           ORDER BY g.SortOrder DESC, c.CampusCode ASC, s.StudentId ASC
                       ) AS rn
                FROM dbo.Students s
                INNER JOIN dbo.Campuses c ON c.CampusId = s.CampusId AND c.DistrictId = :districtId
                INNER JOIN dbo.Grades g ON g.GradeId = s.GradeId
                WHERE s.LocalId IN (:localIds)
            )
            SELECT LocalId, CampusCode, CampusName, GradeCode
            FROM ranked
            WHERE rn = 1
            """, nativeQuery = true)
    List<Object[]> findPrimaryCampusAndGradeByDistrictAndLocalIdIn(
            @Param("districtId") Integer districtId,
            @Param("localIds") Collection<String> localIds);
}
