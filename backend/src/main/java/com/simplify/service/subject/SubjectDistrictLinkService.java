package com.simplify.service.subject;

import com.simplify.entity.District;
import com.simplify.entity.DistrictSubject;
import com.simplify.entity.Subject;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.DistrictSubjectRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class SubjectDistrictLinkService {

    @PersistenceContext
    private EntityManager entityManager;

    private final DistrictRepository districtRepository;
    private final DistrictSubjectRepository districtSubjectRepository;

    public SubjectDistrictLinkService(
            DistrictRepository districtRepository, DistrictSubjectRepository districtSubjectRepository) {
        this.districtRepository = districtRepository;
        this.districtSubjectRepository = districtSubjectRepository;
    }

    @Transactional
    public Subject saveNewSubjectWithDistrictLinks(Subject subject, List<Integer> districtIds, String audit) {
        entityManager.persist(subject);
        entityManager.flush();
        linkDistrictsInternal(subject, districtIds, audit);
        return subject;
    }

    @Transactional
    public Subject mergeCatalogSubject(Subject subject) {
        return entityManager.merge(subject);
    }

    @Transactional
    public void linkDistrictsToExistingSubject(Integer subjectId, List<Integer> districtIds, String audit) {
        Subject subject = entityManager.find(Subject.class, subjectId);
        if (subject == null) {
            throw new IllegalArgumentException("Subject not found: " + subjectId);
        }
        linkDistrictsInternal(subject, districtIds, audit);
    }

    @Transactional
    public void unlink(Integer subjectId, Integer districtId) {
        Subject subject = entityManager.find(Subject.class, subjectId);
        if (subject == null) {
            throw new IllegalArgumentException("Subject not found: " + subjectId);
        }
        districtSubjectRepository.deleteByDistrict_DistrictIdAndSubject_SubjectId(districtId, subjectId);
    }

    @Transactional
    public Optional<Map<String, Object>> patchDistrictSubject(
            Integer districtSubjectId, Integer districtId, Boolean isActive, String updatedBy) {
        return districtSubjectRepository
                .findById(districtSubjectId)
                .filter(ds -> ds.getDistrict().getDistrictId().equals(districtId))
                .map(ds -> {
                    if (isActive != null) {
                        ds.setIsActive(isActive);
                    }
                    if (updatedBy != null && !updatedBy.isBlank()) {
                        ds.setUpdatedBy(trimMax(updatedBy.trim(), 50));
                    }
                    DistrictSubject saved = districtSubjectRepository.save(ds);
                    return toSnapshot(saved);
                });
    }

    private void linkDistrictsInternal(Subject subject, List<Integer> districtIds, String audit) {
        if (districtIds == null || districtIds.isEmpty()) {
            return;
        }
        Set<Integer> seen = new LinkedHashSet<>();
        for (Integer districtId : districtIds) {
            if (districtId == null || !seen.add(districtId)) {
                continue;
            }
            District district =
                    districtRepository.findById(districtId).orElseThrow(() -> new IllegalArgumentException("District not found: " + districtId));
            if (districtSubjectRepository.existsByDistrict_DistrictIdAndSubject_SubjectId(districtId, subject.getSubjectId())) {
                continue;
            }
            DistrictSubject row = new DistrictSubject();
            row.setDistrict(district);
            row.setSubject(subject);
            row.setIsActive(true);
            if (audit != null && !audit.isBlank()) {
                String a = trimMax(audit.trim(), 50);
                row.setCreatedBy(a);
                row.setUpdatedBy(a);
            }
            districtSubjectRepository.save(row);
        }
    }

    private static Map<String, Object> toSnapshot(DistrictSubject ds) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("districtSubjectId", ds.getDistrictSubjectId());
        m.put("districtId", ds.getDistrict().getDistrictId());
        m.put("subjectId", ds.getSubject().getSubjectId());
        m.put("isActive", ds.getIsActive());
        return m;
    }

    private static String trimMax(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
