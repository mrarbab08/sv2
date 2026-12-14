package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "CampusAttendanceUploads")
public class CampusAttendanceUpload {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "CampusAttendanceUploadId")
    private Integer campusAttendanceUploadId;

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

    /** API districtGoal (0–100, percent) used when computing AbsGoal on daily rows. */
    @Column(name = "DistrictGoal", precision = 5, scale = 2)
    private BigDecimal districtGoal;

    @Column(name = "EstimatedDollarsPerStudent", precision = 12, scale = 2)
    private BigDecimal estimatedDollarsPerStudent;

    @Column(name = "RecordCount")
    private Integer recordCount;

    @Column(name = "Status", nullable = false, length = 30)
    private String status = "Staged";

    @Column(name = "ErrorMessage", columnDefinition = "nvarchar(max)")
    private String errorMessage;

    @PrePersist
    protected void onCreate() {
        if (uploadedAt == null) {
            uploadedAt = Instant.now();
        }
    }

    public Integer getCampusAttendanceUploadId() {
        return campusAttendanceUploadId;
    }

    public void setCampusAttendanceUploadId(Integer campusAttendanceUploadId) {
        this.campusAttendanceUploadId = campusAttendanceUploadId;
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

    public BigDecimal getDistrictGoal() {
        return districtGoal;
    }

    public void setDistrictGoal(BigDecimal districtGoal) {
        this.districtGoal = districtGoal;
    }

    public BigDecimal getEstimatedDollarsPerStudent() {
        return estimatedDollarsPerStudent;
    }

    public void setEstimatedDollarsPerStudent(BigDecimal estimatedDollarsPerStudent) {
        this.estimatedDollarsPerStudent = estimatedDollarsPerStudent;
    }

    public Integer getRecordCount() {
        return recordCount;
    }

    public void setRecordCount(Integer recordCount) {
        this.recordCount = recordCount;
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
