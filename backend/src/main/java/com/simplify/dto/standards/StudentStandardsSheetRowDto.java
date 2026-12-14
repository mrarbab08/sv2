package com.simplify.dto.standards;

import java.util.ArrayList;
import java.util.List;

/** One sheet row: fixed keys plus unpivoted standard column values. */
public class StudentStandardsSheetRowDto {

    private String localId;
    private String gradeCode;
    private String subjectCode;
    private List<StandardCell> standards = new ArrayList<>();

    public String getLocalId() {
        return localId;
    }

    public void setLocalId(String localId) {
        this.localId = localId;
    }

    public String getGradeCode() {
        return gradeCode;
    }

    public void setGradeCode(String gradeCode) {
        this.gradeCode = gradeCode;
    }

    public String getSubjectCode() {
        return subjectCode;
    }

    public void setSubjectCode(String subjectCode) {
        this.subjectCode = subjectCode;
    }

    public List<StandardCell> getStandards() {
        return standards;
    }

    public void setStandards(List<StandardCell> standards) {
        this.standards = standards;
    }

    public record StandardCell(String standardCode, String standardValue, short sortOrder) {
    }
}
