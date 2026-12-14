package com.simplify.repository;

import com.simplify.entity.Grade;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GradeRepository extends JpaRepository<Grade, Integer> {

    List<Grade> findAllByOrderBySortOrderAscGradeCodeAsc();

    List<Grade> findByIsActiveTrueOrderBySortOrderAscGradeCodeAsc();

    Optional<Grade> findByGradeCode(String gradeCode);

    boolean existsByGradeCode(String gradeCode);
}
