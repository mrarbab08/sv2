package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * One source Instructor ID linked to a canonical Classroom Observation teacher
 * (district + academic year + normalized full instructor name). An Instructor ID
 * can be shared by more than one canonical name when the source sheets used the
 * same ID for different people; that is recorded, never silently dropped.
 */
@Entity
@Table(name = "ObservationTeacherAliases")
public class ObservationTeacherAlias {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "AliasId")
    private Integer aliasId;

    @Column(name = "DistrictId", nullable = false)
    private Integer districtId;

    @Column(name = "AcademicYearId", nullable = false)
    private Integer academicYearId;

    @Column(name = "TeacherId", nullable = false)
    private Integer teacherId;

    @Column(name = "InstructorId", nullable = false, length = 200)
    private String instructorId;

    @Column(name = "InstructorName", length = 300)
    private String instructorName;

    @Column(name = "CampusId")
    private Integer campusId;

    @Column(name = "GradesCsv", length = 400)
    private String gradesCsv;

    @Column(name = "SubjectsCsv", length = 400)
    private String subjectsCsv;

    @Column(name = "Source", length = 200)
    private String source;

    @Column(name = "CreatedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant createdAt;

    @Column(name = "CreatedBy", length = 100)
    private String createdBy;

    public Integer getAliasId() { return aliasId; }
    public void setAliasId(Integer aliasId) { this.aliasId = aliasId; }
    public Integer getDistrictId() { return districtId; }
    public void setDistrictId(Integer districtId) { this.districtId = districtId; }
    public Integer getAcademicYearId() { return academicYearId; }
    public void setAcademicYearId(Integer academicYearId) { this.academicYearId = academicYearId; }
    public Integer getTeacherId() { return teacherId; }
    public void setTeacherId(Integer teacherId) { this.teacherId = teacherId; }
    public String getInstructorId() { return instructorId; }
    public void setInstructorId(String instructorId) { this.instructorId = instructorId; }
    public String getInstructorName() { return instructorName; }
    public void setInstructorName(String instructorName) { this.instructorName = instructorName; }
    public Integer getCampusId() { return campusId; }
    public void setCampusId(Integer campusId) { this.campusId = campusId; }
    public String getGradesCsv() { return gradesCsv; }
    public void setGradesCsv(String gradesCsv) { this.gradesCsv = gradesCsv; }
    public String getSubjectsCsv() { return subjectsCsv; }
    public void setSubjectsCsv(String subjectsCsv) { this.subjectsCsv = subjectsCsv; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
}
