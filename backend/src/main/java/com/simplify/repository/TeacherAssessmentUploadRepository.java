package com.simplify.repository;

import com.simplify.entity.TeacherAssessmentUpload;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TeacherAssessmentUploadRepository extends JpaRepository<TeacherAssessmentUpload, Integer> {

    List<TeacherAssessmentUpload> findAllByOrderByUploadedAtDesc();

    List<TeacherAssessmentUpload> findByDistrictIdOrderByUploadedAtDesc(Integer districtId);

    List<TeacherAssessmentUpload> findByAcademicYearIdOrderByUploadedAtDesc(Integer academicYearId);

    List<TeacherAssessmentUpload> findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc(
            Integer districtId, Integer academicYearId);
}
