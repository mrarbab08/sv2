package com.simplify.repository;

public record StudentStandardsColumnWriteRow(
        Integer studentStandardsColumnId,
        int studentStandardsUploadId,
        int districtId,
        int academicYearId,
        String quarterCode,
        String gradeCode,
        String subjectCode,
        String standardCode,
        short sortOrder,
        Short columnIndex) {
}
