package com.simplify.dto.ccmr;

import java.math.BigDecimal;
import java.time.LocalDate;

public class CCMRSheetRowDto {

    private String localId;
    private String firstName;
    private String lastName;
    private LocalDate dateEntered;
    private String academyCode;
    private BigDecimal credits;
    private Boolean ccmrMet;
    private String planA;
    private String planB;

    public String getLocalId() {
        return localId;
    }

    public void setLocalId(String localId) {
        this.localId = localId;
    }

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

    public LocalDate getDateEntered() {
        return dateEntered;
    }

    public void setDateEntered(LocalDate dateEntered) {
        this.dateEntered = dateEntered;
    }

    public String getAcademyCode() {
        return academyCode;
    }

    public void setAcademyCode(String academyCode) {
        this.academyCode = academyCode;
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

    public String resolveDisplayName() {
        String fn = firstName != null ? firstName.trim() : "";
        String ln = lastName != null ? lastName.trim() : "";
        if (!fn.isEmpty() && !ln.isEmpty()) {
            return fn + " " + ln;
        }
        if (!ln.isEmpty()) {
            return ln;
        }
        if (!fn.isEmpty()) {
            return fn;
        }
        return "";
    }
}
