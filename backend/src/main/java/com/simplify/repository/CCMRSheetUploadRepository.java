package com.simplify.repository;

import com.simplify.entity.CCMRSheetUpload;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CCMRSheetUploadRepository extends JpaRepository<CCMRSheetUpload, Integer> {

    List<CCMRSheetUpload> findAllByOrderByUploadedAtDesc();

    List<CCMRSheetUpload> findByDistrictIdOrderByUploadedAtDesc(Integer districtId);

    List<CCMRSheetUpload> findByAcademicYearIdOrderByUploadedAtDesc(Integer academicYearId);

    List<CCMRSheetUpload> findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc(
            Integer districtId, Integer academicYearId);
}
