package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "CCMRSheetUploads")
public class CCMRSheetUpload {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "CCMRSheetUploadId")
    private Integer ccmrSheetUploadId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "AcademicYearId", nullable = false)
    private Integer academicYearId;

    @Column(name = "FileName", length = 500)
    private String fileName;

    @Column(name = "UploadedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant uploadedAt;

    @Column(name = "UpdatedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant updatedAt;

    @Column(name = "UploadedBy", length = 50)
    private String uploadedBy;

    @Column(name = "RecordCount")
    private Integer recordCount;

    @Column(name = "SkippedCount")
    private Integer skippedCount;

    @Column(name = "InsertedCount")
    private Integer insertedCount;

    @Column(name = "UpdatedCount")
    private Integer updatedCount;

    @Column(name = "Status", nullable = false, length = 30)
    private String status = "Staged";

    @Column(name = "ErrorMessage", columnDefinition = "nvarchar(max)")
    private String errorMessage;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (uploadedAt == null) {
            uploadedAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public Integer getCcmrSheetUploadId() {
        return ccmrSheetUploadId;
    }

    public void setCcmrSheetUploadId(Integer ccmrSheetUploadId) {
        this.ccmrSheetUploadId = ccmrSheetUploadId;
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

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getUploadedBy() {
        return uploadedBy;
    }

    public void setUploadedBy(String uploadedBy) {
        this.uploadedBy = uploadedBy;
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

    public Integer getInsertedCount() {
        return insertedCount;
    }

    public void setInsertedCount(Integer insertedCount) {
        this.insertedCount = insertedCount;
    }

    public Integer getUpdatedCount() {
        return updatedCount;
    }

    public void setUpdatedCount(Integer updatedCount) {
        this.updatedCount = updatedCount;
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
