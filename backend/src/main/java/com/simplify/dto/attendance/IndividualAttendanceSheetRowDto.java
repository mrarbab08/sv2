package com.simplify.dto.attendance;

/**
 * Parsed row from the sheet: Local ID, name parts, Total Days Membership, Total Days Absent (Total PIA is computed on save).
 */
public class IndividualAttendanceSheetRowDto {

    private String localId;
    private String firstName;
    private String lastName;
    private String middleName;
    private Integer totalDaysMembership;
    private Integer totalDaysAbsent;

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

    public String getMiddleName() {
        return middleName;
    }

    public void setMiddleName(String middleName) {
        this.middleName = middleName;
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

    /** For skipped-row payloads: "Last, First Middle". */
    public String resolveDisplayName() {
        String last = blankToNull(lastName);
        String first = blankToNull(firstName);
        String mid = blankToNull(middleName);
        if (last == null && first == null && mid == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        if (last != null) {
            sb.append(last);
        }
        if (first != null) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(first);
        }
        if (mid != null) {
            sb.append(sb.length() > 0 ? " " : "").append(mid);
        }
        return sb.toString();
    }

    private static String blankToNull(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        return s.trim();
    }
}
