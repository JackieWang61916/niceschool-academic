package com.nsapi.niceschoolapi.entity;

import java.math.BigDecimal;

public class Course {
    private Integer scid;
    public Integer getScid() { return scid; }
    public void setScid(Integer scid) { this.scid=scid; }

    private Integer cid;
    private String cname;
    private BigDecimal ccredit;
    private BigDecimal cperiod;
    private Integer cstate;
    private Integer sharedCount;
    public Integer getSharedCount() { return sharedCount; }
    public void setSharedCount(Integer sharedCount) { this.sharedCount=sharedCount; }
    private Integer cselcount;
    private Integer cmaxcount;
    private Integer ctid;
    private Integer did;
    private String studytype;
    private String ctname;
    private String wname;
    private String timeinterval;
    private String schname;
    private String dname;
    private Integer isdel;

    public Integer getIsdel() {
        return isdel;
    }

    public void setIsdel(Integer isdel) {
        this.isdel = isdel;
    }

    public String getDname() {
        return dname;
    }

    public void setDname(String dname) {
        this.dname = dname;
    }

    public String getCname() {
        return cname;
    }

    public void setCname(String cname) {
        this.cname = cname;
    }

    public Integer getCid() {
        return cid;
    }

    public void setCid(Integer cid) {
        this.cid = cid;
    }

    public BigDecimal getCcredit() {
        return ccredit;
    }

    public void setCcredit(BigDecimal ccredit) {
        this.ccredit = ccredit;
    }

    public BigDecimal getCperiod() {
        return cperiod;
    }

    public void setCperiod(BigDecimal cperiod) {
        this.cperiod = cperiod;
    }

    public Integer getCstate() {
        return cstate;
    }

    public void setCstate(Integer cstate) {
        this.cstate = cstate;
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

    public Integer getCtid() {
        return ctid;
    }

    public void setCtid(Integer ctid) {
        this.ctid = ctid;
    }

    public String getCtname() {
        return ctname;
    }

    public void setCtname(String ctname) {
        this.ctname = ctname;
    }
    public String getWname() { return wname; }
    public void setWname(String wname) { this.wname = wname; }
    public String getTimeinterval() { return timeinterval; }
    public void setTimeinterval(String timeinterval) { this.timeinterval = timeinterval; }

    public String getSchname() { return schname; }

    public void setSchname(String schname) { this.schname = schname; }

    public Integer getDid() {
        return did;
    }

    public void setDid(Integer did) {
        this.did = did;
    }

    public String getStudytype() {
        return studytype;
    }

    public void setStudytype(String studytype) {
        this.studytype = studytype;
    }
}
