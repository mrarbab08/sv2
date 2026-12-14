package com.simplify.repository;

import com.simplify.entity.ObservationTeacherAlias;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ObservationTeacherAliasRepository
        extends JpaRepository<ObservationTeacherAlias, Integer> {

    List<ObservationTeacherAlias> findByDistrictIdAndAcademicYearId(Integer districtId, Integer academicYearId);

    List<ObservationTeacherAlias> findByDistrictIdAndAcademicYearIdAndTeacherId(
            Integer districtId, Integer academicYearId, Integer teacherId);

    List<ObservationTeacherAlias> findByDistrictIdAndAcademicYearIdAndInstructorIdIgnoreCase(
            Integer districtId, Integer academicYearId, String instructorId);
}
