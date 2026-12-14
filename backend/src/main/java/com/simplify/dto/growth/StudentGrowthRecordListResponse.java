package com.simplify.dto.growth;

import java.util.List;

public class StudentGrowthRecordListResponse {

    private List<StudentGrowthRecordItemDto> records;
    private Integer districtId;
    private Integer academicYearId;
    private String quarterCode;
    private List<String> quarterSequence;

    public List<StudentGrowthRecordItemDto> getRecords() {
        return records;
    }

    public void setRecords(List<StudentGrowthRecordItemDto> records) {
        this.records = records;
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

    public String getQuarterCode() {
        return quarterCode;
    }

    public void setQuarterCode(String quarterCode) {
        this.quarterCode = quarterCode;
    }

    public List<String> getQuarterSequence() {
        return quarterSequence;
    }

    public void setQuarterSequence(List<String> quarterSequence) {
        this.quarterSequence = quarterSequence;
    }
}
