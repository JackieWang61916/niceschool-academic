package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import com.nsapi.niceschoolapi.service.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class SeatQueue {
    public record Pool(int term,int cid,int poolId) {}
    public record Join(int term,int cid,int tcid) {}
    public record Cancel(long ticket) {}
    public record Ticket(long id,int sid,int tcid) {}
    private final JdbcTemplate db;
    private final Academics people;
    private final RegistrationRules rules;
    private final ActivityService activity;
    private final SelectCourseMapper courses;
    private final SectionService sections;
    private final TermService terms;
    private final ApplicationEventPublisher events;

    public SeatQueue(JdbcTemplate db, Academics people, RegistrationRules rules, ActivityService activity,
                     SelectCourseMapper courses, SectionService sections, TermService terms, ApplicationEventPublisher events) {
        this.db=db; this.people=people; this.rules=rules; this.activity=activity;
        this.courses=courses; this.sections=sections; this.terms=terms; this.events=events;
    }

    public Pool pool(int term,int cid,int section) {
        return new Pool(term,cid,sections.managed(section)?section:0);
    }

    public Pool previous(int scid) {
        return db.queryForObject("""
                select s.term_id,s.cid,case when t.task_id is null then 0 else t.tcid end
                from stu_course s left join tch_course t on t.tcid=s.tcid where s.scid=?
                """,(r,i)->new Pool(r.getInt(1),r.getInt(2),r.getInt(3)),scid);
    }

    public Ticket head(Pool pool) {
        var rows=db.query("""
                select ticket,sid,tcid from seat_wait where term_id=? and cid=? and pool_id=? and live=1
                order by ticket limit 1
                """,(r,i)->new Ticket(r.getLong(1),r.getInt(2),r.getInt(3)),pool.term(),pool.cid(),pool.poolId());
        return rows.isEmpty()?null:rows.get(0);
    }

    public void released(Pool pool) {
        if (head(pool)!=null) events.publishEvent(pool);
    }

    public void selected(int term,int sid,int cid) {
        db.update("""
                update seat_wait set live=null,state='CANCELLED',note='已选择本课程',resolved_at=current_timestamp
                where term_id=? and sid=? and cid=? and live=1
                """,term,sid,cid);
    }

    public void join(String login,Join input) {
        var term=terms.forWork();
        require(term.id()==input.term() && term.enrollment(),"学期已切换或选课已关闭");
        Integer sid=courses.studentId(login);
        require(sid!=null && courses.lockCourse(input.cid())!=null && courses.canEnroll(input.cid(),true),"学生或课程不可用");
        var slot=sections.resolve(term.id(),sid,input.cid(),input.tcid());
        require(slot!=null,"教学班未向你开放");
        require(slot.roundId()==null,"志愿分配期间请使用志愿候补选项");
        require(!sections.rosterFrozen(slot.tcid()),"该班已安排考试，不能候补");
        require(courses.lockEnrollments(sid,input.cid()).isEmpty(),"已经选择本门课");
        String window=rules.window(term.id(),sid);
        require(window==null || rules.exceptional(term.id(),sid,input.tcid()),window);
        String policy=rules.check(term.id(),sid,input.cid(),0,input.tcid());
        require(policy==null,policy);
        require(!sections.conflict(term.id(),sid,input.cid(),slot),"与已选课程冲突");
        var pool=pool(term.id(),input.cid(),input.tcid());
        require(!sections.hasSeat(term.id(),slot,0) || head(pool)!=null,"仍有可用名额，请直接选课");
        require(db.queryForObject("select count(*) from seat_wait where term_id=? and sid=? and cid=? and live=1",
                Integer.class,term.id(),sid,input.cid())==0,"你已在该课程的候补队列中");
        db.update("insert into seat_wait(term_id,sid,cid,tcid,pool_id) values(?,?,?,?,?)",
                term.id(),sid,input.cid(),input.tcid(),pool.poolId());
    }

    public void cancel(String login,long ticket) {
        var term=terms.forWork();
        int sid=people.student(login);
        var list=db.query("""
                select cid,pool_id from seat_wait where ticket=? and sid=? and term_id=? and live=1
                """,(r,i)->new Pool(term.id(),r.getInt(1),r.getInt(2)),ticket,sid,term.id());
        require(list.size()==1,"候补记录已处理或不存在");
        courses.lockCourse(list.get(0).cid());
        require(db.update("""
                update seat_wait set live=null,state='CANCELLED',note='主动取消',resolved_at=current_timestamp
                where ticket=? and sid=? and live=1
                """,ticket,sid)==1,"候补记录已处理");
        released(list.get(0));
    }

    public Map<String,Object> mine(String login) {
        var term=terms.current();
        int sid=people.student(login);
        var rows=db.queryForList("""
                select w.ticket,w.tcid,c.cname,t.tname,w.state,w.note,w.queued_at as entered,w.resolved_at as resolved,
                  case when w.live=1 then (select count(*) from seat_wait ahead
                   where ahead.term_id=w.term_id and ahead.cid=w.cid and ahead.pool_id=w.pool_id
                    and ahead.ticket<=w.ticket and ahead.live=1) end as positionNo
                from seat_wait w join course c on c.cid=w.cid join tch_course tc on tc.tcid=w.tcid
                join teacher t on t.tid=tc.tid where w.term_id=? and w.sid=?
                order by w.live desc,w.ticket desc limit 200
                """,term.id(),sid);
        String status=term.enrollment()?rules.window(term.id(),sid):"当前学期选退课尚未开放";
        return Map.of("term",term,"rows",rows,"windows",rules.windows(term.id(),sid),"block",status==null?"":status);
    }

    public List<Pool> backlog() {
        return db.query("""
                select term_id,cid,pool_id from seat_wait where term_id=? and live=1
                group by term_id,cid,pool_id order by min(ticket)
                """,(r,i)->new Pool(r.getInt(1),r.getInt(2),r.getInt(3)),terms.current().id());
    }

    // Only one student is locked per transaction. Recheck the FIFO head after acquiring the course lock.
    public boolean advance(Pool pool) {
        var term=terms.forWork();
        if (!term.enrollment() || term.id()!=pool.term()) return false;
        var candidate=head(pool);
        if (candidate==null) return false;
        int sid=candidate.sid();
        Integer active=courses.lockStudentId(sid);
        if (pool.poolId()!=0) sections.lockSection(candidate.tcid());
        if (courses.lockCourse(pool.cid())==null) return false;
        if (!candidate.equals(head(pool))) return true;
        var slot=active==null?null:sections.resolve(term.id(),sid,pool.cid(),candidate.tcid());
        String failure=null;
        if (slot==null) failure="学籍或教学班资格已变化";
        else if (sections.rosterFrozen(slot.tcid())) failure="教学班已安排考试";
        else if (!courses.canEnroll(pool.cid(),true)) return false;
        else if (!sections.hasSeat(term.id(),slot,0)) return false;
        else if (!courses.lockEnrollments(sid,pool.cid()).isEmpty()) failure="已选择本门课";
        else if (sections.conflict(term.id(),sid,pool.cid(),slot)) failure="与当前课表冲突";
        else {
            // A closed time window is temporary. Preserve the student's turn.
            if (rules.window(term.id(),sid)!=null && !rules.exceptional(term.id(),sid,candidate.tcid())) return false;
            failure=rules.check(term.id(),sid,pool.cid(),0,candidate.tcid());
        }
        if (failure==null) {
            require(courses.addCourse(sid,pool.cid(),candidate.tcid(),term.id())==1,"递补未生效");
            courses.refreshSeatCount(pool.cid());
        }
        String note=failure==null?"递补成功，已加入课表":failure;
        require(db.update("""
                update seat_wait set live=null,state=?,note=?,resolved_at=current_timestamp
                where ticket=? and live=1
                """,failure==null?"PROMOTED":"SKIPPED",note,candidate.id())==1,"候补状态已改变");
        activity.notifyStudent(sid,"教学班 #"+candidate.tcid()+" 候补 · "+note,"/home/waitlist");
        return true;
    }
}
