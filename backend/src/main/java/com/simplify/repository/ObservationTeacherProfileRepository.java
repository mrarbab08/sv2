package com.simplify.repository;

import com.simplify.entity.ObservationTeacherProfile;
import com.simplify.entity.ObservationTeacherProfileId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ObservationTeacherProfileRepository
        extends JpaRepository<ObservationTeacherProfile, ObservationTeacherProfileId> {

    Optional<ObservationTeacherProfile> findByTeacherIdAndAcademicYearId(Integer teacherId, Integer academicYearId);

    Optional<ObservationTeacherProfile> findFirstByTeacherIdOrderByAcademicYearIdDesc(Integer teacherId);

    Optional<ObservationTeacherProfile> findFirstByEmailIgnoreCaseOrderByAcademicYearIdDesc(String email);

    List<ObservationTeacherProfile> findByDistrictIdAndAcademicYearId(Integer districtId, Integer academicYearId);

    List<ObservationTeacherProfile> findByDistrictIdAndAcademicYearIdAndCampusId(
            Integer districtId, Integer academicYearId, Integer campusId);

    List<ObservationTeacherProfile> findByDistrictIdAndAcademicYearIdAndTeacherId(
            Integer districtId, Integer academicYearId, Integer teacherId);

    Optional<ObservationTeacherProfile> findByDistrictIdAndAcademicYearIdAndInstructorIdIgnoreCase(
            Integer districtId, Integer academicYearId, String instructorId);

    Optional<ObservationTeacherProfile> findFirstByDistrictIdAndAcademicYearIdAndEmailIgnoreCase(
            Integer districtId, Integer academicYearId, String email);
}
