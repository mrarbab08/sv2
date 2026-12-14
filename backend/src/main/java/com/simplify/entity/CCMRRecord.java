package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** JPA mapping for reads; uploads use JDBC batch via {@link com.simplify.repository.CCMRRecordRepositoryCustom}. */
@Entity
@Table(name = "CCMRRecords")
public class CCMRRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "CCMRRecordId")
    private Integer ccmrRecordId;

    @Column(name = "CCMRSheetUploadId", nullable = false)
    private Integer ccmrSheetUploadId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "AcademicYearId", nullable = false)
    private Integer academicYearId;

    @Column(name = "CalendarMonth", nullable = false, length = 50)
    private String calendarMonth;

    @Column(name = "LocalId", nullable = false, length = 50)
    private String localId;

    @Column(name = "FirstName", length = 100)
    private String firstName;

    @Column(name = "LastName", length = 100)
    private String lastName;

    @Column(name = "DateEntered")
    private LocalDate dateEntered;

    @Column(name = "AcademyCode", length = 20)
    private String academyCode;

    @Column(name = "Credits", precision = 5, scale = 2)
    private BigDecimal credits;

    @Column(name = "CCMRMET")
    private Boolean ccmrMet;

    @Column(name = "PlanA", length = 200)
    private String planA;

    @Column(name = "PlanB", length = 200)
    private String planB;

    @Column(name = "CreatedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant createdAt;

    @Column(name = "UpdatedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant updatedAt;

    public Integer getCcmrRecordId() {
        return ccmrRecordId;
    }

    public void setCcmrRecordId(Integer ccmrRecordId) {
        this.ccmrRecordId = ccmrRecordId;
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

    public String getCalendarMonth() {
        return calendarMonth;
    }

    public void setCalendarMonth(String calendarMonth) {
        this.calendarMonth = calendarMonth;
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

    public LocalDate getDateEntered() {
        return dateEntered;
    }

    public void setDateEntered(LocalDate dateEntered) {
        this.dateEntered = dateEntered;
    }

    public String getAcademyCode() {
        return academyCode;
    }

    public void setAcademyCode(String academyCode) {
        this.academyCode = academyCode;
    }

    public BigDecimal getCredits() {
        return credits;
    }

    public void setCredits(BigDecimal credits) {
        this.credits = credits;
    }

    public Boolean getCcmrMet() {
        return ccmrMet;
    }

    public void setCcmrMet(Boolean ccmrMet) {
        this.ccmrMet = ccmrMet;
    }

    public String getPlanA() {
        return planA;
    }

    public void setPlanA(String planA) {
        this.planA = planA;
    }

    public String getPlanB() {
        return planB;
    }

    public void setPlanB(String planB) {
        this.planB = planB;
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
