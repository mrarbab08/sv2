package com.simplify.repository;

public record StudentStandardsRecordWriteRow(
        Integer studentStandardsRecordId,
        int studentStandardsUploadId,
        int districtId,
        int academicYearId,
        String quarterCode,
        String campusCode,
        int studentId,
        String localId,
        String gradeCode,
        String subjectCode,
        String teacherIdExternal,
        String standardsJson,
        String createdBy,
        String updatedBy) {
}
