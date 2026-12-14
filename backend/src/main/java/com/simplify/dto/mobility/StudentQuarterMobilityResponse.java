package com.simplify.dto.mobility;

public class StudentQuarterMobilityResponse {

    private Integer districtId;
    private Integer academicYearId;
    private String campusCode;
    private String currentQuarterCode;
    private String previousQuarterCode;
    private boolean comparisonAvailable;
    /** Distinct students in the current quarter (total). */
    private Long totalStudents;
    /** Distinct students in the previous quarter. Null when comparison is unavailable. */
    private Long previousTotalStudents;
    /** Students in current quarter but not previous. Null when comparison is unavailable. */
    private Long incomingStudents;
    /** Students in previous quarter but not current. Null when comparison is unavailable. */
    private Long outgoingStudents;
    /** Students present in both quarters. Null when comparison is unavailable. */
    private Long retainedStudents;
    /** incoming − outgoing. Null when comparison is unavailable. */
    private Long netChange;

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

    public String getCampusCode() {
        return campusCode;
    }

    public void setCampusCode(String campusCode) {
        this.campusCode = campusCode;
    }

    public String getCurrentQuarterCode() {
        return currentQuarterCode;
    }

    public void setCurrentQuarterCode(String currentQuarterCode) {
        this.currentQuarterCode = currentQuarterCode;
    }

    public String getPreviousQuarterCode() {
        return previousQuarterCode;
    }

    public void setPreviousQuarterCode(String previousQuarterCode) {
        this.previousQuarterCode = previousQuarterCode;
    }

    public boolean isComparisonAvailable() {
        return comparisonAvailable;
    }

    public void setComparisonAvailable(boolean comparisonAvailable) {
        this.comparisonAvailable = comparisonAvailable;
    }

    public Long getTotalStudents() {
        return totalStudents;
    }

    public void setTotalStudents(Long totalStudents) {
        this.totalStudents = totalStudents;
    }

    public Long getPreviousTotalStudents() {
        return previousTotalStudents;
    }

    public void setPreviousTotalStudents(Long previousTotalStudents) {
        this.previousTotalStudents = previousTotalStudents;
    }

    public Long getIncomingStudents() {
        return incomingStudents;
    }

    public void setIncomingStudents(Long incomingStudents) {
        this.incomingStudents = incomingStudents;
    }

    public Long getOutgoingStudents() {
        return outgoingStudents;
    }

    public void setOutgoingStudents(Long outgoingStudents) {
        this.outgoingStudents = outgoingStudents;
    }

    public Long getRetainedStudents() {
        return retainedStudents;
    }

    public void setRetainedStudents(Long retainedStudents) {
        this.retainedStudents = retainedStudents;
    }

    public Long getNetChange() {
        return netChange;
    }

    public void setNetChange(Long netChange) {
        this.netChange = netChange;
    }
}
