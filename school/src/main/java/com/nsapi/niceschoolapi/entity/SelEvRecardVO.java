package com.nsapi.niceschoolapi.entity;

/** One teacher and course displayed on the student's appraisal form. */
public class SelEvRecardVO {
    private String tchid;
    private String tname;
    private String cname;
    private boolean rated;

    public boolean isRated() { return rated; }
    public void setRated(boolean rated) { this.rated = rated; }

    public String getTchid() { return tchid; }
    public void setTchid(String tchid) { this.tchid = tchid; }
    public String getTname() { return tname; }
    public void setTname(String tname) { this.tname = tname; }
    public String getCname() { return cname; }
    public void setCname(String cname) { this.cname = cname; }
}
