package com.simplify.dto.teacherassessment;

import java.time.Instant;

public class TeacherAssessmentUploadResponse {

    private Integer teacherAssessmentUploadId;
    private Integer districtId;
    private Integer academicYearId;
    private String scoreMultiplier;
    private String fileName;
    private Instant uploadedAt;
    private String uploadedBy;
    private Integer recordCount;
    private Integer skippedCount;
    private Integer insertedCount;
    private Integer updatedCount;
    private String status;
    private String errorMessage;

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

    public String getScoreMultiplier() {
        return scoreMultiplier;
    }

    public void setScoreMultiplier(String scoreMultiplier) {
        this.scoreMultiplier = scoreMultiplier;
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
