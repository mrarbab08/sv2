package com.simplify.repository;

import com.simplify.entity.ObservationUpload;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ObservationUploadRepository extends JpaRepository<ObservationUpload, Integer> {

    List<ObservationUpload> findByDistrictIdOrderByUploadedAtDesc(Integer districtId);

    List<ObservationUpload> findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc(
            Integer districtId, Integer academicYearId);
}
