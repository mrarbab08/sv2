package com.simplify.repository;

import com.simplify.entity.ObservationTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ObservationTemplateRepository extends JpaRepository<ObservationTemplate, Integer> {

    List<ObservationTemplate> findAllByOrderByNameAsc();

    Optional<ObservationTemplate> findByTemplateKey(String templateKey);

    Optional<ObservationTemplate> findByTemplateId(Integer templateId);
}
