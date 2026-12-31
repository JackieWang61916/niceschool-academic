package com.nsapi.niceschoolapi.service;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SectionService {
    public record Slot(int tcid, int cid, int day, int period, boolean ownClass, Integer task, int edition, boolean open,Integer roundId) {}
    private final JdbcTemplate db;
    public SectionService(JdbcTemplate db) { this.db = db; }

    // A course can have several teachers. Only an explicit open section accepts other classes.
    public Slot resolve(int term, int sid, int cid, Integer requested) {
        List<Slot> slots = db.query("""
                select tc.tcid,tc.cid,tc.wid,tc.schid,
                       max(case when cl.classid=s.classid then 1 else 0 end) own_class,
                       tc.task_id,c.edition,(c.cstate=0 and c.is_del=0) as offered,max(br.round_id) reserved_round
                from student s join tch_course tc on tc.cid=? and tc.term_id=? and tc.is_del=0
                join course c on c.cid=tc.cid
                left join choice_reservation br on br.term_id=tc.term_id and br.cid=tc.cid
                  and br.pool_id=case when tc.task_id is null then 0 else tc.tcid end
                join tch_class cl on cl.tcid=tc.tcid and cl.tid=tc.tid and cl.is_del=0
                join teacher t on t.tid=tc.tid and t.tchstate=0 and t.is_del=0
                where s.sid=? and s.is_del=0 and s.stustate=0 and (cl.classid=s.classid or tc.open_to_all=1
                  or exists(select 1 from study_permit p where p.sid=s.sid and p.term_id=tc.term_id and p.tcid=tc.tcid and p.kind='CROSS'))
                group by tc.tcid,tc.cid,tc.wid,tc.schid,tc.task_id,c.edition,c.cstate,c.is_del
                """, (r,i) -> new Slot(r.getInt(1), r.getInt(2), r.getInt(3), r.getInt(4), r.getBoolean(5),
                        r.getObject(6,Integer.class),r.getInt(7),r.getBoolean(8),r.getObject(9,Integer.class)),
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

    /** Managed additions serialize on the teaching task before the short catalog update.
     * Section assignments cannot change while the caller holds the term work lock. */
    public void lockPool(Integer task) {
        if (task!=null) db.queryForObject("select task_id from teaching_task where task_id=? for update",Integer.class,task);
    }

    public void lockSection(int tcid) {
        var tasks=db.queryForList("select task_id from tch_course where tcid=? and task_id is not null",Integer.class,tcid);
        if (!tasks.isEmpty()) lockPool(tasks.get(0));
    }

    // An optimistic read can reject a full course. Admission requires a locked check.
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
