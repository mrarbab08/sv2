package com.simplify.repository;

import com.simplify.entity.Campus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CampusRepository extends JpaRepository<Campus, Integer> {

    Optional<Campus> findByDistrictIdAndCampusCode(Integer districtId, String campusCode);

    Optional<Campus> findByDistrictIdAndCampusCodeIgnoreCase(Integer districtId, String campusCode);

    List<Campus> findByDistrictIdOrderByCampusNameAsc(Integer districtId);

    List<Campus> findByDistrictIdAndIsActiveTrueOrderByCampusNameAsc(Integer districtId);

    List<Campus> findAllByOrderByCampusNameAsc();

    List<Campus> findByIsActiveTrueOrderByCampusNameAsc();
}
