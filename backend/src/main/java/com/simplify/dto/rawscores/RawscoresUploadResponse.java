package com.simplify.dto.rawscores;

import java.time.Instant;

public class RawscoresUploadResponse {

    private Integer rawscoresUploadId;
    private Integer districtId;
    private Integer academicYearId;
    private String fileName;
    private Instant uploadedAt;
    private String uploadedBy;
    private Integer recordCount;
    private Integer skippedRowCount;
    private Integer updatedRowCount;
    private String status;
    private String errorMessage;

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
