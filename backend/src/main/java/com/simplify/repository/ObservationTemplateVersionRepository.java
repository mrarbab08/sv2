package com.simplify.repository;

import com.simplify.entity.ObservationTemplateVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ObservationTemplateVersionRepository extends JpaRepository<ObservationTemplateVersion, Integer> {

    List<ObservationTemplateVersion> findByTemplateIdOrderByVersionDesc(Integer templateId);

    Optional<ObservationTemplateVersion> findFirstByTemplateIdOrderByVersionDesc(Integer templateId);

    List<ObservationTemplateVersion> findAllByOrderByTemplateIdAscVersionDesc();

    void deleteByTemplateId(Integer templateId);
}
