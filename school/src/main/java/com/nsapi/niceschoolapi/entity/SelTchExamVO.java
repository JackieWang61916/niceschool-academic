package com.nsapi.niceschoolapi.entity;


public class SelTchExamVO {
    private Integer termId;
    public Integer getTermId() { return termId; }
    public void setTermId(Integer termId) { this.termId=termId; }

    private String tname;
    private String tid;

    public String getTid() {
        return tid;
    }

    public void setTid(String tid) {
        this.tid = tid;
    }

    public String getTname() {
        return tname;
    }

    public void setTname(String tname) {
        this.tname = tname;
    }
}
