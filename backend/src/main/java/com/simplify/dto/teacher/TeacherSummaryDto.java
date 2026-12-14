package com.simplify.dto.teacher;

public class TeacherSummaryDto {

    private Integer teacherId;
    private String teacherIdExternal;
    private String firstName;
    private String lastName;

    public TeacherSummaryDto() {
    }

    public Integer getTeacherId() {
        return teacherId;
    }

    public void setTeacherId(Integer teacherId) {
        this.teacherId = teacherId;
    }

    public String getTeacherIdExternal() {
        return teacherIdExternal;
    }

    public void setTeacherIdExternal(String teacherIdExternal) {
        this.teacherIdExternal = teacherIdExternal;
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
}
