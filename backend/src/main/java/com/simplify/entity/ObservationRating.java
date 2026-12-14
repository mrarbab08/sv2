package com.simplify.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

/**
 * One rating for one question. {@code Rating} is 1-4, or NULL when the indicator was marked N/A.
 * Domain/indicator are denormalized from the template so historical analytics stay stable.
 */
@Entity
@Table(name = "ObservationRatings")
public class ObservationRating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "RatingId")
    private Integer ratingId;

    @Column(name = "ObservationId", nullable = false)
    private Integer observationId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ObservationId", insertable = false, updatable = false)
    @JsonIgnore
    private Observation observation;

    @Column(name = "QuestionId", nullable = false)
    private Integer questionId;

    @Column(name = "DomainCode", nullable = false, length = 10)
    private String domainCode;

    @Column(name = "IndicatorName", nullable = false, length = 150)
    private String indicatorName;

    @Column(name = "Rating")
    private Integer rating;

    @Column(name = "Comment", length = 1000)
    private String comment;

    public Integer getRatingId() { return ratingId; }
    public void setRatingId(Integer ratingId) { this.ratingId = ratingId; }
    public Integer getObservationId() { return observationId; }
    public void setObservationId(Integer observationId) { this.observationId = observationId; }
    public Observation getObservation() { return observation; }
    public void setObservation(Observation observation) { this.observation = observation; }
    public Integer getQuestionId() { return questionId; }
    public void setQuestionId(Integer questionId) { this.questionId = questionId; }
    public String getDomainCode() { return domainCode; }
    public void setDomainCode(String domainCode) { this.domainCode = domainCode; }
    public String getIndicatorName() { return indicatorName; }
    public void setIndicatorName(String indicatorName) { this.indicatorName = indicatorName; }
    public Integer getRating() { return rating; }
    public void setRating(Integer rating) { this.rating = rating; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
}
