package com.simplify.dto.observation;

/** Teacher directory row enriched with campus and observation activity. */
public record ObservationTeacherDto(
        Integer teacherId,
        String teacherIdExternal,
        String name,
        Integer campusId,
        String campusCode,
        String campusName,
        String subject,
        String gradeCode,
        Integer observations,
        String lastObservationDate) {
}
