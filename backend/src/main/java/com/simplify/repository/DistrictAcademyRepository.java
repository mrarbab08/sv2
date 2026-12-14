package com.simplify.repository;

import com.simplify.entity.DistrictAcademy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DistrictAcademyRepository extends JpaRepository<DistrictAcademy, Integer> {

    Optional<DistrictAcademy> findByDistrictIdAndAcademyCodeIgnoreCase(Integer districtId, String academyCode);

    List<DistrictAcademy> findByDistrictIdOrderBySortOrderAscAcademyCodeAsc(Integer districtId);

    List<DistrictAcademy> findByDistrictIdAndIsActiveTrueOrderBySortOrderAscAcademyCodeAsc(Integer districtId);

    List<DistrictAcademy> findAllByOrderByDistrictIdAscSortOrderAscAcademyCodeAsc();
}
