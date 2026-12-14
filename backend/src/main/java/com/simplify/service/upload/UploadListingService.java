package com.simplify.service.upload;

import com.simplify.entity.CCMRSheetUpload;
import com.simplify.entity.CampusAttendanceUpload;
import com.simplify.entity.GrowthSheetUpload;
import com.simplify.entity.IndividualAttendanceUpload;
import com.simplify.entity.RawscoresUpload;
import com.simplify.entity.StudentStandardsUpload;
import com.simplify.entity.TeacherAssessmentUpload;
import com.simplify.repository.CCMRSheetUploadRepository;
import com.simplify.repository.CampusAttendanceUploadRepository;
import com.simplify.repository.GrowthSheetUploadRepository;
import com.simplify.repository.IndividualAttendanceUploadRepository;
import com.simplify.repository.RawscoresUploadRepository;
import com.simplify.repository.StudentStandardsUploadRepository;
import com.simplify.repository.TeacherAssessmentUploadRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UploadListingService {

    private final GrowthSheetUploadRepository growthSheetUploadRepository;
    private final IndividualAttendanceUploadRepository individualAttendanceUploadRepository;
    private final CampusAttendanceUploadRepository campusAttendanceUploadRepository;
    private final CCMRSheetUploadRepository ccmrSheetUploadRepository;
    private final StudentStandardsUploadRepository studentStandardsUploadRepository;
    private final TeacherAssessmentUploadRepository teacherAssessmentUploadRepository;
    private final RawscoresUploadRepository rawscoresUploadRepository;

    public UploadListingService(
            GrowthSheetUploadRepository growthSheetUploadRepository,
            IndividualAttendanceUploadRepository individualAttendanceUploadRepository,
            CampusAttendanceUploadRepository campusAttendanceUploadRepository,
            CCMRSheetUploadRepository ccmrSheetUploadRepository,
            StudentStandardsUploadRepository studentStandardsUploadRepository,
            TeacherAssessmentUploadRepository teacherAssessmentUploadRepository,
            RawscoresUploadRepository rawscoresUploadRepository) {
        this.growthSheetUploadRepository = growthSheetUploadRepository;
        this.individualAttendanceUploadRepository = individualAttendanceUploadRepository;
        this.campusAttendanceUploadRepository = campusAttendanceUploadRepository;
        this.ccmrSheetUploadRepository = ccmrSheetUploadRepository;
        this.studentStandardsUploadRepository = studentStandardsUploadRepository;
        this.teacherAssessmentUploadRepository = teacherAssessmentUploadRepository;
        this.rawscoresUploadRepository = rawscoresUploadRepository;
    }

    @Transactional(readOnly = true)
    public List<GrowthSheetUpload> listGrowthSheetUploads(
            Integer districtId, Integer academicYearId, String quarterCode) {
        String quarter = trimToNull(quarterCode);
        if (districtId != null && academicYearId != null && quarter != null) {
            return growthSheetUploadRepository
                    .findByDistrictIdAndAcademicYearIdAndQuarterCodeOrderByUploadedAtDesc(
                            districtId, academicYearId, quarter);
        }
        if (districtId != null && academicYearId != null) {
            return growthSheetUploadRepository
                    .findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc(districtId, academicYearId);
        }
        if (districtId != null) {
            return growthSheetUploadRepository.findByDistrictIdOrderByUploadedAtDesc(districtId);
        }
        if (academicYearId != null) {
            return growthSheetUploadRepository.findByAcademicYearIdOrderByUploadedAtDesc(academicYearId);
        }
        return growthSheetUploadRepository.findAllByOrderByUploadedAtDesc();
    }

    @Transactional(readOnly = true)
    public List<IndividualAttendanceUpload> listIndividualAttendanceUploads(
            Integer districtId, Integer academicYearId, String quarterCode) {
        return listQuarterScoped(
                districtId,
                academicYearId,
                quarterCode,
                individualAttendanceUploadRepository::findByDistrictIdAndAcademicYearIdAndQuarterCodeOrderByUploadedAtDesc,
                individualAttendanceUploadRepository::findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc,
                individualAttendanceUploadRepository::findByDistrictIdOrderByUploadedAtDesc,
                individualAttendanceUploadRepository::findByAcademicYearIdOrderByUploadedAtDesc,
                individualAttendanceUploadRepository::findAllByOrderByUploadedAtDesc);
    }

    @Transactional(readOnly = true)
    public List<StudentStandardsUpload> listStudentStandardsUploads(
            Integer districtId, Integer academicYearId, String quarterCode) {
        return listQuarterScoped(
                districtId,
                academicYearId,
                quarterCode,
                studentStandardsUploadRepository::findByDistrictIdAndAcademicYearIdAndQuarterCodeOrderByUploadedAtDesc,
                studentStandardsUploadRepository::findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc,
                studentStandardsUploadRepository::findByDistrictIdOrderByUploadedAtDesc,
                studentStandardsUploadRepository::findByAcademicYearIdOrderByUploadedAtDesc,
                studentStandardsUploadRepository::findAllByOrderByUploadedAtDesc);
    }

    @Transactional(readOnly = true)
    public List<CampusAttendanceUpload> listCampusAttendanceUploads(Integer districtId, Integer academicYearId) {
        return listYearScoped(
                districtId,
                academicYearId,
                campusAttendanceUploadRepository::findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc,
                campusAttendanceUploadRepository::findByDistrictIdOrderByUploadedAtDesc,
                campusAttendanceUploadRepository::findByAcademicYearIdOrderByUploadedAtDesc,
                campusAttendanceUploadRepository::findAllByOrderByUploadedAtDesc);
    }

    @Transactional(readOnly = true)
    public List<CCMRSheetUpload> listCcmrSheetUploads(Integer districtId, Integer academicYearId) {
        return listYearScoped(
                districtId,
                academicYearId,
                ccmrSheetUploadRepository::findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc,
                ccmrSheetUploadRepository::findByDistrictIdOrderByUploadedAtDesc,
                ccmrSheetUploadRepository::findByAcademicYearIdOrderByUploadedAtDesc,
                ccmrSheetUploadRepository::findAllByOrderByUploadedAtDesc);
    }

    @Transactional(readOnly = true)
    public List<TeacherAssessmentUpload> listTeacherAssessmentUploads(Integer districtId, Integer academicYearId) {
        return listYearScoped(
                districtId,
                academicYearId,
                teacherAssessmentUploadRepository::findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc,
                teacherAssessmentUploadRepository::findByDistrictIdOrderByUploadedAtDesc,
                teacherAssessmentUploadRepository::findByAcademicYearIdOrderByUploadedAtDesc,
                teacherAssessmentUploadRepository::findAllByOrderByUploadedAtDesc);
    }

    @Transactional(readOnly = true)
    public List<RawscoresUpload> listRawscoresUploads(Integer districtId, Integer academicYearId) {
        return listYearScoped(
                districtId,
                academicYearId,
                rawscoresUploadRepository::findByDistrictIdAndAcademicYearIdOrderByUploadedAtDesc,
                rawscoresUploadRepository::findByDistrictIdOrderByUploadedAtDesc,
                rawscoresUploadRepository::findByAcademicYearIdOrderByUploadedAtDesc,
                rawscoresUploadRepository::findAllByOrderByUploadedAtDesc);
    }

    private static <T> List<T> listQuarterScoped(
            Integer districtId,
            Integer academicYearId,
            String quarterCode,
            TriQuery<T> byDistrictYearQuarter,
            BiQuery<T> byDistrictYear,
            UniQuery<T> byDistrict,
            UniQuery<T> byYear,
            SupplierList<T> all) {
        String quarter = trimToNull(quarterCode);
        if (districtId != null && academicYearId != null && quarter != null) {
            return byDistrictYearQuarter.find(districtId, academicYearId, quarter);
        }
        if (districtId != null && academicYearId != null) {
            return byDistrictYear.find(districtId, academicYearId);
        }
        if (districtId != null) {
            return byDistrict.find(districtId);
        }
        if (academicYearId != null) {
            return byYear.find(academicYearId);
        }
        return all.get();
    }

    private static <T> List<T> listYearScoped(
            Integer districtId,
            Integer academicYearId,
            BiQuery<T> byDistrictYear,
            UniQuery<T> byDistrict,
            UniQuery<T> byYear,
            SupplierList<T> all) {
        if (districtId != null && academicYearId != null) {
            return byDistrictYear.find(districtId, academicYearId);
        }
        if (districtId != null) {
            return byDistrict.find(districtId);
        }
        if (academicYearId != null) {
            return byYear.find(academicYearId);
        }
        return all.get();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @FunctionalInterface
    private interface TriQuery<T> {
        List<T> find(Integer districtId, Integer academicYearId, String quarterCode);
    }

    @FunctionalInterface
    private interface BiQuery<T> {
        List<T> find(Integer districtId, Integer academicYearId);
    }

    @FunctionalInterface
    private interface UniQuery<T> {
        List<T> find(Integer id);
    }

    @FunctionalInterface
    private interface SupplierList<T> {
        List<T> get();
    }
}
