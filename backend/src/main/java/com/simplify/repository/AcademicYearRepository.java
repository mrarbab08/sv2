package com.simplify.repository;

import com.simplify.entity.AcademicYear;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AcademicYearRepository extends JpaRepository<AcademicYear, Integer> {

    List<AcademicYear> findAllByOrderByStartDateDesc();

    List<AcademicYear> findByIsActiveTrueOrderByStartDateDesc();

    Optional<AcademicYear> findByYearLabel(String yearLabel);

    boolean existsByYearLabel(String yearLabel);
}
