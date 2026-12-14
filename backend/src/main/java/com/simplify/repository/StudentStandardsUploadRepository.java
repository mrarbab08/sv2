package com.simplify.repository;

import com.simplify.entity.StudentStandardsUpload;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StudentStandardsUploadRepository extends JpaRepository<StudentStandardsUpload, Integer> {

    List<StudentStandardsUpload> findAllByOrderByUploadedAtDesc();

    List<StudentStandardsUpload> findByDistrictIdOrderByUploadedAtDesc(Integer districtId);

    List<StudentStandardsUpload> findByAcademicYearIdOrderByUploadedAtDesc(Integer academicYearId);

    List<StudentStandardsUpload> findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc(
            Integer districtId, Integer academicYearId);

    List<StudentStandardsUpload> findByDistrictIdAndAcademicYearIdAndQuarterCodeOrderByUploadedAtDesc(
            Integer districtId, Integer academicYearId, String quarterCode);
}
