package com.nsapi.niceschoolapi.entity;


import java.io.Serializable;
import java.util.Date;

/**
 *
 * 主管教评表
 */

public class EvaluatelistinfoDB implements Serializable {
    private Integer termId;
    public Integer getTermId() { return termId; }
    public void setTermId(Integer termId) { this.termId=termId; }

    private String termName;
    public String getTermName() { return termName; }
    public void setTermName(String termName) { this.termName=termName; }


  private Integer eid; //教评编号
  private String etitle; //教评标题
  private String econtent; //教评内容
  private String eauthor; //教评编辑人
  private Date etime; //发布时间
  private String eimg; //教评标题图

  public Integer getEid() {
    return eid;
  }

  public void setEid(Integer eid) {
    this.eid = eid;
  }

  public String getEtitle() {
    return etitle;
  }

  public void setEtitle(String etitle) {
    this.etitle = etitle;
  }

  public String getEcontent() {
    return econtent;
  }

  public void setEcontent(String econtent) {
    this.econtent = econtent;
  }

  public String getEauthor() {
    return eauthor;
  }

  public void setEauthor(String eauthor) {
    this.eauthor = eauthor;
  }

  public Date getEtime() {
    return etime;
  }

  public void setEtime(Date etime) {
    this.etime = etime;
  }

  public String getEimg() {
    return eimg;
  }

  public void setEimg(String eimg) {
    this.eimg = eimg;
  }
}
