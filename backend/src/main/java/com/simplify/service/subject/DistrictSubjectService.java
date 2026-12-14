package com.simplify.service.subject;

import com.simplify.dto.subject.DistrictSubjectItemDto;
import com.simplify.dto.subject.DistrictSubjectSyncRequest;
import com.simplify.dto.subject.DistrictSubjectSyncResultDto;
import com.simplify.entity.District;
import com.simplify.entity.DistrictSubject;
import com.simplify.entity.Subject;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.DistrictSubjectRepository;
import com.simplify.repository.SubjectRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DistrictSubjectService {

    private final DistrictRepository districtRepository;
    private final SubjectRepository subjectRepository;
    private final DistrictSubjectRepository districtSubjectRepository;

    public DistrictSubjectService(
            DistrictRepository districtRepository,
            SubjectRepository subjectRepository,
            DistrictSubjectRepository districtSubjectRepository) {
        this.districtRepository = districtRepository;
        this.subjectRepository = subjectRepository;
        this.districtSubjectRepository = districtSubjectRepository;
    }

    public List<DistrictSubjectItemDto> listForDistrict(Integer districtId, boolean activeOnly) {
        if (districtRepository.findById(districtId).isEmpty()) {
            return null;
        }
        return districtSubjectRepository.findByDistrictIdWithSubject(districtId).stream()
                .filter(ds -> !activeOnly || (Boolean.TRUE.equals(ds.getIsActive())
                        && Boolean.TRUE.equals(ds.getSubject().getIsActive())))
                .map(this::toItemDto)
                .toList();
    }

    @Transactional
    public DistrictSubjectSyncResultDto sync(DistrictSubjectSyncRequest request) {
        Integer districtId = request.getDistrictId();
        District district = districtRepository.findById(districtId)
                .orElseThrow(() -> new IllegalArgumentException("District not found: " + districtId));

        List<Integer> desiredSubjectIds = dedupeSubjectIds(request.getSubjectIds());
        validateSubjectIds(desiredSubjectIds);

        String audit = trimAudit(request.getUpdatedBy());
        Set<Integer> desiredSet = new LinkedHashSet<>(desiredSubjectIds);

        List<DistrictSubject> existingLinks =
                districtSubjectRepository.findByDistrict_DistrictIdOrderBySubject_SubjectNameAsc(districtId);
        Map<Integer, DistrictSubject> existingBySubjectId = existingLinks.stream()
                .collect(Collectors.toMap(ds -> ds.getSubject().getSubjectId(), Function.identity()));

        DistrictSubjectSyncResultDto result = new DistrictSubjectSyncResultDto();
        result.setDistrictId(districtId);

        for (DistrictSubject link : existingLinks) {
            Integer subjectId = link.getSubject().getSubjectId();
            if (!desiredSet.contains(subjectId)) {
                districtSubjectRepository.delete(link);
                result.getRemoved().add(subjectId);
            }
        }

        for (Integer subjectId : desiredSubjectIds) {
            DistrictSubject link = existingBySubjectId.get(subjectId);
            if (link == null) {
                Subject subject = subjectRepository.findById(subjectId)
                        .orElseThrow(() -> new IllegalArgumentException("Subject not found: " + subjectId));
                DistrictSubject row = new DistrictSubject();
                row.setDistrict(district);
                row.setSubject(subject);
                row.setIsActive(true);
                applyAudit(row, audit, true);
                districtSubjectRepository.save(row);
                result.getAdded().add(subjectId);
            } else if (Boolean.FALSE.equals(link.getIsActive())) {
                link.setIsActive(true);
                applyAudit(link, audit, false);
                districtSubjectRepository.save(link);
                result.getReactivated().add(subjectId);
            } else if (audit != null) {
                link.setUpdatedBy(audit);
                districtSubjectRepository.save(link);
            }
        }

        List<DistrictSubjectItemDto> subjects = districtSubjectRepository.findByDistrictIdWithSubject(districtId).stream()
                .map(this::toItemDto)
                .toList();
        result.setSubjects(subjects);
        result.setLinkedCount(subjects.size());
        return result;
    }

    private static List<Integer> dedupeSubjectIds(List<Integer> subjectIds) {
        if (subjectIds == null || subjectIds.isEmpty()) {
            return List.of();
        }
        Set<Integer> seen = new LinkedHashSet<>();
        for (Integer subjectId : subjectIds) {
            if (subjectId != null) {
                seen.add(subjectId);
            }
        }
        return new ArrayList<>(seen);
    }

    private void validateSubjectIds(List<Integer> subjectIds) {
        if (subjectIds.isEmpty()) {
            return;
        }
        Set<Integer> foundIds = subjectRepository.findAllById(subjectIds).stream()
                .map(Subject::getSubjectId)
                .collect(Collectors.toSet());
        List<Integer> missing = subjectIds.stream()
                .filter(id -> !foundIds.contains(id))
                .toList();
        if (!missing.isEmpty()) {
            throw new InvalidSubjectIdsException(missing);
        }
    }

    private DistrictSubjectItemDto toItemDto(DistrictSubject ds) {
        Subject subject = ds.getSubject();
        return new DistrictSubjectItemDto(
                ds.getDistrictSubjectId(),
                ds.getDistrict().getDistrictId(),
                subject.getSubjectId(),
                subject.getSubjectCode(),
                subject.getSubjectName(),
                ds.getIsActive());
    }

    private static void applyAudit(DistrictSubject row, String audit, boolean isNew) {
        if (audit == null) {
            return;
        }
        if (isNew) {
            row.setCreatedBy(audit);
        }
        row.setUpdatedBy(audit);
    }

    private static String trimAudit(String updatedBy) {
        if (updatedBy == null || updatedBy.isBlank()) {
            return null;
        }
        String trimmed = updatedBy.trim();
        return trimmed.length() <= 50 ? trimmed : trimmed.substring(0, 50);
    }
}
