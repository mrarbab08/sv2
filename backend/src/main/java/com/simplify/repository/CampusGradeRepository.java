package com.simplify.repository;

import com.simplify.entity.CampusGrade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CampusGradeRepository extends JpaRepository<CampusGrade, Integer> {

    Optional<CampusGrade> findByCampusIdAndGradeId(Integer campusId, Integer gradeId);

    List<CampusGrade> findByCampusIdOrderByGradeIdAsc(Integer campusId);

    @Query(value = """
            SELECT
                cg.CampusGradeId,
                cg.DistrictId,
                cg.CampusId,
                cg.GradeId,
                cg.IsActive,
                cg.CreatedAt,
                cg.UpdatedAt,
                cg.CreatedBy,
                cg.UpdatedBy,
                c.CampusCode,
                c.CampusName,
                g.GradeCode,
                g.GradeName
            FROM dbo.CampusGrades cg
            INNER JOIN dbo.Campuses c ON c.CampusId = cg.CampusId
            INNER JOIN dbo.Grades g ON g.GradeId = cg.GradeId
            WHERE cg.DistrictId = :districtId
              AND (:campusId IS NULL OR cg.CampusId = :campusId)
              AND (:activeOnly = 0 OR cg.IsActive = 1)
            ORDER BY cg.CampusId ASC, g.SortOrder ASC, g.GradeCode ASC
            """, nativeQuery = true)
    List<Object[]> findDetailRowsFiltered(
            @Param("districtId") Integer districtId,
            @Param("campusId") Integer campusId,
            @Param("activeOnly") int activeOnly);

    @Query(value = """
            SELECT
                cg.CampusGradeId,
                cg.DistrictId,
                cg.CampusId,
                cg.GradeId,
                cg.IsActive,
                cg.CreatedAt,
                cg.UpdatedAt,
                cg.CreatedBy,
                cg.UpdatedBy,
                c.CampusCode,
                c.CampusName,
                g.GradeCode,
                g.GradeName
            FROM dbo.CampusGrades cg
            INNER JOIN dbo.Campuses c ON c.CampusId = cg.CampusId
            INNER JOIN dbo.Grades g ON g.GradeId = cg.GradeId
            WHERE (:districtId IS NULL OR cg.DistrictId = :districtId)
              AND (:campusId IS NULL OR cg.CampusId = :campusId)
              AND (:activeOnly = 0 OR cg.IsActive = 1)
            ORDER BY cg.DistrictId ASC, cg.CampusId ASC, g.SortOrder ASC, g.GradeCode ASC
            """, nativeQuery = true)
    List<Object[]> findAllDetailRowsFiltered(
            @Param("districtId") Integer districtId,
            @Param("campusId") Integer campusId,
            @Param("activeOnly") int activeOnly);

    @Query(value = """
            SELECT
                cg.CampusGradeId,
                cg.DistrictId,
                cg.CampusId,
                cg.GradeId,
                cg.IsActive,
                cg.CreatedAt,
                cg.UpdatedAt,
                cg.CreatedBy,
                cg.UpdatedBy,
                c.CampusCode,
                c.CampusName,
                g.GradeCode,
                g.GradeName
            FROM dbo.CampusGrades cg
            INNER JOIN dbo.Campuses c ON c.CampusId = cg.CampusId
            INNER JOIN dbo.Grades g ON g.GradeId = cg.GradeId
            WHERE cg.CampusGradeId = :campusGradeId
            """, nativeQuery = true)
    List<Object[]> findDetailRowById(@Param("campusGradeId") Integer campusGradeId);
}
