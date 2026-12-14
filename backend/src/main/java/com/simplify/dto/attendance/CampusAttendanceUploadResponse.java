package com.simplify.dto.attendance;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class CampusAttendanceUploadResponse {

    private Integer campusAttendanceUploadId;
    private Integer districtId;
    private Integer academicYearId;
    private String districtGoal;
    private String estimatedDollarsPerStudent;
    private String fileName;
    private Instant uploadedAt;
    private String uploadedBy;
    private Integer recordCount;
    private String status;
    private String errorMessage;
    private List<String> sheetMessages;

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

    public String getDistrictGoal() {
        return districtGoal;
    }

    public void setDistrictGoal(String districtGoal) {
        this.districtGoal = districtGoal;
    }

    public String getEstimatedDollarsPerStudent() {
        return estimatedDollarsPerStudent;
    }

    public void setEstimatedDollarsPerStudent(String estimatedDollarsPerStudent) {
        this.estimatedDollarsPerStudent = estimatedDollarsPerStudent;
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

    public List<String> getSheetMessages() {
        return sheetMessages;
    }

    public void setSheetMessages(List<String> sheetMessages) {
        this.sheetMessages = sheetMessages;
    }
}
