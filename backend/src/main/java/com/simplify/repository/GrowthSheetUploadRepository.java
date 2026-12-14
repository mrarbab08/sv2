package com.simplify.repository;

import com.simplify.entity.GrowthSheetUpload;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GrowthSheetUploadRepository extends JpaRepository<GrowthSheetUpload, Integer> {

    Optional<GrowthSheetUpload> findByDistrictIdAndAcademicYearIdAndQuarterCode(
            Integer districtId, Integer academicYearId, String quarterCode);

    List<GrowthSheetUpload> findAllByOrderByUploadedAtDesc();

    List<GrowthSheetUpload> findByDistrictIdOrderByUploadedAtDesc(Integer districtId);

    List<GrowthSheetUpload> findByAcademicYearIdOrderByUploadedAtDesc(Integer academicYearId);

    List<GrowthSheetUpload> findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc(
            Integer districtId, Integer academicYearId);

    List<GrowthSheetUpload> findByDistrictIdAndAcademicYearIdAndQuarterCodeOrderByUploadedAtDesc(
            Integer districtId, Integer academicYearId, String quarterCode);
}
