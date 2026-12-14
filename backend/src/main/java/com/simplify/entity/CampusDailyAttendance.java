package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "CampusDailyAttendance")
public class CampusDailyAttendance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "CampusDailyAttendanceId")
    private Integer campusDailyAttendanceId;

    @Column(name = "CampusAttendanceUploadId", nullable = false)
    private Integer campusAttendanceUploadId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "AcademicYearId")
    private Integer academicYearId;

    @Column(name = "CampusCode", nullable = false, length = 50)
    private String campusCode;

    @Column(name = "AttendanceDate", nullable = false)
    private LocalDate attendanceDate;

    @Column(name = "DayOfWeek", length = 20)
    private String dayOfWeek;

    @Column(name = "CampusADA", precision = 5, scale = 2)
    private BigDecimal campusAda;

    @Column(name = "Enrollment")
    private Integer enrollment;

    @Column(name = "AbsentCount")
    private Integer absentCount;

    @Column(name = "EstimatedMissed", precision = 12, scale = 2)
    private BigDecimal estimatedMissed;

    @Column(name = "AbsGoal")
    private Integer absGoal;

    @Column(name = "StudentsAbsent")
    private Integer studentsAbsent;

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

    public Integer getCampusDailyAttendanceId() {
        return campusDailyAttendanceId;
    }

    public void setCampusDailyAttendanceId(Integer campusDailyAttendanceId) {
        this.campusDailyAttendanceId = campusDailyAttendanceId;
    }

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

    public String getCampusCode() {
        return campusCode;
    }

    public void setCampusCode(String campusCode) {
        this.campusCode = campusCode;
    }

    public LocalDate getAttendanceDate() {
        return attendanceDate;
    }

    public void setAttendanceDate(LocalDate attendanceDate) {
        this.attendanceDate = attendanceDate;
    }

    public String getDayOfWeek() {
        return dayOfWeek;
    }

    public void setDayOfWeek(String dayOfWeek) {
        this.dayOfWeek = dayOfWeek;
    }

    public BigDecimal getCampusAda() {
        return campusAda;
    }

    public void setCampusAda(BigDecimal campusAda) {
        this.campusAda = campusAda;
    }

    public Integer getEnrollment() {
        return enrollment;
    }

    public void setEnrollment(Integer enrollment) {
        this.enrollment = enrollment;
    }

    public Integer getAbsentCount() {
        return absentCount;
    }

    public void setAbsentCount(Integer absentCount) {
        this.absentCount = absentCount;
    }

    public BigDecimal getEstimatedMissed() {
        return estimatedMissed;
    }

    public void setEstimatedMissed(BigDecimal estimatedMissed) {
        this.estimatedMissed = estimatedMissed;
    }

    public Integer getAbsGoal() {
        return absGoal;
    }

    public void setAbsGoal(Integer absGoal) {
        this.absGoal = absGoal;
    }

    public Integer getStudentsAbsent() {
        return studentsAbsent;
    }

    public void setStudentsAbsent(Integer studentsAbsent) {
        this.studentsAbsent = studentsAbsent;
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
