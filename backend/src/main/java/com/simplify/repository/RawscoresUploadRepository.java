package com.simplify.repository;

import com.simplify.entity.RawscoresUpload;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RawscoresUploadRepository extends JpaRepository<RawscoresUpload, Integer> {

    List<RawscoresUpload> findAllByOrderByUploadedAtDesc();

    List<RawscoresUpload> findByDistrictIdOrderByUploadedAtDesc(Integer districtId);

    List<RawscoresUpload> findByAcademicYearIdOrderByUploadedAtDesc(Integer academicYearId);

    List<RawscoresUpload> findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc(
            Integer districtId, Integer academicYearId);
}
