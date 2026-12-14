package com.simplify.repository;

import com.simplify.entity.AccountabilityCutPoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AccountabilityCutPointRepository extends JpaRepository<AccountabilityCutPoint, Integer> {

    List<AccountabilityCutPoint> findByDistrictIdAndCampusCategoryIdAndAcademicYearIdIsNullAndIsActiveTrue(
            Integer districtId, Integer campusCategoryId);

    List<AccountabilityCutPoint> findByDistrictIdAndCampusCategoryIdAndAcademicYearIdAndIsActiveTrue(
            Integer districtId, Integer campusCategoryId, Integer academicYearId);
}
