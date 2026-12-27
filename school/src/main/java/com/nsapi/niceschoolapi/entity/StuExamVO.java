package com.nsapi.niceschoolapi.entity;


public class StuExamVO {
    private Integer tcid;
    public Integer getTcid() { return tcid; }
    public void setTcid(Integer tcid) { this.tcid=tcid; }
    private Integer scid;
    private Integer sid;
    private Integer cid;
    private String stuid;
    private String teacherLogin;
    private Integer seid;
    private String sname;
    private String cname;
    private Integer classid;
    private String classname;
    private Integer stime;
    private Double normalexam;
    private  Double testexam;
    private Double sumexam;

    public String getTeacherLogin() {
        return teacherLogin;
    }

    public void setTeacherLogin(String teacherLogin) {
        this.teacherLogin = teacherLogin;
    }

    public Integer getSeid() {
        return seid;
    }

    public void setSeid(Integer seid) {
        this.seid = seid;
    }

    public Integer getStime() {
        return stime;
    }

    public void setStime(Integer stime) {
        this.stime = stime;
    }

    public Double getNormalexam() {
        return normalexam;
    }

    public void setNormalexam(Double normalexam) {
        this.normalexam = normalexam;
    }

    public Double getTestexam() {
        return testexam;
    }

    public void setTestexam(Double testexam) {
        this.testexam = testexam;
    }

    public Double getSumexam() {
        return sumexam;
    }

    public void setSumexam(Double sumexam) {
        this.sumexam = sumexam;
    }

    public Integer getScid() {
        return scid;
    }

    public void setScid(Integer scid) {
        this.scid = scid;
    }

    public Integer getSid() {
        return sid;
    }

    public void setSid(Integer sid) {
        this.sid = sid;
    }

    public Integer getCid() {
        return cid;
    }

    public void setCid(Integer cid) {
        this.cid = cid;
    }

    public String getStuid() {
        return stuid;
    }

    public void setStuid(String stuid) {
        this.stuid = stuid;
    }

    public String getSname() {
        return sname;
    }

    public void setSname(String sname) {
        this.sname = sname;
    }

    public String getCname() {
        return cname;
    }

    public void setCname(String cname) {
        this.cname = cname;
    }

    public Integer getClassid() {
        return classid;
    }

    public void setClassid(Integer classid) {
        this.classid = classid;
    }

    public String getClassname() {
        return classname;
    }

    public void setClassname(String classname) {
        this.classname = classname;
    }
}
