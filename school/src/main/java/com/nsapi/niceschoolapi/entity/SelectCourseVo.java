package com.nsapi.niceschoolapi.entity;

import java.math.BigDecimal;
/**
 *
 * 课程表，课程类型表，教师授课表，教师表，星期表，作息时间表,学生表
 */
public class SelectCourseVo {
    public record Meeting(int wid,int schid,String room,int firstWeek,int lastWeek,int parity) {}
    private java.util.List<Meeting> meetings = java.util.List.of();
    public java.util.List<Meeting> getMeetings() { return meetings; }
    public void setMeetings(java.util.List<Meeting> meetings) { this.meetings=meetings; }
    private boolean exceptional;
    public boolean isExceptional() { return exceptional; }
    public void setExceptional(boolean value) { exceptional=value; }
    private Integer reservedRound;
    public Integer getReservedRound() { return reservedRound; }
    public void setReservedRound(Integer value) { reservedRound=value; }
    private boolean examScheduled;
    public boolean isExamScheduled() { return examScheduled; }
    public void setExamScheduled(boolean examScheduled) { this.examScheduled=examScheduled; }
    private int waiting;
    public int getWaiting() { return waiting; }
    public void setWaiting(int waiting) { this.waiting=waiting; }
    private Integer tcid;
    private Integer wid;
    private Integer schid;
    private Integer termId;
    private Integer cstate;
    private String room;
    private String classname;
    private String conflict;
    private boolean openToAll;
    private boolean includeClosed;
    private boolean available;
    public boolean getAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }

    public Integer getTcid() { return tcid; }
    public void setTcid(Integer tcid) { this.tcid = tcid; }
    public Integer getWid() { return wid; }
    public void setWid(Integer wid) { this.wid = wid; }
    public Integer getSchid() { return schid; }
    public void setSchid(Integer schid) { this.schid = schid; }
    public Integer getTermId() { return termId; }
    public void setTermId(Integer termId) { this.termId = termId; }
    public Integer getCstate() { return cstate; }
    public void setCstate(Integer cstate) { this.cstate = cstate; }
    public String getRoom() { return room; }
    public void setRoom(String room) { this.room = room; }
    public String getClassname() { return classname; }
    public void setClassname(String classname) { this.classname = classname; }
    public String getConflict() { return conflict; }
    public void setConflict(String conflict) { this.conflict = conflict; }
    public boolean getOpenToAll() { return openToAll; }
    public void setOpenToAll(boolean openToAll) { this.openToAll = openToAll; }
    public boolean getIncludeClosed() { return includeClosed; }
    public void setIncludeClosed(boolean includeClosed) { this.includeClosed = includeClosed; }

    private Integer cid;//课程编号
    private String cname;//课程名称
    private BigDecimal ccredit;//学分
    private String ctname;//课程类型
    private String studytype;//选修
    private String tname;//教授教师
    private Integer cselcount;//已选人数
    private Integer cmaxcount;//限定人数
    private String wname;//周
    private String timeinterval;//天
    private String schname;//时段
    private String stuid; //学号

    public String getStuid() {
        return stuid;
    }

    public void setStuid(String stuid) {
        this.stuid = stuid;
    }

    public Integer getCid() {
        return cid;
    }

    public void setCid(Integer cid) {
        this.cid = cid;
    }

    public String getCname() {
        return cname;
    }

    public void setCname(String cname) {
        this.cname = cname;
    }

    public BigDecimal getCcredit() {
        return ccredit;
    }

    public void setCcredit(BigDecimal ccredit) {
        this.ccredit = ccredit;
    }

    public String getCtname() {
        return ctname;
    }

    public void setCtname(String ctname) {
        this.ctname = ctname;
    }

    public String getStudytype() {
        return studytype;
    }

    public void setStudytype(String studytype) {
        this.studytype = studytype;
    }

    public String getTname() {
        return tname;
    }

    public void setTname(String tname) {
        this.tname = tname;
    }

    public Integer getCselcount() {
        return cselcount;
    }

    public void setCselcount(Integer cselcount) {
        this.cselcount = cselcount;
    }

    public Integer getCmaxcount() {
        return cmaxcount;
    }

    public void setCmaxcount(Integer cmaxcount) {
        this.cmaxcount = cmaxcount;
    }

    public String getWname() {
        return wname;
    }

    public void setWname(String wname) {
        this.wname = wname;
    }

    public String getTimeinterval() {
        return timeinterval;
    }

    public void setTimeinterval(String timeinterval) {
        this.timeinterval = timeinterval;
    }

    public String getSchname() {
        return schname;
    }

    public void setSchname(String schname) {
        this.schname = schname;
    }
}
