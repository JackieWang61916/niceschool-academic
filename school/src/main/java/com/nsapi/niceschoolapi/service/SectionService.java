package com.nsapi.niceschoolapi.service;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SectionService {
    public record Slot(int tcid, int cid, int day, int period, boolean ownClass) {}
    private final JdbcTemplate db;
    public SectionService(JdbcTemplate db) { this.db = db; }

    // A course can have several teachers. Only an explicit open section accepts other classes.
    public Slot resolve(int term, int sid, int cid, Integer requested) {
        List<Slot> slots = db.query("""
                select tc.tcid,tc.cid,tc.wid,tc.schid,
                       max(case when cl.classid=s.classid then 1 else 0 end) own_class
                from student s join tch_course tc on tc.cid=? and tc.term_id=? and tc.is_del=0
                join tch_class cl on cl.tcid=tc.tcid and cl.tid=tc.tid and cl.is_del=0
                join teacher t on t.tid=tc.tid and t.tchstate=0 and t.is_del=0
                where s.sid=? and s.is_del=0 and s.stustate=0 and (cl.classid=s.classid or tc.open_to_all=1)
                group by tc.tcid,tc.cid,tc.wid,tc.schid
                """, (r,i) -> new Slot(r.getInt(1), r.getInt(2), r.getInt(3), r.getInt(4), r.getBoolean(5)),
                cid, term, sid);
        if (requested != null) return slots.stream().filter(s -> s.tcid() == requested).findFirst().orElse(null);
        List<Slot> own = slots.stream().filter(Slot::ownClass).toList();
        if (own.size() == 1) return own.get(0);
        return slots.size() == 1 ? slots.get(0) : null;
    }

    public boolean conflict(int term, int sid, int excludedCourse, Slot candidate) {
        return db.queryForObject("""
                select exists(select 1 from stu_course sc join overlapping_sections o
                  on o.term_id=sc.term_id and o.left_section=sc.tcid and o.right_section=?
                  where sc.term_id=? and sc.sid=? and sc.is_del=0 and sc.cid<>?)
                """, Boolean.class, candidate.tcid(),term,sid,excludedCourse);
    }

    public boolean rosterFrozen(int tcid) {
        return db.queryForObject("select exists(select 1 from exam_session where tcid=? and active=1 and exam_kind in ('REGULAR','RETAKE'))",
                Boolean.class,tcid);
    }

    public boolean managed(int tcid) {
        return db.queryForObject("select task_id is not null from tch_course where tcid=?",Boolean.class,tcid);
    }

    // The caller holds the course lock. Legacy sections draw from one shared pool.
    public boolean hasSeat(int term,Slot slot,int exceptScid) {
        return db.queryForObject("""
                select case when target.task_id is null then
                    (select count(*) from stu_course s left join tch_course t on s.tcid=t.tcid
                     where s.cid=target.cid and s.term_id=? and s.is_del=0 and s.scid<>? and t.task_id is null)
                    < c.cmaxcount
                  else
                    (select count(*) from stu_course s where s.tcid=target.tcid and s.term_id=? and s.is_del=0 and s.scid<>?)
                    < q.capacity end
                from tch_course target join course c on c.cid=target.cid
                left join teaching_task q on q.task_id=target.task_id where target.tcid=?
                """,Boolean.class,term,exceptScid,term,exceptScid,slot.tcid());
    }

    /** Pre-enrolled required subjects may precede scheduling. Bind only a unique, non-conflicting class. */
    public void linkPending(int term, Integer student, Integer course) {
        String extra = student != null ? " and sc.sid=?" : " and sc.cid=?";
        var pending = db.queryForList("""
                select sc.scid,sc.sid,sc.cid from stu_course sc join student s on s.sid=sc.sid and s.is_del=0 and s.stustate=0
                where sc.tcid is null and sc.term_id=? and sc.is_del=0
                """ + extra + " order by sc.sid,sc.scid", term, student != null ? student : course);
        for (var row : pending) {
            int sid = ((Number) row.get("sid")).intValue();
            int cid = ((Number) row.get("cid")).intValue();
            Slot match = resolve(term, sid, cid, null);
            if (match != null && match.ownClass() && !rosterFrozen(match.tcid()) && hasSeat(term,match,((Number)row.get("scid")).intValue()) && !conflict(term, sid, cid, match)) {
                db.update("update stu_course set tcid=? where scid=? and tcid is null and is_del=0",
                        match.tcid(), row.get("scid"));
            }
        }
    }

    public boolean hasStudents(int section) {
        return db.queryForObject("""
                select exists(select 1 from stu_course where tcid=? and is_del=0)
                    or exists(select 1 from seat_wait where tcid=? and live=1)
                """,Boolean.class, section,section);
    }
}
