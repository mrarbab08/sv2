package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "IndividualAttendanceRecords")
public class IndividualAttendanceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "IndividualAttendanceRecordId")
    private Integer individualAttendanceRecordId;

    @Column(name = "IndividualAttendanceUploadId", nullable = false)
    private Integer individualAttendanceUploadId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "AcademicYearId", nullable = false)
    private Integer academicYearId;

    @Column(name = "QuarterCode", nullable = false, length = 20)
    private String quarterCode;

    @Column(name = "StudentId")
    private Integer studentId;

    @Column(name = "LocalId", nullable = false, length = 50)
    private String localId;

    @Column(name = "FirstName", length = 100)
    private String firstName;

    @Column(name = "LastName", length = 100)
    private String lastName;

    @Column(name = "MiddleName", length = 100)
    private String middleName;

    @Column(name = "TotalDaysMembership")
    private Integer totalDaysMembership;

    @Column(name = "TotalDaysAbsent")
    private Integer totalDaysAbsent;

    /** ((TotalDaysMembership - TotalDaysAbsent) / TotalDaysMembership) × 100; not imported from sheet. */
    @Column(name = "TotalPIA", precision = 5, scale = 2)
    private BigDecimal totalPia;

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
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public Integer getIndividualAttendanceRecordId() {
        return individualAttendanceRecordId;
    }

    public void setIndividualAttendanceRecordId(Integer individualAttendanceRecordId) {
        this.individualAttendanceRecordId = individualAttendanceRecordId;
    }

    public Integer getIndividualAttendanceUploadId() {
        return individualAttendanceUploadId;
    }

    public void setIndividualAttendanceUploadId(Integer individualAttendanceUploadId) {
        this.individualAttendanceUploadId = individualAttendanceUploadId;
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

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getMiddleName() {
        return middleName;
    }

    public void setMiddleName(String middleName) {
        this.middleName = middleName;
    }

    public Integer getTotalDaysMembership() {
        return totalDaysMembership;
    }

    public void setTotalDaysMembership(Integer totalDaysMembership) {
        this.totalDaysMembership = totalDaysMembership;
    }

    public Integer getTotalDaysAbsent() {
        return totalDaysAbsent;
    }

    public void setTotalDaysAbsent(Integer totalDaysAbsent) {
        this.totalDaysAbsent = totalDaysAbsent;
    }

    public BigDecimal getTotalPia() {
        return totalPia;
    }

    public void setTotalPia(BigDecimal totalPia) {
        this.totalPia = totalPia;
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
