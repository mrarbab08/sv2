package com.simplify.repository;

import com.simplify.entity.CampusAttendanceUpload;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CampusAttendanceUploadRepository extends JpaRepository<CampusAttendanceUpload, Integer> {

    List<CampusAttendanceUpload> findAllByOrderByUploadedAtDesc();

    List<CampusAttendanceUpload> findByDistrictIdOrderByUploadedAtDesc(Integer districtId);

    List<CampusAttendanceUpload> findByAcademicYearIdOrderByUploadedAtDesc(Integer academicYearId);

    List<CampusAttendanceUpload> findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc(
            Integer districtId, Integer academicYearId);
}
