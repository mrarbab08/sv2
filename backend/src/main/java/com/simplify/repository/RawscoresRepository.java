package com.simplify.repository;

import com.simplify.entity.Rawscores;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RawscoresRepository extends JpaRepository<Rawscores, Integer> {

    long countByRawscoresUploadId(Integer rawscoresUploadId);

    void deleteByRawscoresUploadId(Integer rawscoresUploadId);

    List<Rawscores> findByRawscoresUploadIdOrderBySubjectCodeAscGradeCodeAsc(Integer rawscoresUploadId);

    /** All rawscore rows for a district + academic year (newest {@code RawscoresId} first). Used to bulk-load for growth upload. */
    @Query("""
            SELECT r FROM Rawscores r JOIN RawscoresUpload u ON r.rawscoresUploadId = u.rawscoresUploadId
            WHERE u.districtId = :districtId AND u.academicYearId = :academicYearId
            ORDER BY r.rawscoresId DESC
            """)
    List<Rawscores> findByDistrictIdAndAcademicYearIdOrderByRawscoresIdDesc(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId);

    /** All cut-score rows for this district + year + natural key (newest {@code RawscoresId} first). */
    @Query("""
            SELECT r FROM Rawscores r JOIN RawscoresUpload u ON r.rawscoresUploadId = u.rawscoresUploadId
            WHERE u.districtId = :districtId AND u.academicYearId = :academicYearId
            AND r.subjectCode = :subjectCode AND r.gradeCode = :gradeCode AND r.testLang = :testLang
            ORDER BY r.rawscoresId DESC
            """)
    List<Rawscores> findByDistrictYearSubjectGradeTestLang(
            @Param("districtId") Integer districtId,
            @Param("academicYearId") Integer academicYearId,
            @Param("subjectCode") String subjectCode,
            @Param("gradeCode") String gradeCode,
            @Param("testLang") String testLang);
}
