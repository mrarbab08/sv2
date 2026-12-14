package com.simplify.dto.teacher;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public class TopTeachersRequest {

    private static final int DEFAULT_TOP = 5;

    @NotNull(message = "districtId is required")
    private Integer districtId;

    @NotNull(message = "academicYearId is required")
    private Integer academicYearId;

    /** Optional campus category code (e.g. ES, MS, ECA). Filters to teachers at campuses in that category. */
    private String campusCategoryCode;

    /** Optional grade codes; matches dbo.TeacherAssessmentRecords.Grade (SQL IN). */
    private List<String> gradeCode;

    /** Optional subject codes; matches dbo.TeacherAssessmentRecords.Subjects (SQL IN). */
    private List<String> subjectCode;

    /** Number of teachers to return. Defaults to 5 when omitted. */
    @Min(value = 1, message = "top must be at least 1")
    @Max(value = 100, message = "top must be at most 100")
    private Integer top = DEFAULT_TOP;

    public Integer getDistrictId() {
        return districtId;
    }

    public void setDistrictId(Integer districtId) {
        this.districtId = districtId;
    }

    public Integer getAcademicYearId() {
        return academicYearId;
    }

    public void setAcademicYearId(Integer academicYearId) {
        this.academicYearId = academicYearId;
    }

    public String getCampusCategoryCode() {
        return campusCategoryCode;
    }

    public void setCampusCategoryCode(String campusCategoryCode) {
        this.campusCategoryCode = campusCategoryCode;
    }

    public List<String> getGradeCode() {
        return gradeCode;
    }

    public void setGradeCode(List<String> gradeCode) {
        this.gradeCode = gradeCode;
    }

    public List<String> getSubjectCode() {
        return subjectCode;
    }

    public void setSubjectCode(List<String> subjectCode) {
        this.subjectCode = subjectCode;
    }

    public Integer getTop() {
        return top != null ? top : DEFAULT_TOP;
    }

    public void setTop(Integer top) {
        this.top = top;
    }
}
