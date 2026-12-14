package com.simplify.dto.growth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public class StudentGrowthRecordByTeacherRequest {

    @NotNull
    private Integer districtId;

    @NotNull
    private Integer academicYearId;

    @NotBlank
    private String quarterCode;

    @NotBlank
    private String campusCode;

    @NotNull(message = "teacherId is required")
    private Integer teacherId;

    private List<String> gradeCode;

    private List<String> subjectCode;

    private Boolean specialEducation;

    private Boolean economicDisadvantage;

    private String emergentBilingual;

    private String ethnicity;

    private String testLanguage;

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

    public String getCampusCode() {
        return campusCode;
    }

    public void setCampusCode(String campusCode) {
        this.campusCode = campusCode;
    }

    public Integer getTeacherId() {
        return teacherId;
    }

    public void setTeacherId(Integer teacherId) {
        this.teacherId = teacherId;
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
}
