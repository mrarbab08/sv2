package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "StudentStandardsRecords")
public class StudentStandardsRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "StudentStandardsRecordId")
    private Integer studentStandardsRecordId;

    @Column(name = "StudentStandardsUploadId", nullable = false)
    private Integer studentStandardsUploadId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "AcademicYearId", nullable = false)
    private Integer academicYearId;

    @Column(name = "QuarterCode", nullable = false, length = 20)
    private String quarterCode;

    @Column(name = "CampusCode", nullable = false, length = 50)
    private String campusCode;

    @Column(name = "StudentId", nullable = false)
    private Integer studentId;

    @Column(name = "LocalId", nullable = false, length = 50)
    private String localId;

    @Column(name = "GradeCode", nullable = false, length = 50)
    private String gradeCode;

    @Column(name = "SubjectCode", nullable = false, length = 50)
    private String subjectCode;

    @Column(name = "TeacherIdExternal", length = 50)
    private String teacherIdExternal;

    @Column(name = "StandardsJson", nullable = false, columnDefinition = "NVARCHAR(MAX)")
    private String standardsJson;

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
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public Integer getStudentStandardsRecordId() {
        return studentStandardsRecordId;
    }

    public void setStudentStandardsRecordId(Integer studentStandardsRecordId) {
        this.studentStandardsRecordId = studentStandardsRecordId;
    }

    public Integer getStudentStandardsUploadId() {
        return studentStandardsUploadId;
    }

    public void setStudentStandardsUploadId(Integer studentStandardsUploadId) {
        this.studentStandardsUploadId = studentStandardsUploadId;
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

    public String getQuarterCode() {
        return quarterCode;
    }

    public void setQuarterCode(String quarterCode) {
        this.quarterCode = quarterCode;
    }

    public String getCampusCode() {
        return campusCode;
    }

    public void setCampusCode(String campusCode) {
        this.campusCode = campusCode;
    }

    public Integer getStudentId() {
        return studentId;
    }

    public void setStudentId(Integer studentId) {
        this.studentId = studentId;
    }

    public String getLocalId() {
        return localId;
    }

    public void setLocalId(String localId) {
        this.localId = localId;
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

    public String getTeacherIdExternal() {
        return teacherIdExternal;
    }

    public void setTeacherIdExternal(String teacherIdExternal) {
        this.teacherIdExternal = teacherIdExternal;
    }

    public String getStandardsJson() {
        return standardsJson;
    }

    public void setStandardsJson(String standardsJson) {
        this.standardsJson = standardsJson;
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
