package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "TeacherAssessmentRecords")
public class TeacherAssessmentRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "TeacherAssessmentRecordId")
    private Integer teacherAssessmentRecordId;

    @Column(name = "TeacherAssessmentUploadId", nullable = false)
    private Integer teacherAssessmentUploadId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "AcademicYearId")
    private Integer academicYearId;

    @Column(name = "EvaluationId", nullable = false, length = 50)
    private String evaluationId;

    @Column(name = "TeacherIdExternal", nullable = false, length = 50)
    private String teacherIdExternal;

    @Column(name = "TeacherFirstName", length = 100)
    private String teacherFirstName;

    @Column(name = "TeacherLastName", length = 100)
    private String teacherLastName;

    @Column(name = "Subjects", length = 100)
    private String subjects;

    @Column(name = "Grade", length = 50)
    private String grade;

    @Column(name = "EvaluationDate")
    @JdbcTypeCode(SqlTypes.DATE)
    private LocalDate evaluationDate;

    @Column(name = "AppraiserFirstName", length = 100)
    private String appraiserFirstName;

    @Column(name = "AppraiserLastName", length = 100)
    private String appraiserLastName;

    @Column(name = "AppraiserTitle", length = 100)
    private String appraiserTitle;

    @Column(name = "CampusCode", length = 50)
    private String campusCode;

    @Column(name = "Walkthrough1Score", precision = 5, scale = 2)
    private BigDecimal walkthrough1Score;

    @Column(name = "Walkthrough2Score", precision = 5, scale = 2)
    private BigDecimal walkthrough2Score;

    @Column(name = "Walkthrough3Score", precision = 5, scale = 2)
    private BigDecimal walkthrough3Score;

    @Column(name = "Observation1Score", precision = 5, scale = 2)
    private BigDecimal observation1Score;

    @Column(name = "Observation2Score", precision = 5, scale = 2)
    private BigDecimal observation2Score;

    @Column(name = "SummativeScore", precision = 5, scale = 2)
    private BigDecimal summativeScore;

    @Column(name = "AverageScore", precision = 5, scale = 2)
    private BigDecimal averageScore;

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

    public Integer getTeacherAssessmentRecordId() {
        return teacherAssessmentRecordId;
    }

    public void setTeacherAssessmentRecordId(Integer teacherAssessmentRecordId) {
        this.teacherAssessmentRecordId = teacherAssessmentRecordId;
    }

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

    public String getEvaluationId() {
        return evaluationId;
    }

    public void setEvaluationId(String evaluationId) {
        this.evaluationId = evaluationId;
    }

    public String getTeacherIdExternal() {
        return teacherIdExternal;
    }

    public void setTeacherIdExternal(String teacherIdExternal) {
        this.teacherIdExternal = teacherIdExternal;
    }

    public String getTeacherFirstName() {
        return teacherFirstName;
    }

    public void setTeacherFirstName(String teacherFirstName) {
        this.teacherFirstName = teacherFirstName;
    }

    public String getTeacherLastName() {
        return teacherLastName;
    }

    public void setTeacherLastName(String teacherLastName) {
        this.teacherLastName = teacherLastName;
    }

    public String getSubjects() {
        return subjects;
    }

    public void setSubjects(String subjects) {
        this.subjects = subjects;
    }

    public String getGrade() {
        return grade;
    }

    public void setGrade(String grade) {
        this.grade = grade;
    }

    public LocalDate getEvaluationDate() {
        return evaluationDate;
    }

    public void setEvaluationDate(LocalDate evaluationDate) {
        this.evaluationDate = evaluationDate;
    }

    public String getAppraiserFirstName() {
        return appraiserFirstName;
    }

    public void setAppraiserFirstName(String appraiserFirstName) {
        this.appraiserFirstName = appraiserFirstName;
    }

    public String getAppraiserLastName() {
        return appraiserLastName;
    }

    public void setAppraiserLastName(String appraiserLastName) {
        this.appraiserLastName = appraiserLastName;
    }

    public String getAppraiserTitle() {
        return appraiserTitle;
    }

    public void setAppraiserTitle(String appraiserTitle) {
        this.appraiserTitle = appraiserTitle;
    }

    public String getCampusCode() {
        return campusCode;
    }

    public void setCampusCode(String campusCode) {
        this.campusCode = campusCode;
    }

    public BigDecimal getWalkthrough1Score() {
        return walkthrough1Score;
    }

    public void setWalkthrough1Score(BigDecimal walkthrough1Score) {
        this.walkthrough1Score = walkthrough1Score;
    }

    public BigDecimal getWalkthrough2Score() {
        return walkthrough2Score;
    }

    public void setWalkthrough2Score(BigDecimal walkthrough2Score) {
        this.walkthrough2Score = walkthrough2Score;
    }

    public BigDecimal getWalkthrough3Score() {
        return walkthrough3Score;
    }

    public void setWalkthrough3Score(BigDecimal walkthrough3Score) {
        this.walkthrough3Score = walkthrough3Score;
    }

    public BigDecimal getObservation1Score() {
        return observation1Score;
    }

    public void setObservation1Score(BigDecimal observation1Score) {
        this.observation1Score = observation1Score;
    }

    public BigDecimal getObservation2Score() {
        return observation2Score;
    }

    public void setObservation2Score(BigDecimal observation2Score) {
        this.observation2Score = observation2Score;
    }

    public BigDecimal getSummativeScore() {
        return summativeScore;
    }

    public void setSummativeScore(BigDecimal summativeScore) {
        this.summativeScore = summativeScore;
    }

    public BigDecimal getAverageScore() {
        return averageScore;
    }

    public void setAverageScore(BigDecimal averageScore) {
        this.averageScore = averageScore;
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
