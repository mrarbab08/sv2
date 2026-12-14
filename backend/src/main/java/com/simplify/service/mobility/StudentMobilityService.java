package com.simplify.service.mobility;

import com.simplify.dto.mobility.StudentQuarterMobilityRequest;
import com.simplify.dto.mobility.StudentQuarterMobilityResponse;
import com.simplify.entity.Campus;
import com.simplify.entity.DistrictQuarter;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.StudentGrowthRecordRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

@Service
public class StudentMobilityService {

    private final StudentGrowthRecordRepository growthRecordRepository;
    private final DistrictRepository districtRepository;
    private final AcademicYearRepository academicYearRepository;
    private final DistrictQuarterRepository districtQuarterRepository;
    private final CampusRepository campusRepository;

    public StudentMobilityService(
            StudentGrowthRecordRepository growthRecordRepository,
            DistrictRepository districtRepository,
            AcademicYearRepository academicYearRepository,
            DistrictQuarterRepository districtQuarterRepository,
            CampusRepository campusRepository) {
        this.growthRecordRepository = growthRecordRepository;
        this.districtRepository = districtRepository;
        this.academicYearRepository = academicYearRepository;
        this.districtQuarterRepository = districtQuarterRepository;
        this.campusRepository = campusRepository;
    }

    @Transactional(readOnly = true)
    public StudentQuarterMobilityResponse compareToPreviousQuarter(StudentQuarterMobilityRequest request) {
        Integer districtId = request.getDistrictId();
        Integer academicYearId = request.getAcademicYearId();
        String quarterRaw = request.getQuarterCode() != null ? request.getQuarterCode().trim() : "";
        String normalizedCampusCode = normalizeOptional(request.getCampusCode());

        if (!districtRepository.existsById(districtId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "District not found: " + districtId);
        }
        if (academicYearRepository.findById(academicYearId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Academic year not found: " + academicYearId);
        }
        if (quarterRaw.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quarterCode is required");
        }

        DistrictQuarter currentQuarter = districtQuarterRepository
                .findByDistrictIdAndAcademicYearIdAndQuarterCodeIgnoreCase(
                        districtId, academicYearId, quarterRaw)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "District quarter not found for code: " + quarterRaw));

        // Resolve to stored CampusCode so SQL can use equality (index-friendly), not COLLATE/LTRIM.
        String resolvedCampusCode = normalizedCampusCode;
        if (normalizedCampusCode != null) {
            resolvedCampusCode = campusRepository
                    .findByDistrictIdAndCampusCodeIgnoreCase(districtId, normalizedCampusCode)
                    .map(Campus::getCampusCode)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Campus not found in district: " + normalizedCampusCode));
        }

        Optional<DistrictQuarter> previousQuarter = resolvePreviousQuarter(districtId, academicYearId, currentQuarter);
        String previousCode = previousQuarter.map(DistrictQuarter::getQuarterCode).orElse(null);
        boolean comparisonAvailable = previousCode != null;

        List<Object[]> rows = growthRecordRepository.findQuarterStudentMobilityCounts(
                districtId,
                academicYearId,
                currentQuarter.getQuarterCode(),
                previousCode,
                resolvedCampusCode);

        long currentTotal = 0L;
        long previousTotal = 0L;
        long incoming = 0L;
        long outgoing = 0L;
        long retained = 0L;
        if (!rows.isEmpty() && rows.get(0) != null) {
            Object[] row = rows.get(0);
            currentTotal = toLong(row[0]);
            previousTotal = toLong(row[1]);
            incoming = toLong(row[2]);
            outgoing = toLong(row[3]);
            retained = toLong(row[4]);
        }

        StudentQuarterMobilityResponse response = new StudentQuarterMobilityResponse();
        response.setDistrictId(districtId);
        response.setAcademicYearId(academicYearId);
        response.setCampusCode(resolvedCampusCode);
        response.setCurrentQuarterCode(currentQuarter.getQuarterCode());
        response.setPreviousQuarterCode(previousCode);
        response.setComparisonAvailable(comparisonAvailable);
        response.setTotalStudents(currentTotal);
        if (comparisonAvailable) {
            response.setPreviousTotalStudents(previousTotal);
            response.setIncomingStudents(incoming);
            response.setOutgoingStudents(outgoing);
            response.setRetainedStudents(retained);
            response.setNetChange(incoming - outgoing);
        }
        return response;
    }

    private Optional<DistrictQuarter> resolvePreviousQuarter(
            Integer districtId, Integer academicYearId, DistrictQuarter current) {
        List<DistrictQuarter> quarters = districtQuarterRepository
                .findByDistrictIdAndAcademicYearIdAndIsActiveTrueOrderBySortOrderAscDistrictQuarterIdAsc(
                        districtId, academicYearId);
        if (quarters.isEmpty()) {
            quarters = districtQuarterRepository
                    .findByDistrictIdAndAcademicYearIdOrderBySortOrderAscDistrictQuarterIdAsc(
                            districtId, academicYearId);
        }
        for (int i = 0; i < quarters.size(); i++) {
            DistrictQuarter q = quarters.get(i);
            if (q.getDistrictQuarterId().equals(current.getDistrictQuarterId())
                    || q.getQuarterCode().equalsIgnoreCase(current.getQuarterCode())) {
                return i > 0 ? Optional.of(quarters.get(i - 1)) : Optional.empty();
            }
        }
        return Optional.empty();
    }

    private static String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static long toLong(Object value) {
        if (value == null) {
            return 0L;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(value.toString());
    }
}
