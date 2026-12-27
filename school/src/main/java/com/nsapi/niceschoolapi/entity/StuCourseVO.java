package com.nsapi.niceschoolapi.entity;


public class StuCourseVO {
    private Integer tcid;
    private String tname;
    private String slot;
    private boolean graded;

    public Integer getTcid() { return tcid; }
    public void setTcid(Integer tcid) { this.tcid = tcid; }
    public String getTname() { return tname; }
    public void setTname(String tname) { this.tname = tname; }
    public String getSlot() { return slot; }
    public void setSlot(String slot) { this.slot = slot; }
    public boolean getGraded() { return graded; }
    public void setGraded(boolean graded) { this.graded = graded; }

    private Integer did;
    private Integer mid;
    private Integer gid;
    public Integer getDid() { return did; }
    public void setDid(Integer did) { this.did = did; }
    public Integer getMid() { return mid; }
    public void setMid(Integer mid) { this.mid = mid; }
    public Integer getGid() { return gid; }
    public void setGid(Integer gid) { this.gid = gid; }

    private Integer scid;
    private Integer sid;
    private Integer cid;
    private String stuid;
    private String sname;
    private String cname;
    private Integer classid;
    private String classname; //班级名称
    private String studytype; //班级名称

    public String getStudytype() {
        return studytype;
    }

    public void setStudytype(String studytype) {
        this.studytype = studytype;
    }

    public String getClassname() {
        return classname;
    }

    public void setClassname(String classname) {
        this.classname = classname;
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

    public Integer getIsdel() {
        return isdel;
    }

    public void setIsdel(Integer isdel) {
        this.isdel = isdel;
    }

    private Integer isdel;

}
