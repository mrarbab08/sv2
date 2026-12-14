package com.simplify.dto.attendance;

import java.math.BigDecimal;

/** One student row from dbo.IndividualAttendanceRecords. */
public class IndividualAttendanceRecordItemDto {

    private String localId;
    private String firstName;
    private String lastName;
    private Integer totalDaysMembership;
    private Integer totalDaysAbsent;
    private BigDecimal totalPia;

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

    public Integer getTotalDaysMembership() {
        return totalDaysMembership;
    }

    public void setTotalDaysMembership(Integer totalDaysMembership) {
        this.totalDaysMembership = totalDaysMembership;
    }

    public Integer getTotalDaysAbsent() {
        return totalDaysAbsent;
    }

    public void setTotalDaysAbsent(Integer totalDaysAbsent) {
        this.totalDaysAbsent = totalDaysAbsent;
    }

    public BigDecimal getTotalPia() {
        return totalPia;
    }

    public void setTotalPia(BigDecimal totalPia) {
        this.totalPia = totalPia;
    }
}
