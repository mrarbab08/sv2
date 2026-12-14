package com.simplify.repository;

import com.simplify.entity.StudentStandardsColumn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StudentStandardsColumnRepository
        extends JpaRepository<StudentStandardsColumn, Integer>, StudentStandardsColumnRepositoryCustom {

    void deleteByStudentStandardsUploadId(Integer studentStandardsUploadId);

    @Query(value = """
            SELECT c.StudentStandardsColumnId, c.GradeCode, c.SubjectCode, c.StandardCode
            FROM dbo.StudentStandardsColumns c
            WHERE c.DistrictId = :districtId
              AND c.AcademicYearId = :academicYearId
              AND c.QuarterCode = :quarterCode
            """, nativeQuery = true)
    List<Object[]> findColumnKeysByDistrictYearQuarter(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("quarterCode") String quarterCode);
}
