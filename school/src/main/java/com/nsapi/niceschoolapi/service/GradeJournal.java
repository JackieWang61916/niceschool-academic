package com.nsapi.niceschoolapi.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Capture the actual persisted values in the same transaction as a grade change. */
@Service
public class GradeJournal {
    private final JdbcTemplate db;
    public GradeJournal(JdbcTemplate db) { this.db = db; }

    public record Before(Integer stime, BigDecimal normal, BigDecimal exam, BigDecimal total) {}
    public Before before(int seid) {
        return db.queryForObject("select stime,normalexam,testexam,sumexam from stu_exam where seid=?",
                (r,i) -> new Before(r.getInt(1),r.getBigDecimal(2),r.getBigDecimal(3),r.getBigDecimal(4)),seid);
    }
    public void append(int seid, Before previous, String actor, String action, String reason) {
        var from = previous != null ? previous : new Before(null,null,null,null);
        int written = db.update("""
            insert into grade_history(term_id,scid,seid,actor,action_name,reason,
              from_stime,from_normal,from_exam,from_total,to_stime,to_normal,to_exam,to_total)
            select sc.term_id,sc.scid,e.seid,?,?,?,?,?,?,?,e.stime,e.normalexam,e.testexam,e.sumexam
            from stu_exam e join stu_course sc on sc.scid=e.scid where e.seid=?
            """, actor,action,reason,from.stime(),from.normal(),from.exam(),from.total(),seid);
        if (written != 1) throw new IllegalStateException("成绩变更记录保存失败");
    }
    public void recorded(int scid, int stime, String actor) {
        int seid = db.queryForObject("select seid from stu_exam where scid=? and stime=? and is_del=0",
                Integer.class, scid, stime);
        append(seid, null, actor, "提交成绩", null);
    }
    public List<Map<String,Object>> history(int seid, String teacher) {
        return db.queryForList("""
                select h.actor,h.action_name as actionName,h.reason,h.created_at as createdAt,
                  h.from_stime as fromStime,h.from_normal as fromNormal,h.from_exam as fromExam,h.from_total as fromTotal,
                  h.to_stime as toStime,h.to_normal as toNormal,h.to_exam as toExam,h.to_total as toTotal
                from grade_history h join stu_exam e on e.seid=h.seid and e.scid=h.scid
                join stu_course sc on sc.scid=h.scid and sc.term_id=h.term_id
                where h.seid=? and (? is null or exists(
                    select 1 from tch_course tc join teacher t on t.tid=tc.tid
                    where tc.tcid=sc.tcid and tc.cid=sc.cid and tc.term_id=sc.term_id and tc.is_del=0
                    and t.is_del=0 and t.tchstate=0 and t.tchid=? and sc.is_del=0 and e.is_del=0))
                order by h.change_id desc
                """,seid,teacher,teacher);
    }
}
