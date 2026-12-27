package com.nsapi.niceschoolapi.entity;


public class TchSelStuExamVO {
    private Integer termId;
    public Integer getTermId() { return termId; }
    public void setTermId(Integer termId) { this.termId=termId; }

    private Integer tcid;
    public Integer getTcid() { return tcid; }
    public void setTcid(Integer tcid) { this.tcid=tcid; }

    private Integer cid;

    public Integer getCid() { return cid; }
    public void setCid(Integer cid) { this.cid = cid; }

    private String seid;
    private String teacherLogin;
    private Integer stime;
    private String gname;
    private Integer classid;
    private String classname;
    private String sname;

    public String getSeid() { return seid; }
    public void setSeid(String seid) { this.seid = seid; }

    public String getSname() {
        return sname;
    }

    public void setSname(String sname) {
        this.sname = sname;
    }

    public String getClassname() {
        return classname;
    }

    public void setClassname(String classname) {
        this.classname = classname;
    }

    public String getTeacherLogin() {
        return teacherLogin;
    }

    public void setTeacherLogin(String teacherLogin) {
        this.teacherLogin = teacherLogin;
    }

    public Integer getStime() {
        return stime;
    }

    public void setStime(Integer stime) {
        this.stime = stime;
    }

    public String getGname() {
        return gname;
    }

    public void setGname(String gname) {
        this.gname = gname;
    }

    public Integer getClassid() {
        return classid;
    }

    public void setClassid(Integer classid) {
        this.classid = classid;
    }
}
