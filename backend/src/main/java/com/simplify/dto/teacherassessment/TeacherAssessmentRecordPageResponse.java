package com.simplify.dto.teacherassessment;

import java.util.List;

/** Paginated list of teacher assessment records for a district and academic year. */
public class TeacherAssessmentRecordPageResponse {

    private List<TeacherAssessmentRecordResponse> records;
    private long totalCount;
    private int offset;
    private int limit;
    /** Quarter used for growth lookup (current quarter for today's date within the request academic year). */
    private String growthQuarterCode;

    public List<TeacherAssessmentRecordResponse> getRecords() {
        return records;
    }

    public void setRecords(List<TeacherAssessmentRecordResponse> records) {
        this.records = records;
    }

    public long getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(long totalCount) {
        this.totalCount = totalCount;
    }

    public int getOffset() {
        return offset;
    }

    public void setOffset(int offset) {
        this.offset = offset;
    }

    public int getLimit() {
        return limit;
    }

    public void setLimit(int limit) {
        this.limit = limit;
    }

    public String getGrowthQuarterCode() {
        return growthQuarterCode;
    }

    public void setGrowthQuarterCode(String growthQuarterCode) {
        this.growthQuarterCode = growthQuarterCode;
    }
}
