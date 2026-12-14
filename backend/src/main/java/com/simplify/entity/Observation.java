package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** One classroom observation (draft or submitted) of a teacher by a portal user. */
@Entity
@Table(name = "Observations")
public class Observation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ObservationId")
    private Integer observationId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "AcademicYearId", nullable = false)
    private Integer academicYearId;

    @Column(name = "QuarterCode", nullable = false, length = 20)
    private String quarterCode;

    @Column(name = "CampusId")
    private Integer campusId;

    @Column(name = "TeacherId", nullable = false)
    private Integer teacherId;

    @Column(name = "ObserverUserId", nullable = false)
    private Integer observerUserId;

    @Column(name = "TemplateId", nullable = false)
    private Integer templateId;

    @Column(name = "TemplateVersion", nullable = false)
    private Integer templateVersion;

    @Column(name = "Subject", length = 50)
    private String subject;

    @Column(name = "GradeCode", length = 10)
    private String gradeCode;

    @Column(name = "ObservationDate", nullable = false)
    private LocalDate observationDate;

    @Column(name = "Status", nullable = false, length = 20)
    private String status = "Draft";

    @Column(name = "Notes", columnDefinition = "NVARCHAR(MAX)")
    private String notes;

    @Column(name = "Praise", columnDefinition = "NVARCHAR(MAX)")
    private String praise;

    @Column(name = "AreaOfGrowth", columnDefinition = "NVARCHAR(MAX)")
    private String areaOfGrowth;

    @Column(name = "NextActionStep", columnDefinition = "NVARCHAR(MAX)")
    private String nextActionStep;

    @Column(name = "PreviousActionStep", columnDefinition = "NVARCHAR(MAX)")
    private String previousActionStep;

    @Column(name = "SubmittedAt")
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant submittedAt;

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

    @OneToMany(mappedBy = "observation", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ObservationRating> ratings = new ArrayList<>();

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

    public Integer getObservationId() { return observationId; }
    public void setObservationId(Integer observationId) { this.observationId = observationId; }
    public Integer getDistrictId() { return districtId; }
    public void setDistrictId(Integer districtId) { this.districtId = districtId; }
    public Integer getAcademicYearId() { return academicYearId; }
    public void setAcademicYearId(Integer academicYearId) { this.academicYearId = academicYearId; }
    public String getQuarterCode() { return quarterCode; }
    public void setQuarterCode(String quarterCode) { this.quarterCode = quarterCode; }
    public Integer getCampusId() { return campusId; }
    public void setCampusId(Integer campusId) { this.campusId = campusId; }
    public Integer getTeacherId() { return teacherId; }
    public void setTeacherId(Integer teacherId) { this.teacherId = teacherId; }
    public Integer getObserverUserId() { return observerUserId; }
    public void setObserverUserId(Integer observerUserId) { this.observerUserId = observerUserId; }
    public Integer getTemplateId() { return templateId; }
    public void setTemplateId(Integer templateId) { this.templateId = templateId; }
    public Integer getTemplateVersion() { return templateVersion; }
    public void setTemplateVersion(Integer templateVersion) { this.templateVersion = templateVersion; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getGradeCode() { return gradeCode; }
    public void setGradeCode(String gradeCode) { this.gradeCode = gradeCode; }
    public LocalDate getObservationDate() { return observationDate; }
    public void setObservationDate(LocalDate observationDate) { this.observationDate = observationDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getPraise() { return praise; }
    public void setPraise(String praise) { this.praise = praise; }
    public String getAreaOfGrowth() { return areaOfGrowth; }
    public void setAreaOfGrowth(String areaOfGrowth) { this.areaOfGrowth = areaOfGrowth; }
    public String getNextActionStep() { return nextActionStep; }
    public void setNextActionStep(String nextActionStep) { this.nextActionStep = nextActionStep; }
    public String getPreviousActionStep() { return previousActionStep; }
    public void setPreviousActionStep(String previousActionStep) { this.previousActionStep = previousActionStep; }
    public Instant getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(Instant submittedAt) { this.submittedAt = submittedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    public List<ObservationRating> getRatings() { return ratings; }
    public void setRatings(List<ObservationRating> ratings) { this.ratings = ratings; }
}
