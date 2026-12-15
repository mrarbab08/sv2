package com.simplify.repository;

import com.simplify.entity.Observation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ObservationRepository extends JpaRepository<Observation, Integer> {

    List<Observation> findByDistrictIdAndAcademicYearIdAndQuarterCodeOrderByObservationDateDescObservationIdDesc(
            Integer districtId, Integer academicYearId, String quarterCode);

    List<Observation> findByDistrictIdAndAcademicYearIdOrderByObservationDateDescObservationIdDesc(
            Integer districtId, Integer academicYearId);

    List<Observation> findByDistrictIdAndAcademicYearIdAndCampusIdOrderByObservationDateDescObservationIdDesc(
            Integer districtId, Integer academicYearId, Integer campusId);

    List<Observation> findByDistrictIdAndAcademicYearIdAndTeacherIdOrderByObservationDateDescObservationIdDesc(
            Integer districtId, Integer academicYearId, Integer teacherId);

    List<Observation> findByTeacherIdOrderByObservationDateDescObservationIdDesc(Integer teacherId);

    List<Observation> findByTeacherIdAndAcademicYearIdOrderByObservationDateDescObservationIdDesc(
            Integer teacherId, Integer academicYearId);

    long countByTeacherIdAndStatus(Integer teacherId, String status);

    boolean existsByTeacherIdAndAcademicYearId(Integer teacherId, Integer academicYearId);
}
