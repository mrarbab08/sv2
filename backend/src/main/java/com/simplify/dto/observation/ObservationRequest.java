package com.simplify.dto.observation;

import java.time.LocalDate;
import java.util.List;

/** Create/update payload for an observation (draft or submitted). */
public class ObservationRequest {

    private Integer districtId;
    private Integer academicYearId;
    private String quarterCode;
    private Integer campusId;
    private Integer teacherId;
    private Integer observerUserId;
    private Integer templateId;
    private String subject;
    private String gradeCode;
    private LocalDate observationDate;
    /** Draft or Submitted. */
    private String status;
    private String notes;
    private String praise;
    private String areaOfGrowth;
    private String nextActionStep;
    private String previousActionStep;
    private List<RatingRequest> ratings;

    public Integer getDistrictId() { return districtId; }
    public void setDistrictId(Integer districtId) { this.districtId = districtId; }
    public Integer getAcademicYearId() { return academicYearId; }
    public void setAcademicYearId(Integer academicYearId) { this.academicYearId = academicYearId; }
    public String getQuarterCode() { return quarterCode; }
    public void setQuarterCode(String quarterCode) { this.quarterCode = quarterCode; }
    public Integer getCampusId() { return campusId; }
    public void setCampusId(Integer campusId) { this.campusId = campusId; }
    public Integer getTeacherId() { return teacherId; }
    public void setTeacherId(Integer teacherId) { this.teacherId = teacherId; }
    public Integer getObserverUserId() { return observerUserId; }
    public void setObserverUserId(Integer observerUserId) { this.observerUserId = observerUserId; }
    public Integer getTemplateId() { return templateId; }
    public void setTemplateId(Integer templateId) { this.templateId = templateId; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getGradeCode() { return gradeCode; }
    public void setGradeCode(String gradeCode) { this.gradeCode = gradeCode; }
    public LocalDate getObservationDate() { return observationDate; }
    public void setObservationDate(LocalDate observationDate) { this.observationDate = observationDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getPraise() { return praise; }
    public void setPraise(String praise) { this.praise = praise; }
    public String getAreaOfGrowth() { return areaOfGrowth; }
    public void setAreaOfGrowth(String areaOfGrowth) { this.areaOfGrowth = areaOfGrowth; }
    public String getNextActionStep() { return nextActionStep; }
    public void setNextActionStep(String nextActionStep) { this.nextActionStep = nextActionStep; }
    public String getPreviousActionStep() { return previousActionStep; }
    public void setPreviousActionStep(String previousActionStep) { this.previousActionStep = previousActionStep; }
    public List<RatingRequest> getRatings() { return ratings; }
    public void setRatings(List<RatingRequest> ratings) { this.ratings = ratings; }

    public static class RatingRequest {
        private Integer questionId;
        /** 1-4, or null for N/A. */
        private Integer rating;
        private String comment;

        public Integer getQuestionId() { return questionId; }
        public void setQuestionId(Integer questionId) { this.questionId = questionId; }
        public Integer getRating() { return rating; }
        public void setRating(Integer rating) { this.rating = rating; }
        public String getComment() { return comment; }
        public void setComment(String comment) { this.comment = comment; }
    }
}
