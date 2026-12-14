package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One row per student per subject per quarter (upload).
 * STAAR, QuarterScore, and CS: sheet sends proportion (e.g. 0.3846); persisted as percentage (38.46), i.e. ×100.
 * Delta, Growth, HB1416, HB1416Delta, and TotalGrowthForQuarter are set on growth upload. App, Meets, Masters are calculated later.
 * {@code QuarterPerLevel} is set on growth upload from QuarterScore vs Rawscores *GLLatest* cuts (same grade/subject as row).
 */
@Entity
@Table(name = "StudentGrowthRecords")
public class StudentGrowthRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "StudentGrowthRecordId")
    private Integer studentGrowthRecordId;

    @Column(name = "GrowthSheetUploadId", nullable = false)
    private Integer growthSheetUploadId;

    @Column(name = "AcademicYearId", nullable = false)
    private Integer academicYearId;

    @Column(name = "QuarterCode", nullable = false, length = 20)
    private String quarterCode;

    @Column(name = "LocalId", nullable = false, length = 50)
    private String localId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "CampusCode", nullable = false, length = 50)
    private String campusCode;

    @Column(name = "GradeCode", nullable = false, length = 50)
    private String gradeCode;

    @Column(name = "SubjectCode", nullable = false, length = 50)
    private String subjectCode;

    /** Sheet Instructor ID (e.g. E19189); not dbo.Teachers.TeacherId. */
    @Column(name = "TeacherId", nullable = false, length = 50)
    private String teacherId;

    @Column(name = "TestLang", length = 50)
    private String testLang;

    @Column(name = "STAAR", precision = 10, scale = 4)
    private BigDecimal staar;

    @Column(name = "STAARPerLevel")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer staarPerLevel;

    @Column(name = "QuarterScore", precision = 10, scale = 4)
    private BigDecimal quarterScore;

    @Column(name = "QuarterPerLevel")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer quarterPerLevel;

    /** {@code QuarterPerLevel - STAARPerLevel} when both are set; otherwise {@code null}. */
    @Column(name = "Delta")
    private Integer delta;

    /** From {@code GrowthSheetUploadService#calculateGrowth} (STAAR / quarter levels and delta). */
    @Column(name = "Growth", precision = 10, scale = 4)
    private BigDecimal growth;

    /** {@code 1} if {@code STAARPerLevel} is 0 or 1, else {@code 0} ({@code GrowthSheetUploadService#calculateHB1416}). */
    @Column(name = "HB1416", precision = 10, scale = 4)
    private BigDecimal hb1416;

    /** {@code GrowthSheetUploadService#calculateHB1416Delta} — {@code 0.25} when HB1416 is 1 and quarter level &gt; 1. */
    @Column(name = "HB1416Delta", precision = 10, scale = 4)
    private BigDecimal hb1416Delta;

    /** {@code Growth + HB1416Delta} ({@code GrowthSheetUploadService#calculateTotalGrowthForQuarter}). */
    @Column(name = "TotalGrowthForQuarter", precision = 10, scale = 4)
    private BigDecimal totalGrowthForQuarter;

    @Column(name = "App")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer app;

    @Column(name = "Meets")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer meets;

    @Column(name = "Masters")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer masters;

    @Column(name = "CS", precision = 10, scale = 4)
    private BigDecimal cs;

    @Column(name = "CreatedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant createdAt;

    @Column(name = "UpdatedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant updatedAt;

    @Column(name = "CreatedBy", length = 50)
    private String createdBy;

    @Column(name = "UpdatedBy", length = 50)
    private String updatedBy;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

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
