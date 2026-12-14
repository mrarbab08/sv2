package com.simplify.dto.observation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** One observation with its ratings and computed score. */
public record ObservationDto(
        Integer observationId,
        Integer districtId,
        Integer academicYearId,
        String quarterCode,
        Integer campusId,
        String campusName,
        Integer teacherId,
        String teacherName,
        Integer observerUserId,
        String observerName,
        Integer templateId,
        String templateName,
        String templateShortName,
        Integer templateVersion,
        String subject,
        String gradeCode,
        LocalDate observationDate,
        String status,
        String notes,
        String praise,
        String areaOfGrowth,
        String nextActionStep,
        String previousActionStep,
        Instant submittedAt,
        Instant createdAt,
        Instant updatedAt,
        ObservationScoreDto score,
        List<RatingDto> ratings) {

    public record RatingDto(Integer questionId, String questionName, String domainCode, String indicatorName,
                            Integer rating, String comment) {
    }
}
