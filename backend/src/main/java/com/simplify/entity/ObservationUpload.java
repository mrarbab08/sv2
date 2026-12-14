package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** Audit row for a teacher roster upload. The roster itself lives in Teachers + ObservationTeacherProfiles. */
@Entity
@Table(name = "ObservationUploads")
public class ObservationUpload {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "UploadId")
    private Integer uploadId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "AcademicYearId")
    private Integer academicYearId;

    @Column(name = "FileName", nullable = false, length = 300)
    private String fileName;

    @Column(name = "UploadedBy", length = 100)
    private String uploadedBy;

    @Column(name = "UploadedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant uploadedAt;

    @Column(name = "AddedCount", nullable = false)
    private Integer addedCount = 0;

    @Column(name = "UpdatedCount", nullable = false)
    private Integer updatedCount = 0;

    @Column(name = "SkippedCount", nullable = false)
    private Integer skippedCount = 0;

    public Integer getUploadId() { return uploadId; }
    public void setUploadId(Integer uploadId) { this.uploadId = uploadId; }
    public Integer getDistrictId() { return districtId; }
    public void setDistrictId(Integer districtId) { this.districtId = districtId; }
    public Integer getAcademicYearId() { return academicYearId; }
    public void setAcademicYearId(Integer academicYearId) { this.academicYearId = academicYearId; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getUploadedBy() { return uploadedBy; }
    public void setUploadedBy(String uploadedBy) { this.uploadedBy = uploadedBy; }
    public Instant getUploadedAt() { return uploadedAt; }
    public void setUploadedAt(Instant uploadedAt) { this.uploadedAt = uploadedAt; }
    public Integer getAddedCount() { return addedCount; }
    public void setAddedCount(Integer addedCount) { this.addedCount = addedCount; }
    public Integer getUpdatedCount() { return updatedCount; }
    public void setUpdatedCount(Integer updatedCount) { this.updatedCount = updatedCount; }
    public Integer getSkippedCount() { return skippedCount; }
    public void setSkippedCount(Integer skippedCount) { this.skippedCount = skippedCount; }
}
