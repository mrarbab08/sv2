package com.simplify.repository;

import com.simplify.entity.DistrictQuarter;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DistrictQuarterRepository extends JpaRepository<DistrictQuarter, Integer> {

    Optional<DistrictQuarter> findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
            Integer districtId, Integer academicYearId, String quarterCode);

    List<DistrictQuarter> findByDistrictIdAndAcademicYearIdOrderBySortOrderAscQuarterCodeAsc(
            Integer districtId, Integer academicYearId);

    List<DistrictQuarter> findByDistrictIdAndAcademicYearIdOrderBySortOrderAscDistrictQuarterIdAsc(
            Integer districtId, Integer academicYearId);

    List<DistrictQuarter> findByDistrictIdAndAcademicYearIdAndIsActiveTrueOrderBySortOrderAscQuarterCodeAsc(
            Integer districtId, Integer academicYearId);

    List<DistrictQuarter> findByDistrictIdAndAcademicYearIdAndIsActiveTrueOrderBySortOrderAscDistrictQuarterIdAsc(
            Integer districtId, Integer academicYearId);

    List<DistrictQuarter> findByDistrictIdOrderByAcademicYearIdAscSortOrderAscQuarterCodeAsc(Integer districtId);

    List<DistrictQuarter> findByDistrictIdAndIsActiveTrueOrderByAcademicYearIdAscSortOrderAscQuarterCodeAsc(
            Integer districtId);

    List<DistrictQuarter> findByAcademicYearIdOrderByDistrictIdAscSortOrderAscQuarterCodeAsc(Integer academicYearId);

    List<DistrictQuarter> findByAcademicYearIdAndIsActiveTrueOrderByDistrictIdAscSortOrderAscQuarterCodeAsc(
            Integer academicYearId);

    List<DistrictQuarter> findAllByOrderByDistrictIdAscAcademicYearIdAscSortOrderAscQuarterCodeAsc();
}
