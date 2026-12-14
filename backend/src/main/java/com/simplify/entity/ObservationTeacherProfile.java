package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * Observation-specific teacher fields for one academic year. The row is keyed by the original
 * internal TeacherId plus the selected AcademicYearId so editing a teacher never changes another
 * year. The global Teachers row remains the durable identity that observations reference.
 */
@Entity
@Table(name = "ObservationTeacherProfiles")
@IdClass(ObservationTeacherProfileId.class)
public class ObservationTeacherProfile {

    @Id
    @Column(name = "TeacherId")
    private Integer teacherId;

    @Id
    @Column(name = "AcademicYearId")
    private Integer academicYearId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "InstructorId", length = 200)
    private String instructorId;

    @Column(name = "Email", length = 400)
    private String email;

    @Column(name = "TeaId", length = 100)
    private String teaId;

    @Column(name = "CampusId")
    private Integer campusId;

    @Column(name = "GradesCsv", length = 400)
    private String gradesCsv;

    @Column(name = "SubjectsCsv", length = 400)
    private String subjectsCsv;

    @Column(name = "Status", length = 40)
    private String status;

    @Column(name = "Source", length = 200)
    private String source;

    @Column(name = "FirstName", length = 200)
    private String firstName;

    @Column(name = "LastName", length = 200)
    private String lastName;

    @Column(name = "CreatedAt")
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant createdAt;

    @Column(name = "UpdatedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant updatedAt;

    @Column(name = "UpdatedBy", length = 200)
    private String updatedBy;

    public Integer getTeacherId() { return teacherId; }
    public void setTeacherId(Integer teacherId) { this.teacherId = teacherId; }
    public Integer getAcademicYearId() { return academicYearId; }
    public void setAcademicYearId(Integer academicYearId) { this.academicYearId = academicYearId; }
    public Integer getDistrictId() { return districtId; }
    public void setDistrictId(Integer districtId) { this.districtId = districtId; }
    public String getInstructorId() { return instructorId; }
    public void setInstructorId(String instructorId) { this.instructorId = instructorId; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getTeaId() { return teaId; }
    public void setTeaId(String teaId) { this.teaId = teaId; }
    public Integer getCampusId() { return campusId; }
    public void setCampusId(Integer campusId) { this.campusId = campusId; }
    public String getGradesCsv() { return gradesCsv; }
    public void setGradesCsv(String gradesCsv) { this.gradesCsv = gradesCsv; }
    public String getSubjectsCsv() { return subjectsCsv; }
    public void setSubjectsCsv(String subjectsCsv) { this.subjectsCsv = subjectsCsv; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
