package com.simplify.dto.subject;

public class DistrictSubjectItemDto {

    private Integer districtSubjectId;
    private Integer districtId;
    private Integer subjectId;
    private String subjectCode;
    private String subjectName;
    private Boolean isActive;

    public DistrictSubjectItemDto() {
    }

    public DistrictSubjectItemDto(
            Integer districtSubjectId,
            Integer districtId,
            Integer subjectId,
            String subjectCode,
            String subjectName,
            Boolean isActive) {
        this.districtSubjectId = districtSubjectId;
        this.districtId = districtId;
        this.subjectId = subjectId;
        this.subjectCode = subjectCode;
        this.subjectName = subjectName;
        this.isActive = isActive;
    }

    public Integer getDistrictSubjectId() {
        return districtSubjectId;
    }

    public void setDistrictSubjectId(Integer districtSubjectId) {
        this.districtSubjectId = districtSubjectId;
    }

    public Integer getDistrictId() {
        return districtId;
    }

    public void setDistrictId(Integer districtId) {
        this.districtId = districtId;
    }

    public Integer getSubjectId() {
        return subjectId;
    }

    public void setSubjectId(Integer subjectId) {
        this.subjectId = subjectId;
    }

    public String getSubjectCode() {
        return subjectCode;
    }

    public void setSubjectCode(String subjectCode) {
        this.subjectCode = subjectCode;
    }

    public String getSubjectName() {
        return subjectName;
    }

    public void setSubjectName(String subjectName) {
        this.subjectName = subjectName;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }
}
