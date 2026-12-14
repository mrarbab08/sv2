package com.simplify.dto.observation;

import java.util.List;

/** Template + sections + questions as returned to the portal. */
public record ObservationTemplateDto(
        Integer templateId,
        String templateKey,
        String name,
        String shortName,
        String subject,
        String lessonType,
        List<String> grades,
        String source,
        String status,
        Integer version,
        List<SectionDto> sections) {

    public record SectionDto(
            Integer sectionId,
            String sectionKey,
            String domainCode,
            String name,
            String alignment,
            String guidingQuestion,
            List<QuestionDto> questions) {
    }

    public record QuestionDto(
            Integer questionId,
            String questionKey,
            String name,
            String prompt,
            String helpText,
            boolean required,
            boolean active,
            List<RubricLevelDto> levels) {
    }

    public record RubricLevelDto(Integer score, List<String> descriptors) {
    }
}
