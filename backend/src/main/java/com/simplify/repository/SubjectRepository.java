package com.simplify.repository;

import com.simplify.entity.Subject;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubjectRepository extends JpaRepository<Subject, Integer> {

    List<Subject> findAllByOrderBySubjectNameAsc();

    List<Subject> findByIsActiveTrueOrderBySubjectNameAsc();

    Optional<Subject> findBySubjectCodeIgnoreCase(String subjectCode);

    boolean existsBySubjectCodeIgnoreCase(String subjectCode);

    boolean existsBySubjectCodeIgnoreCaseAndSubjectIdNot(String subjectCode, Integer subjectId);
}
