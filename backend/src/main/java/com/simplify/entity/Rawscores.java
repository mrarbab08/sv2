package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "Rawscores")
public class Rawscores {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "RawscoresId")
    private Integer rawscoresId;

    @Column(name = "RawscoresUploadId", nullable = false)
    private Integer rawscoresUploadId;

    @Column(name = "SubjectCode", nullable = false, length = 20)
    private String subjectCode;

    @Column(name = "GradeCode", nullable = false, length = 10)
    private String gradeCode;

    @Column(name = "TestLang", nullable = false, length = 50)
    private String testLang;

    @Column(name = "HighNotMeetGL")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer highNotMeetGL;

    @Column(name = "ApproachGL")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer approachGL;

    @Column(name = "HighApproachGL")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer highApproachGL;

    @Column(name = "MeetGL")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer meetGL;

    @Column(name = "MasterGL")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer masterGL;

    @Column(name = "HighNotMeetGLLatest")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer highNotMeetGLLatest;

    @Column(name = "ApproachGLLatest")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer approachGLLatest;

    @Column(name = "HighApproachGLLatest")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer highApproachGLLatest;

    @Column(name = "MeetGLLatest")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer meetGLLatest;

    @Column(name = "MasterGLLatest")
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer masterGLLatest;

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

    public Integer getRawscoresId() {
        return rawscoresId;
    }

    public void setRawscoresId(Integer rawscoresId) {
        this.rawscoresId = rawscoresId;
    }

    public Integer getRawscoresUploadId() {
        return rawscoresUploadId;
    }

    public void setRawscoresUploadId(Integer rawscoresUploadId) {
        this.rawscoresUploadId = rawscoresUploadId;
    }

    public String getSubjectCode() {
        return subjectCode;
    }

    public void setSubjectCode(String subjectCode) {
        this.subjectCode = subjectCode;
    }

    public String getGradeCode() {
        return gradeCode;
    }

    public void setGradeCode(String gradeCode) {
        this.gradeCode = gradeCode;
    }

    public String getTestLang() {
        return testLang;
    }

    public void setTestLang(String testLang) {
        this.testLang = testLang;
    }

    public Integer getHighNotMeetGL() {
        return highNotMeetGL;
    }

    public void setHighNotMeetGL(Integer highNotMeetGL) {
        this.highNotMeetGL = highNotMeetGL;
    }

    public Integer getApproachGL() {
        return approachGL;
    }

    public void setApproachGL(Integer approachGL) {
        this.approachGL = approachGL;
    }

    public Integer getHighApproachGL() {
        return highApproachGL;
    }

    public void setHighApproachGL(Integer highApproachGL) {
        this.highApproachGL = highApproachGL;
    }

    public Integer getMeetGL() {
        return meetGL;
    }

    public void setMeetGL(Integer meetGL) {
        this.meetGL = meetGL;
    }

    public Integer getMasterGL() {
        return masterGL;
    }

    public void setMasterGL(Integer masterGL) {
        this.masterGL = masterGL;
    }

    public Integer getHighNotMeetGLLatest() {
        return highNotMeetGLLatest;
    }

    public void setHighNotMeetGLLatest(Integer highNotMeetGLLatest) {
        this.highNotMeetGLLatest = highNotMeetGLLatest;
    }

    public Integer getApproachGLLatest() {
        return approachGLLatest;
    }

    public void setApproachGLLatest(Integer approachGLLatest) {
        this.approachGLLatest = approachGLLatest;
    }

    public Integer getHighApproachGLLatest() {
        return highApproachGLLatest;
    }

    public void setHighApproachGLLatest(Integer highApproachGLLatest) {
        this.highApproachGLLatest = highApproachGLLatest;
    }

    public Integer getMeetGLLatest() {
        return meetGLLatest;
    }

    public void setMeetGLLatest(Integer meetGLLatest) {
        this.meetGLLatest = meetGLLatest;
    }

    public Integer getMasterGLLatest() {
        return masterGLLatest;
    }

    public void setMasterGLLatest(Integer masterGLLatest) {
        this.masterGLLatest = masterGLLatest;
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
