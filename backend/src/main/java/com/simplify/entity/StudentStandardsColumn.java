package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "StudentStandardsColumns")
public class StudentStandardsColumn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "StudentStandardsColumnId")
    private Integer studentStandardsColumnId;

    @Column(name = "StudentStandardsUploadId", nullable = false)
    private Integer studentStandardsUploadId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "AcademicYearId", nullable = false)
    private Integer academicYearId;

    @Column(name = "QuarterCode", nullable = false, length = 20)
    private String quarterCode;

    @Column(name = "GradeCode", nullable = false, length = 50)
    private String gradeCode;

    @Column(name = "SubjectCode", nullable = false, length = 50)
    private String subjectCode;

    @Column(name = "StandardCode", nullable = false, length = 100)
    private String standardCode;

    @Column(name = "SortOrder", nullable = false)
    private Short sortOrder = 0;

    @Column(name = "ColumnIndex")
    private Short columnIndex;

    @Column(name = "CreatedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant createdAt;

    @Column(name = "UpdatedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant updatedAt;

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

    public Integer getStudentStandardsColumnId() {
        return studentStandardsColumnId;
    }

    public void setStudentStandardsColumnId(Integer studentStandardsColumnId) {
        this.studentStandardsColumnId = studentStandardsColumnId;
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

    public String getStandardCode() {
        return standardCode;
    }

    public void setStandardCode(String standardCode) {
        this.standardCode = standardCode;
    }

    public Short getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Short sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Short getColumnIndex() {
        return columnIndex;
    }

    public void setColumnIndex(Short columnIndex) {
        this.columnIndex = columnIndex;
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
}
