package com.simplify.repository;

import com.simplify.entity.IndividualAttendanceUpload;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IndividualAttendanceUploadRepository extends JpaRepository<IndividualAttendanceUpload, Integer> {

    List<IndividualAttendanceUpload> findAllByOrderByUploadedAtDesc();

    List<IndividualAttendanceUpload> findByDistrictIdOrderByUploadedAtDesc(Integer districtId);

    List<IndividualAttendanceUpload> findByAcademicYearIdOrderByUploadedAtDesc(Integer academicYearId);

    List<IndividualAttendanceUpload> findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc(
            Integer districtId, Integer academicYearId);

    List<IndividualAttendanceUpload> findByDistrictIdAndAcademicYearIdAndQuarterCodeOrderByUploadedAtDesc(
            Integer districtId, Integer academicYearId, String quarterCode);
}
