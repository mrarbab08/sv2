package com.simplify.dto.rawscores;

/**
 * One parsed row from a Rawscores CSV/Excel (before SubjectCode/GradeCode are resolved to DB codes).
 */
public class RawscoresRowDto {

    private String subjectCode;
    private String gradeCode;
    private String testLang;
    private Integer highNotMeetGL;
    private Integer approachGL;
    private Integer highApproachGL;
    private Integer meetGL;
    private Integer masterGL;
    private Integer highNotMeetGLLatest;
    private Integer approachGLLatest;
    private Integer highApproachGLLatest;
    private Integer meetGLLatest;
    private Integer masterGLLatest;

    public String getSubjectCode() {
        return subjectCode;
    }

    public void setSubjectCode(String subjectCode) {
        this.subjectCode = subjectCode;
    }

    public String getGradeCode() {
        return gradeCode;
    }

    public void setGradeCode(String gradeCode) {
        this.gradeCode = gradeCode;
    }

    public String getTestLang() {
        return testLang;
    }

    public void setTestLang(String testLang) {
        this.testLang = testLang;
    }

    public Integer getHighNotMeetGL() {
        return highNotMeetGL;
    }

    public void setHighNotMeetGL(Integer highNotMeetGL) {
        this.highNotMeetGL = highNotMeetGL;
    }

    public Integer getApproachGL() {
        return approachGL;
    }

    public void setApproachGL(Integer approachGL) {
        this.approachGL = approachGL;
    }

    public Integer getHighApproachGL() {
        return highApproachGL;
    }

    public void setHighApproachGL(Integer highApproachGL) {
        this.highApproachGL = highApproachGL;
    }

    public Integer getMeetGL() {
        return meetGL;
    }

    public void setMeetGL(Integer meetGL) {
        this.meetGL = meetGL;
    }

    public Integer getMasterGL() {
        return masterGL;
    }

    public void setMasterGL(Integer masterGL) {
        this.masterGL = masterGL;
    }

    public Integer getHighNotMeetGLLatest() {
        return highNotMeetGLLatest;
    }

    public void setHighNotMeetGLLatest(Integer highNotMeetGLLatest) {
        this.highNotMeetGLLatest = highNotMeetGLLatest;
    }

    public Integer getApproachGLLatest() {
        return approachGLLatest;
    }

    public void setApproachGLLatest(Integer approachGLLatest) {
        this.approachGLLatest = approachGLLatest;
    }

    public Integer getHighApproachGLLatest() {
        return highApproachGLLatest;
    }

    public void setHighApproachGLLatest(Integer highApproachGLLatest) {
        this.highApproachGLLatest = highApproachGLLatest;
    }

    public Integer getMeetGLLatest() {
        return meetGLLatest;
    }

    public void setMeetGLLatest(Integer meetGLLatest) {
        this.meetGLLatest = meetGLLatest;
    }

    public Integer getMasterGLLatest() {
        return masterGLLatest;
    }

    public void setMasterGLLatest(Integer masterGLLatest) {
        this.masterGLLatest = masterGLLatest;
    }
}
