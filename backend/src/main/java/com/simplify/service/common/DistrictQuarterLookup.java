package com.simplify.service.common;

import com.simplify.entity.DistrictQuarter;
import com.simplify.repository.DistrictQuarterRepository;

import java.util.Optional;

public final class DistrictQuarterLookup {

    private DistrictQuarterLookup() {
    }

    public static boolean quarterExists(
            DistrictQuarterRepository repository,
            Integer districtId,
            Integer academicYearId,
            String quarterCode) {
        return findQuarter(repository, districtId, academicYearId, quarterCode).isPresent();
    }

    public static String resolveQuarterCode(
            DistrictQuarterRepository repository,
            Integer districtId,
            Integer academicYearId,
            String quarterCode) {
        String trimmed = quarterCode != null ? quarterCode.trim() : "";
        Optional<DistrictQuarter> match = findQuarter(repository, districtId, academicYearId, trimmed);
        if (match.isEmpty()) {
            return trimmed;
        }
        return match.get().getQuarterCode();
    }

    private static Optional<DistrictQuarter> findQuarter(
            DistrictQuarterRepository repository,
            Integer districtId,
            Integer academicYearId,
            String quarterCode) {
        String trimmed = quarterCode != null ? quarterCode.trim() : "";
        return repository.findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                districtId, academicYearId, trimmed);
    }
}
