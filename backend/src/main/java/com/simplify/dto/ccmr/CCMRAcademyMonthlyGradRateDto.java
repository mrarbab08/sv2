package com.simplify.dto.ccmr;

import java.util.ArrayList;
import java.util.List;

public class CCMRAcademyMonthlyGradRateDto {

    private String school;
    private List<CCMRAcademyMonthGradRateDto> months = new ArrayList<>();

    public String getSchool() {
        return school;
    }

    public void setSchool(String school) {
        this.school = school;
    }

    public List<CCMRAcademyMonthGradRateDto> getMonths() {
        return months;
    }

    public void setMonths(List<CCMRAcademyMonthGradRateDto> months) {
        this.months = months;
    }
}
