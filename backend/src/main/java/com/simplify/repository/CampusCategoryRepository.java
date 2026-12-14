package com.simplify.repository;

import com.simplify.entity.CampusCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CampusCategoryRepository extends JpaRepository<CampusCategory, Integer> {

    List<CampusCategory> findAllByOrderByCategoryNameAsc();

    List<CampusCategory> findByIsActiveTrueOrderByCategoryNameAsc();

    Optional<CampusCategory> findByCategoryCode(String categoryCode);

    @Query("SELECT cc FROM CampusCategory cc WHERE LOWER(cc.categoryCode) = LOWER(:categoryCode)")
    Optional<CampusCategory> findByCategoryCodeIgnoreCase(@Param("categoryCode") String categoryCode);

    boolean existsByCategoryCode(String categoryCode);
}
