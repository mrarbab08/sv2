package com.simplify.dto.ccmr;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One CCMR student row for a district, year, month tab, and academy. */
public class CCMRRecordItemDto {

    private String firstName;
    private String lastName;
    private String localId;
    private String academyCode;
    private String campusCode;
    private String campusName;
    private String gradeCode;
    private LocalDate dateEntered;
    private BigDecimal credits;
    private Boolean ccmrMet;
    private String planA;
    private String planB;

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getLocalId() {
        return localId;
    }

    public void setLocalId(String localId) {
        this.localId = localId;
    }

    public String getAcademyCode() {
        return academyCode;
    }

    public void setAcademyCode(String academyCode) {
        this.academyCode = academyCode;
    }

    public String getCampusCode() {
        return campusCode;
    }

    public void setCampusCode(String campusCode) {
        this.campusCode = campusCode;
    }

    public String getCampusName() {
        return campusName;
    }

    public void setCampusName(String campusName) {
        this.campusName = campusName;
    }

    public String getGradeCode() {
        return gradeCode;
    }

    public void setGradeCode(String gradeCode) {
        this.gradeCode = gradeCode;
    }

    public LocalDate getDateEntered() {
        return dateEntered;
    }

    public void setDateEntered(LocalDate dateEntered) {
        this.dateEntered = dateEntered;
    }

    public BigDecimal getCredits() {
        return credits;
    }

    public void setCredits(BigDecimal credits) {
        this.credits = credits;
    }

    public Boolean getCcmrMet() {
        return ccmrMet;
    }

    public void setCcmrMet(Boolean ccmrMet) {
        this.ccmrMet = ccmrMet;
    }

    public String getPlanA() {
        return planA;
    }

    public void setPlanA(String planA) {
        this.planA = planA;
    }

    public String getPlanB() {
        return planB;
    }

    public void setPlanB(String planB) {
        this.planB = planB;
    }
}
