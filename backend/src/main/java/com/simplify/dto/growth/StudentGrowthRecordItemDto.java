package com.simplify.dto.growth;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public class StudentGrowthRecordItemDto {

    private Integer studentGrowthRecordId;
    private Integer growthSheetUploadId;
    private Integer academicYearId;
    private String quarterCode;
    private String localId;
    private String studentName;
    private Integer districtId;
    private String campusCode;
    private String gradeCode;
    private String subjectCode;
    private String teacherId;
    private String teacherName;
    private String testLang;
    private BigDecimal staar;
    private Integer staarPerLevel;
    private BigDecimal quarterScore;
    private Integer quarterPerLevel;
    private Integer delta;
    private BigDecimal growth;
    private BigDecimal hb1416;
    private BigDecimal hb1416Delta;
    private BigDecimal totalGrowthForQuarter;
    private Integer app;
    private Integer meets;
    private Integer masters;
    private BigDecimal cs;
    private List<QuarterScoreProgressionItemDto> quarterScoreProgression;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;

    public Integer getStudentGrowthRecordId() {
        return studentGrowthRecordId;
    }

    public void setStudentGrowthRecordId(Integer studentGrowthRecordId) {
        this.studentGrowthRecordId = studentGrowthRecordId;
    }

    public Integer getGrowthSheetUploadId() {
        return growthSheetUploadId;
    }

    public void setGrowthSheetUploadId(Integer growthSheetUploadId) {
        this.growthSheetUploadId = growthSheetUploadId;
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

    public String getLocalId() {
        return localId;
    }

    public void setLocalId(String localId) {
        this.localId = localId;
    }

    public String getStudentName() {
        return studentName;
    }

    public void setStudentName(String studentName) {
        this.studentName = studentName;
    }

    public Integer getDistrictId() {
        return districtId;
    }

    public void setDistrictId(Integer districtId) {
        this.districtId = districtId;
    }

    public String getCampusCode() {
        return campusCode;
    }

    public void setCampusCode(String campusCode) {
        this.campusCode = campusCode;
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

    public String getTeacherId() {
        return teacherId;
    }

    public void setTeacherId(String teacherId) {
        this.teacherId = teacherId;
    }

    public String getTeacherName() {
        return teacherName;
    }

    public void setTeacherName(String teacherName) {
        this.teacherName = teacherName;
    }

    public String getTestLang() {
        return testLang;
    }

    public void setTestLang(String testLang) {
        this.testLang = testLang;
    }

    public BigDecimal getStaar() {
        return staar;
    }

    public void setStaar(BigDecimal staar) {
        this.staar = staar;
    }

    public Integer getStaarPerLevel() {
        return staarPerLevel;
    }

    public void setStaarPerLevel(Integer staarPerLevel) {
        this.staarPerLevel = staarPerLevel;
    }

    public BigDecimal getQuarterScore() {
        return quarterScore;
    }

    public void setQuarterScore(BigDecimal quarterScore) {
        this.quarterScore = quarterScore;
    }

    public Integer getQuarterPerLevel() {
        return quarterPerLevel;
    }

    public void setQuarterPerLevel(Integer quarterPerLevel) {
        this.quarterPerLevel = quarterPerLevel;
    }

    public Integer getDelta() {
        return delta;
    }

    public void setDelta(Integer delta) {
        this.delta = delta;
    }

    public BigDecimal getGrowth() {
        return growth;
    }

    public void setGrowth(BigDecimal growth) {
        this.growth = growth;
    }

    public BigDecimal getHb1416() {
        return hb1416;
    }

    public void setHb1416(BigDecimal hb1416) {
        this.hb1416 = hb1416;
    }

    public BigDecimal getHb1416Delta() {
        return hb1416Delta;
    }

    public void setHb1416Delta(BigDecimal hb1416Delta) {
        this.hb1416Delta = hb1416Delta;
    }

    public BigDecimal getTotalGrowthForQuarter() {
        return totalGrowthForQuarter;
    }

    public void setTotalGrowthForQuarter(BigDecimal totalGrowthForQuarter) {
        this.totalGrowthForQuarter = totalGrowthForQuarter;
    }

    public Integer getApp() {
        return app;
    }

    public void setApp(Integer app) {
        this.app = app;
    }

    public Integer getMeets() {
        return meets;
    }

    public void setMeets(Integer meets) {
        this.meets = meets;
    }

    public Integer getMasters() {
        return masters;
    }

    public void setMasters(Integer masters) {
        this.masters = masters;
    }

    public BigDecimal getCs() {
        return cs;
    }

    public void setCs(BigDecimal cs) {
        this.cs = cs;
    }

    public List<QuarterScoreProgressionItemDto> getQuarterScoreProgression() {
        return quarterScoreProgression;
    }

    public void setQuarterScoreProgression(List<QuarterScoreProgressionItemDto> quarterScoreProgression) {
        this.quarterScoreProgression = quarterScoreProgression;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }
}
