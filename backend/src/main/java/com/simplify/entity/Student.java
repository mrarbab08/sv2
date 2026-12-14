package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "Students")
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "StudentId")
    private Integer studentId;

    @Column(name = "LocalId", nullable = false, length = 50)
    private String localId;

    @Column(name = "FirstName", nullable = false, length = 100)
    private String firstName;

    @Column(name = "LastName", nullable = false, length = 100)
    private String lastName;

    @Column(name = "CampusId", nullable = false)
    private Integer campusId;

    @Column(name = "GradeId", nullable = false)
    private Integer gradeId;

    @Column(name = "SpecialEdIndicator")
    private Boolean specialEdIndicator;

    @Column(name = "EconomicDisadvantage")
    private Boolean economicDisadvantage;

    @Column(name = "EmergentBilingual", length = 100)
    private String emergentBilingual;

    @Column(name = "Ethnicity", length = 100)
    private String ethnicity;

    @Column(name = "IsActive", nullable = false)
    private Boolean isActive = true;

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

    @Column(name = "GrowthSheetUploadId")
    private Integer growthSheetUploadId;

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

    public Integer getCampusId() {
        return campusId;
    }

    public void setCampusId(Integer campusId) {
        this.campusId = campusId;
    }

    public Integer getGradeId() {
        return gradeId;
    }

    public void setGradeId(Integer gradeId) {
        this.gradeId = gradeId;
    }

    public Boolean getSpecialEdIndicator() {
        return specialEdIndicator;
    }

    public void setSpecialEdIndicator(Boolean specialEdIndicator) {
        this.specialEdIndicator = specialEdIndicator;
    }

    public Boolean getEconomicDisadvantage() {
        return economicDisadvantage;
    }

    public void setEconomicDisadvantage(Boolean economicDisadvantage) {
        this.economicDisadvantage = economicDisadvantage;
    }

    public String getEmergentBilingual() {
        return emergentBilingual;
    }

    public void setEmergentBilingual(String emergentBilingual) {
        this.emergentBilingual = emergentBilingual;
    }

    public String getEthnicity() {
        return ethnicity;
    }

    public void setEthnicity(String ethnicity) {
        this.ethnicity = ethnicity;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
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

    public Integer getGrowthSheetUploadId() {
        return growthSheetUploadId;
    }

    public void setGrowthSheetUploadId(Integer growthSheetUploadId) {
        this.growthSheetUploadId = growthSheetUploadId;
    }
}
