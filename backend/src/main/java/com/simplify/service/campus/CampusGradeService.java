package com.simplify.service.campus;

import com.simplify.dto.campus.CampusGradeSyncRequest;
import com.simplify.dto.campus.CampusGradeSyncResultDto;
import com.simplify.entity.Campus;
import com.simplify.entity.CampusGrade;
import com.simplify.entity.Grade;
import com.simplify.repository.CampusGradeRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.GradeRepository;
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
public class CampusGradeService {

    private final DistrictRepository districtRepository;
    private final CampusRepository campusRepository;
    private final GradeRepository gradeRepository;
    private final CampusGradeRepository campusGradeRepository;

    public CampusGradeService(
            DistrictRepository districtRepository,
            CampusRepository campusRepository,
            GradeRepository gradeRepository,
            CampusGradeRepository campusGradeRepository) {
        this.districtRepository = districtRepository;
        this.campusRepository = campusRepository;
        this.gradeRepository = gradeRepository;
        this.campusGradeRepository = campusGradeRepository;
    }

    @Transactional
    public CampusGradeSyncResultDto sync(CampusGradeSyncRequest request) {
        Integer districtId = request.getDistrictId();
        Integer campusId = request.getCampusId();

        if (districtRepository.findById(districtId).isEmpty()) {
            throw new IllegalArgumentException("District not found: " + districtId);
        }

        Campus campus = campusRepository.findById(campusId)
                .orElseThrow(() -> new IllegalArgumentException("Campus not found: " + campusId));
        if (!districtId.equals(campus.getDistrictId())) {
            throw new IllegalArgumentException("Campus does not belong to district: " + districtId);
        }

        List<Integer> desiredGradeIds = dedupeGradeIds(request.getGradeIds());
        validateGradeIds(desiredGradeIds);

        String audit = trimAudit(request.getUpdatedBy());
        Set<Integer> desiredSet = new LinkedHashSet<>(desiredGradeIds);

        List<CampusGrade> existingLinks = campusGradeRepository.findByCampusIdOrderByGradeIdAsc(campusId);
        Map<Integer, CampusGrade> existingByGradeId = existingLinks.stream()
                .collect(Collectors.toMap(CampusGrade::getGradeId, Function.identity()));

        CampusGradeSyncResultDto result = new CampusGradeSyncResultDto();
        result.setDistrictId(districtId);
        result.setCampusId(campusId);

        for (CampusGrade link : existingLinks) {
            Integer gradeId = link.getGradeId();
            if (!desiredSet.contains(gradeId)) {
                campusGradeRepository.delete(link);
                result.getRemoved().add(gradeId);
            }
        }

        for (Integer gradeId : desiredGradeIds) {
            CampusGrade link = existingByGradeId.get(gradeId);
            if (link == null) {
                if (gradeRepository.findById(gradeId).isEmpty()) {
                    throw new IllegalArgumentException("Grade not found: " + gradeId);
                }
                CampusGrade row = new CampusGrade();
                row.setDistrictId(districtId);
                row.setCampusId(campusId);
                row.setGradeId(gradeId);
                row.setIsActive(true);
                applyAudit(row, audit, true);
                campusGradeRepository.save(row);
                result.getAdded().add(gradeId);
            } else if (Boolean.FALSE.equals(link.getIsActive())) {
                link.setIsActive(true);
                applyAudit(link, audit, false);
                campusGradeRepository.save(link);
                result.getReactivated().add(gradeId);
            } else if (audit != null) {
                link.setUpdatedBy(audit);
                campusGradeRepository.save(link);
            }
        }

        List<Object[]> rows = campusGradeRepository.findAllDetailRowsFiltered(districtId, campusId, 0);
        result.setGrades(CampusGradeMapper.toItemDtos(rows));
        result.setLinkedCount(result.getGrades().size());
        return result;
    }

    private static List<Integer> dedupeGradeIds(List<Integer> gradeIds) {
        if (gradeIds == null || gradeIds.isEmpty()) {
            return List.of();
        }
        Set<Integer> seen = new LinkedHashSet<>();
        for (Integer gradeId : gradeIds) {
            if (gradeId != null) {
                seen.add(gradeId);
            }
        }
        return new ArrayList<>(seen);
    }

    private void validateGradeIds(List<Integer> gradeIds) {
        if (gradeIds.isEmpty()) {
            return;
        }
        Set<Integer> foundIds = gradeRepository.findAllById(gradeIds).stream()
                .map(Grade::getGradeId)
                .collect(Collectors.toSet());
        List<Integer> missing = gradeIds.stream()
                .filter(id -> !foundIds.contains(id))
                .toList();
        if (!missing.isEmpty()) {
            throw new InvalidGradeIdsException(missing);
        }
    }

    private static void applyAudit(CampusGrade row, String audit, boolean isNew) {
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
