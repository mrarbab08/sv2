package com.simplify.repository;

import com.simplify.entity.District;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DistrictRepository extends JpaRepository<District, Integer> {

    List<District> findAllByOrderByDistrictNameAsc();

    List<District> findByStateIdOrderByDistrictNameAsc(Integer stateId);

    List<District> findByIsActiveTrueOrderByDistrictNameAsc();

    List<District> findByStateIdAndIsActiveTrueOrderByDistrictNameAsc(Integer stateId);

    Optional<District> findByDistrictCode(String districtCode);

    boolean existsByDistrictCode(String districtCode);
}
