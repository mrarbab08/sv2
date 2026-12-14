package com.simplify.entity;

import java.io.Serializable;
import java.util.Objects;

/** Composite key for a teacher roster row in one academic year. */
public class ObservationTeacherProfileId implements Serializable {

    private Integer teacherId;
    private Integer academicYearId;

    public ObservationTeacherProfileId() {
    }

    public ObservationTeacherProfileId(Integer teacherId, Integer academicYearId) {
        this.teacherId = teacherId;
        this.academicYearId = academicYearId;
    }

    public Integer getTeacherId() { return teacherId; }
    public void setTeacherId(Integer teacherId) { this.teacherId = teacherId; }
    public Integer getAcademicYearId() { return academicYearId; }
    public void setAcademicYearId(Integer academicYearId) { this.academicYearId = academicYearId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ObservationTeacherProfileId that)) return false;
        return Objects.equals(teacherId, that.teacherId)
                && Objects.equals(academicYearId, that.academicYearId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(teacherId, academicYearId);
    }
}
