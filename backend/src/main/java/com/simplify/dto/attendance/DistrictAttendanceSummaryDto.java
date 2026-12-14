package com.simplify.dto.attendance;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.ArrayList;
import java.util.List;

/**
 * District-wide attendance roll-up for an academic year: monthly average ADA series and headline totals.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DistrictAttendanceSummaryDto {

    /** Chronological monthly average {@code CampusADA} (one value per calendar month that has data). */
    private List<Double> allAda = new ArrayList<>();

    /** Average {@code Enrollment} across all campus-day rows in the academic year window (rounded to whole number). */
    private Long totalStudents;

    /** Average {@code AbsentCount} across those rows (rounded to whole number). */
    private Long noStudentAbsents;

    /** District-wide mean {@code CampusADA} over all matching rows, rounded to 2 decimal places. */
    private Double averageAdaPct;

    public List<Double> getAllAda() {
        return allAda;
    }

    public void setAllAda(List<Double> allAda) {
        this.allAda = allAda;
    }

    public Long getTotalStudents() {
        return totalStudents;
    }

    public void setTotalStudents(Long totalStudents) {
        this.totalStudents = totalStudents;
    }

    public Long getNoStudentAbsents() {
        return noStudentAbsents;
    }

    public void setNoStudentAbsents(Long noStudentAbsents) {
        this.noStudentAbsents = noStudentAbsents;
    }

    public Double getAverageAdaPct() {
        return averageAdaPct;
    }

    public void setAverageAdaPct(Double averageAdaPct) {
        this.averageAdaPct = averageAdaPct;
    }
}
