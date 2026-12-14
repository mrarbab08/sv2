package com.simplify.dto.growth;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public class TopClassroomsRequest {

    private static final int DEFAULT_TOP = 5;

    @NotNull(message = "districtId is required")
    private Integer districtId;

    @NotNull(message = "academicYearId is required")
    private Integer academicYearId;

    @NotBlank(message = "quarterCode is required")
    private String quarterCode;

    /** Optional campus category code (e.g. ES, MS, ECA). Filters to campuses in that category. */
    private String campusCategoryCode;

    /** Optional campus code (e.g. RE, ME). When set, limits results to that campus only. */
    private String campusCode;

    /** Optional grade codes; matches StudentGrowthRecords.GradeCode (SQL IN). */
    private List<String> gradeCode;

    /** Optional subject codes; matches StudentGrowthRecords.SubjectCode (SQL IN). */
    private List<String> subjectCode;

    private Boolean specialEducation;

    private Boolean economicDisadvantage;

    private String emergentBilingual;

    private String ethnicity;

    private String testLanguage;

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

    public String getQuarterCode() {
        return quarterCode;
    }

    public void setQuarterCode(String quarterCode) {
        this.quarterCode = quarterCode;
    }

    public String getCampusCategoryCode() {
        return campusCategoryCode;
    }

    public void setCampusCategoryCode(String campusCategoryCode) {
        this.campusCategoryCode = campusCategoryCode;
    }

    public String getCampusCode() {
        return campusCode;
    }

    public void setCampusCode(String campusCode) {
        this.campusCode = campusCode;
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

    public Boolean getSpecialEducation() {
        return specialEducation;
    }

    public void setSpecialEducation(Boolean specialEducation) {
        this.specialEducation = specialEducation;
    }

    public Boolean getEconomicDisadvantage() {
        return economicDisadvantage;
    }

    public void setEconomicDisadvantage(Boolean economicDisadvantage) {
        this.economicDisadvantage = economicDisadvantage;
    }

    public String getEmergentBilingual() {
        return emergentBilingual;
    }

    public void setEmergentBilingual(String emergentBilingual) {
        this.emergentBilingual = emergentBilingual;
    }

    public String getEthnicity() {
        return ethnicity;
    }

    public void setEthnicity(String ethnicity) {
        this.ethnicity = ethnicity;
    }

    public String getTestLanguage() {
        return testLanguage;
    }

    public void setTestLanguage(String testLanguage) {
        this.testLanguage = testLanguage;
    }

    public Integer getTop() {
        return top != null ? top : DEFAULT_TOP;
    }

    public void setTop(Integer top) {
        this.top = top;
    }
}
