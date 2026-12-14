package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "TeacherAssessmentUploads")
public class TeacherAssessmentUpload {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "TeacherAssessmentUploadId")
    private Integer teacherAssessmentUploadId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "AcademicYearId")
    private Integer academicYearId;

    @Column(name = "FileName", length = 500)
    private String fileName;

    @Column(name = "UploadedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant uploadedAt;

    @Column(name = "UploadedBy", length = 50)
    private String uploadedBy;

    /** Multiplier applied to walkthrough/observation scores for this upload (default 20). */
    @Column(name = "ScoreMultiplier", precision = 10, scale = 4)
    private BigDecimal scoreMultiplier;

    @Column(name = "RecordCount")
    private Integer recordCount;

    /** Rows skipped during parse/validation (not written to TeacherAssessmentRecords); persisted on upload completion. */
    @Column(name = "SkippedCount")
    private Integer skippedCount;

    @Column(name = "UpdatedCount")
    private Integer updatedCount;

    @Column(name = "InsertedCount")
    private Integer insertedCount;

    @Column(name = "Status", nullable = false, length = 30)
    private String status = "Staged";

    /** When rows were skipped, JSON with skip reasons; otherwise null. Column ErrorMessage on dbo.TeacherAssessmentUploads. */
    @Column(name = "ErrorMessage", columnDefinition = "nvarchar(max)")
    private String errorMessage;

    @PrePersist
    protected void onCreate() {
        if (uploadedAt == null) {
            uploadedAt = Instant.now();
        }
    }

    public Integer getTeacherAssessmentUploadId() {
        return teacherAssessmentUploadId;
    }

    public void setTeacherAssessmentUploadId(Integer teacherAssessmentUploadId) {
        this.teacherAssessmentUploadId = teacherAssessmentUploadId;
    }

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

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }

    public void setUploadedAt(Instant uploadedAt) {
        this.uploadedAt = uploadedAt;
    }

    public String getUploadedBy() {
        return uploadedBy;
    }

    public void setUploadedBy(String uploadedBy) {
        this.uploadedBy = uploadedBy;
    }

    public BigDecimal getScoreMultiplier() {
        return scoreMultiplier;
    }

    public void setScoreMultiplier(BigDecimal scoreMultiplier) {
        this.scoreMultiplier = scoreMultiplier;
    }

    public Integer getRecordCount() {
        return recordCount;
    }

    public void setRecordCount(Integer recordCount) {
        this.recordCount = recordCount;
    }

    public Integer getSkippedCount() {
        return skippedCount;
    }

    public void setSkippedCount(Integer skippedCount) {
        this.skippedCount = skippedCount;
    }

    public Integer getUpdatedCount() {
        return updatedCount;
    }

    public void setUpdatedCount(Integer updatedCount) {
        this.updatedCount = updatedCount;
    }

    public Integer getInsertedCount() {
        return insertedCount;
    }

    public void setInsertedCount(Integer insertedCount) {
        this.insertedCount = insertedCount;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }
}
