package com.simplify.dto.growth;

import java.math.BigDecimal;

/**
 * One row from the growth sheet. Column names are matched case-insensitively
 * with common variants (e.g. "Local Id", "LocalID", "Local Id").
 * STAAR, QuarterScore: sheet values are percentages (e.g. 59.46%, 44%); stored as point values.
 * Delta, Growth, HB1416, HB1416Delta, TotalGrowthForQuarter, App, Meets, Masters are not read from sheet (NULL on upload).
 */
public class GrowthSheetRowDto {

    /** Campus code/ID from sheet as-is (e.g. RE, ME, or 6); used for the upload and student records. */
    private String campusId;
    // Student
    private String localId;
    private String firstName;
    private String lastName;
    private String gradeCode;       // K, 1, 2, ... 12
    private String subjectCode;     // RLA, Math, Science, etc.
    // Teacher
    private String teacherIdExternal;
    private String teacherFirstName;
    private String teacherLastName;
    // Assessment from sheet (percentage → point value for DB)
    private BigDecimal staar;
    private BigDecimal quarterScore;
    // Optional demographics (Students table)
    private Boolean specialEdIndicator;
    private Boolean economicDisadvantage;
    private String emergentBilingual;
    private String ethnicity;
    private String testLang;

    public String getLocalId() {
        return localId;
    }

    public void setLocalId(String localId) {
        this.localId = localId;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getGradeCode() {
        return gradeCode;
    }

    public void setGradeCode(String gradeCode) {
        this.gradeCode = gradeCode;
    }

    public String getSubjectCode() {
        return subjectCode;
    }

    public void setSubjectCode(String subjectCode) {
        this.subjectCode = subjectCode;
    }

    public String getCampusId() {
        return campusId;
    }

    public void setCampusId(String campusId) {
        this.campusId = campusId;
    }

    public String getTeacherIdExternal() {
        return teacherIdExternal;
    }

    public void setTeacherIdExternal(String teacherIdExternal) {
        this.teacherIdExternal = teacherIdExternal;
    }

    public String getTeacherFirstName() {
        return teacherFirstName;
    }

    public void setTeacherFirstName(String teacherFirstName) {
        this.teacherFirstName = teacherFirstName;
    }

    public String getTeacherLastName() {
        return teacherLastName;
    }

    public void setTeacherLastName(String teacherLastName) {
        this.teacherLastName = teacherLastName;
    }

    public BigDecimal getStaar() {
        return staar;
    }

    public void setStaar(BigDecimal staar) {
        this.staar = staar;
    }

    public BigDecimal getQuarterScore() {
        return quarterScore;
    }

    public void setQuarterScore(BigDecimal quarterScore) {
        this.quarterScore = quarterScore;
    }

    public Boolean getSpecialEdIndicator() {
        return specialEdIndicator;
    }

    public void setSpecialEdIndicator(Boolean specialEdIndicator) {
        this.specialEdIndicator = specialEdIndicator;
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

    public String getTestLang() {
        return testLang;
    }

    public void setTestLang(String testLang) {
        this.testLang = testLang;
    }
}
