package com.simplify.repository;

import com.simplify.entity.DistrictSubject;
import com.simplify.entity.Subject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DistrictSubjectRepository extends JpaRepository<DistrictSubject, Integer> {

    boolean existsByDistrict_DistrictIdAndSubject_SubjectId(Integer districtId, Integer subjectId);

    void deleteByDistrict_DistrictIdAndSubject_SubjectId(Integer districtId, Integer subjectId);

    boolean existsBySubject_SubjectId(Integer subjectId);

    List<DistrictSubject> findByDistrict_DistrictIdOrderBySubject_SubjectNameAsc(Integer districtId);

    Optional<DistrictSubject> findByDistrict_DistrictIdAndSubject_SubjectId(Integer districtId, Integer subjectId);

    @Query(
            "SELECT ds FROM DistrictSubject ds JOIN FETCH ds.subject WHERE ds.district.districtId = :districtId"
                    + " ORDER BY ds.subject.subjectName ASC")
    List<DistrictSubject> findByDistrictIdWithSubject(@Param("districtId") Integer districtId);

    @Query(
            "SELECT ds.subject FROM DistrictSubject ds WHERE ds.district.districtId = :districtId ORDER BY"
                    + " ds.subject.subjectName ASC")
    List<Subject> findSubjectsForDistrictOrdered(@Param("districtId") Integer districtId);

    @Query(
            "SELECT ds.subject FROM DistrictSubject ds WHERE ds.district.districtId = :districtId AND ds.subject.isActive = true AND"
                    + " ds.isActive = true ORDER BY ds.subject.subjectName ASC")
    List<Subject> findActiveSubjectsForDistrictOrdered(@Param("districtId") Integer districtId);

    @Query("SELECT COUNT(s) FROM Subject s WHERE s.subjectCode = :subjectCode")
    long countSubjectsBySubjectCode(@Param("subjectCode") String subjectCode);

    default boolean existsSubjectWithCode(String subjectCode) {
        return countSubjectsBySubjectCode(subjectCode) > 0;
    }

    @Query("SELECT s FROM Subject s WHERE s.subjectCode = :subjectCode")
    Optional<Subject> findSubjectBySubjectCode(@Param("subjectCode") String subjectCode);

    @Query("SELECT s FROM Subject s WHERE s.subjectId = :subjectId")
    Optional<Subject> findSubjectById(@Param("subjectId") Integer subjectId);
}
