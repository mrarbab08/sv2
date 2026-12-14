package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "RawscoresUploads")
public class RawscoresUpload {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "RawscoresUploadId")
    private Integer rawscoresUploadId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "AcademicYearId", nullable = false)
    private Integer academicYearId;

    @Column(name = "FileName", length = 500)
    private String fileName;

    @Column(name = "UploadedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant uploadedAt;

    @Column(name = "UploadedBy", length = 50)
    private String uploadedBy;

    @Column(name = "RecordCount")
    private Integer recordCount;

    @Column(name = "SkippedRowCount")
    private Integer skippedRowCount;

    @Column(name = "UpdatedRowCount")
    private Integer updatedRowCount;

    @Column(name = "Status", nullable = false, length = 20)
    private String status = "Completed";

    @Column(name = "ErrorMessage", columnDefinition = "nvarchar(max)")
    private String errorMessage;

    @PrePersist
    protected void onCreate() {
        if (uploadedAt == null) {
            uploadedAt = Instant.now();
        }
        if (status == null || status.isBlank()) {
            status = "Completed";
        }
    }

    public Integer getRawscoresUploadId() {
        return rawscoresUploadId;
    }

    public void setRawscoresUploadId(Integer rawscoresUploadId) {
        this.rawscoresUploadId = rawscoresUploadId;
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

    public Integer getRecordCount() {
        return recordCount;
    }

    public void setRecordCount(Integer recordCount) {
        this.recordCount = recordCount;
    }

    public Integer getSkippedRowCount() {
        return skippedRowCount;
    }

    public void setSkippedRowCount(Integer skippedRowCount) {
        this.skippedRowCount = skippedRowCount;
    }

    public Integer getUpdatedRowCount() {
        return updatedRowCount;
    }

    public void setUpdatedRowCount(Integer updatedRowCount) {
        this.updatedRowCount = updatedRowCount;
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
