package com.simplify.service.growth;

import com.simplify.entity.AccountabilityCutPoint;
import com.simplify.repository.AccountabilityCutPointRepository;
import com.simplify.repository.CampusRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Resolves A–F letter grades from CS (STAAR Performance) and growth using district cut points.
 */
@Service
public class AccountabilityGradeService {

    private static final List<String> LETTER_ORDER = List.of("A", "B", "C", "D");

    private final AccountabilityCutPointRepository cutPointRepository;
    private final CampusRepository campusRepository;

    public AccountabilityGradeService(
            AccountabilityCutPointRepository cutPointRepository,
            CampusRepository campusRepository) {
        this.cutPointRepository = cutPointRepository;
        this.campusRepository = campusRepository;
    }

    /**
     * When {@code campusCode} is set, uses that campus's category.
     * Otherwise uses {@code campusCategoryId}.
     * Returns empty if neither can resolve a category (e.g. district-wide with no category filter).
     */
    public Optional<Integer> resolveCampusCategoryId(
            Integer districtId, String campusCode, Integer campusCategoryId) {
        if (campusCode != null && !campusCode.isBlank()) {
            return campusRepository.findByDistrictIdAndCampusCode(districtId, campusCode.trim())
                    .map(c -> c.getCampusCategoryId());
        }
        return Optional.ofNullable(campusCategoryId);
    }

    @Transactional(readOnly = true)
    public String resolveCsGrade(
            Integer districtId, Integer campusCategoryId, Integer academicYearId, BigDecimal cs) {
        return resolveLetterGrade(
                districtId, campusCategoryId, academicYearId,
                AccountabilityCutPoint.DOMAIN_STAAR_PERFORMANCE, cs);
    }

    @Transactional(readOnly = true)
    public String resolveGrowthGrade(
            Integer districtId, Integer campusCategoryId, Integer academicYearId, BigDecimal growth) {
        return resolveLetterGrade(
                districtId, campusCategoryId, academicYearId,
                AccountabilityCutPoint.DOMAIN_ACADEMIC_GROWTH, growth);
    }

    private String resolveLetterGrade(
            Integer districtId,
            Integer campusCategoryId,
            Integer academicYearId,
            String domain,
            BigDecimal score) {
        if (districtId == null || campusCategoryId == null || score == null) {
            return null;
        }
        List<AccountabilityCutPoint> points = loadCutPoints(districtId, campusCategoryId, academicYearId);
        List<AccountabilityCutPoint> forDomain = points.stream()
                .filter(p -> domain.equalsIgnoreCase(p.getDomain()))
                .toList();
        if (forDomain.isEmpty()) {
            return null;
        }
        // Highest letter whose MinScore <= score (A before B before C before D)
        for (String letter : LETTER_ORDER) {
            Optional<AccountabilityCutPoint> cut = forDomain.stream()
                    .filter(p -> letter.equalsIgnoreCase(p.getLetterGrade()))
                    .findFirst();
            if (cut.isPresent() && score.compareTo(cut.get().getMinScore()) >= 0) {
                return letter.toUpperCase(Locale.ROOT);
            }
        }
        return "F";
    }

    private List<AccountabilityCutPoint> loadCutPoints(
            Integer districtId, Integer campusCategoryId, Integer academicYearId) {
        if (academicYearId != null) {
            List<AccountabilityCutPoint> yearSpecific =
                    cutPointRepository.findByDistrictIdAndCampusCategoryIdAndAcademicYearIdAndIsActiveTrue(
                            districtId, campusCategoryId, academicYearId);
            if (!yearSpecific.isEmpty()) {
                return yearSpecific;
            }
        }
        return cutPointRepository.findByDistrictIdAndCampusCategoryIdAndAcademicYearIdIsNullAndIsActiveTrue(
                districtId, campusCategoryId);
    }
}
