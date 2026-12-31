package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.events.CampusEvents;
import com.nsapi.niceschoolapi.service.ActivityService;
import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class Attendance {
    public record Start(int term,int tcid,int week,int day,int period,int minutes) {}
    public record Sign(int session,String code) {}
    public record Leave(int session,int revision,String reason) {}
    public record Review(int session,int sid,int revision,String action,String reason) {}
    public record Token(String code,long until) {}
    private record Window(int id,int tid,int section,long end,String code,long until,String login) {}
    private record Entry(int sid,String login,String status,int version) {}
    private final JdbcTemplate db;
    private final Academics data;
    private final TermService terms;
    private final CampusEvents events;
    private final ActivityService notices;
    public Attendance(JdbcTemplate db,Academics data,TermService terms,CampusEvents events,ActivityService notices) {
        this.db=db; this.data=data; this.terms=terms; this.events=events; this.notices=notices;
    }

    private Window window(int id,String teacher) {
        var rows=db.query("""
                select a.id,a.tid,a.tcid,a.ends_ms,a.rotating_code,a.code_end_ms,t.tchid
                from attendance_session a join academic_term p on p.term_id=a.term_id and p.is_current=1
                join tch_course c on c.tcid=a.tcid and c.tid=a.tid and c.is_del=0
                join teacher t on t.tid=a.tid and t.is_del=0 and t.tchstate=0 where a.id=?
                """+(teacher==null?"":" for update of a"),(r,i)->new Window(id,r.getInt(2),r.getInt(3),r.getLong(4),
                r.getString(5),r.getLong(6),r.getString(7)),id);
        require(!rows.isEmpty() && (teacher==null || rows.get(0).login.equals(teacher)),"找不到可操作的考勤");
        return rows.get(0);
    }

    public int start(String login,Start request) {
        int tid=data.teacher(login);
        require(request.term==terms.forChange().id() && request.week>=1 && request.week<=32 &&
                request.minutes>=1 && request.minutes<=60,"请核对当前学期、教学周和签到时长");
        require(db.queryForObject("""
                select count(*) from academic_slot a where a.tid=? and a.tcid=? and a.term_id=? and a.is_del=0
                  and ? between a.first_week and a.last_week and (a.parity=0 or mod(a.parity,2)=mod(?,2))
                  and a.wid=? and a.schid=?
                """,Integer.class,tid,request.tcid,request.term,request.week,request.week,request.day,request.period)>0,
                "本节没有您的授课安排");
        require(db.queryForObject("""
                select count(*) from attendance_session where tcid=? and term_id=? and
                (ends_ms>? or (week_no=? and wid=? and schid=?))
                """,Integer.class,request.tcid,request.term,System.currentTimeMillis(),request.week,request.day,request.period)==0,
                "已有进行中或相同课次的考勤");
        int id=data.create("""
                insert into attendance_session(term_id,tcid,tid,week_no,wid,schid,ends_ms) values(?,?,?,?,?,?,?)
                """,request.term,request.tcid,tid,request.week,request.day,request.period,System.currentTimeMillis()+60000L*request.minutes);
        require(db.update("""
                insert into attendance_entry(session_id,sid,scid)
                select ?,sc.sid,sc.scid from stu_course sc join student s on sc.sid=s.sid
                where sc.term_id=? and sc.tcid=? and sc.is_del=0 and s.is_del=0 and s.stustate=0
                """,id,request.term,request.tcid)>0,"教学班还没有可签到学生");
        events.publish(db.queryForList("""
                select s.stuid from attendance_entry e join student s on e.sid=s.sid where e.session_id=?
                """,String.class,id),"attendance");
        return id;
    }

    public Token code(String login,int id) {
        var w=window(id,login);
        long now=System.currentTimeMillis();
        require(w.end>now,"签到已结束");
        if (w.until>now) return new Token(w.code,w.until);
        String code=UUID.randomUUID().toString().substring(0,8).toUpperCase(Locale.ROOT);
        long until=Math.min(now+20000,w.end);
        db.update("update attendance_session set rotating_code=?,code_end_ms=? where id=?",code,until,id);
        return new Token(code,until);
    }

    public void finish(String login,int id) {
        window(id,login);
        db.update("update attendance_session set ends_ms=least(ends_ms,?),rotating_code=null,code_end_ms=0 where id=?",
                System.currentTimeMillis(),id);
        refreshStudents(id);
    }

    private void refreshStudents(int id) {
        events.publish(db.queryForList("""
                select s.stuid from attendance_entry e join student s on e.sid=s.sid where e.session_id=?
                """,String.class,id),"attendance");
    }

    private Entry own(int id,String login) {
        data.id("select id from attendance_session where id=? for share",id,"签到不存在");
        return entry(id,data.student(login));
    }

    private Entry entry(int id,int sid) {
        var rows=db.query("""
                select s.stuid,e.status,e.revision from attendance_entry e join student s on s.sid=e.sid
                join stu_course sc on e.scid=sc.scid and sc.sid=s.sid and sc.is_del=0
                join attendance_session a on a.id=e.session_id and sc.tcid=a.tcid and sc.term_id=a.term_id
                where e.session_id=? and e.sid=? and s.is_del=0 and s.stustate=0 for update of e
                """,(r,i)->new Entry(sid,r.getString(1),r.getString(2),r.getInt(3)),id,sid);
        require(rows.size()==1,"不在本次教学班考勤名单内");
        return rows.get(0);
    }

    private void change(Window w,Entry e,String actor,String state,String note) {
        require(db.update("""
                update attendance_entry set status=?,note=?,revision=revision+1,
                  checked_at=case when ? in ('PRESENT','MANUAL') then current_timestamp else null end
                where session_id=? and sid=? and revision=?
                """,state,note,state,w.id,e.sid,e.version)==1,"考勤状态已变化，请刷新");
        db.update("""
                insert into attendance_event(session_id,sid,actor,before_status,after_status,note) values(?,?,?,?,?,?)
                """,w.id,e.sid,actor,e.status,state,note);
        events.publish(List.of(w.login,e.login),"attendance");
    }

    public void sign(String login,Sign request) {
        terms.forWork();
        Entry e=own(request.session,login);
        var w=window(request.session,null);
        if (Set.of("PRESENT","MANUAL").contains(e.status)) return;
        long now=System.currentTimeMillis();
        require(w.end>now && w.until>now && w.code!=null && w.code.equalsIgnoreCase(
                Academics.text(request.code,8,"签到码")),"签到码不匹配或已过期，请查看教师展示的最新二维码");
        require(e.status.equals("ABSENT"),"已有请假记录，请联系教师核对");
        change(w,e,login,"PRESENT","课堂签到");
    }

    public void leave(String login,Leave request) {
        terms.forWork();
        var e=own(request.session,login);
        var w=window(request.session,null);
        require(e.version==request.revision && e.status.equals("ABSENT"),"当前状态不能申请请假");
        change(w,e,login,"REQUESTED",Academics.text(request.reason,300,"请假原因"));
        notices.notifyLogin(w.login,"收到课堂请假申请","/home/attendance");
    }

    public void review(String login,Review request) {
        terms.forWork();
        var w=window(request.session,login);
        var e=entry(w.id,request.sid);
        require(e.version==request.revision,"考勤记录已变化");
        String action=Academics.text(request.action,12,"操作类型");
        require(Set.of("MANUAL","ABSENT","EXCUSED","REJECT").contains(action),"操作无效");
        if (action.equals("EXCUSED") || action.equals("REJECT")) require(e.status.equals("REQUESTED"),"请假申请已处理");
        String state=action.equals("REJECT")?"ABSENT":action;
        require(!state.equals(e.status),"考勤状态没有变化");
        change(w,e,login,state,Academics.text(request.reason,300,"处理说明"));
        notices.notifyLogin(e.login,"课堂考勤记录已更新","/home/attendance");
    }

    @Transactional(readOnly=true)
    public Map<String,Object> teaching(String login) {
        int term=terms.current().id(),tid=data.teacher(login);
        var classes=db.queryForList("""
                select a.tcid id,c.cname name,a.first_week firstWeek,a.last_week lastWeek,a.parity,a.wid dayNo,a.schid period,
                   a.room from academic_slot a join course c on c.cid=a.cid
                where a.tid=? and a.term_id=? and a.is_del=0 order by c.cname,a.tcid,a.wid,a.schid
                """,tid,term);
        var sessions=db.queryForList("""
                select a.id,a.tcid,c.cname name,a.week_no weekNo,a.wid dayNo,a.schid period,a.ends_ms ends,
                  count(*) total,sum(e.status in ('PRESENT','MANUAL')) attended,sum(e.status='EXCUSED') excused,
                  sum(e.status='REQUESTED') pending from attendance_session a join attendance_entry e on a.id=e.session_id
                  join tch_course t on t.tcid=a.tcid and t.tid=a.tid and t.is_del=0 join course c on c.cid=t.cid
                where a.tid=? and a.term_id=? group by a.id,c.cname order by a.id desc
                """,tid,term);
        return Map.of("term",term,"classes",classes,"sessions",sessions);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> mine(String login) {
        return db.queryForList("""
                select a.id,a.tcid,c.cname name,a.week_no weekNo,a.wid dayNo,a.schid period,a.ends_ms ends,
                    e.note,e.status,e.checked_at checked,e.revision
                from attendance_entry e join attendance_session a on a.id=e.session_id
                join tch_course t on t.tcid=a.tcid and t.tid=a.tid join course c on c.cid=t.cid
                where a.term_id=? and e.sid=? order by a.id desc
                """,terms.current().id(),data.student(login));
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> roster(String login,int id) {
        var w=window(id,null);
        require(w.login.equals(login),"仅任课教师可查看考勤名单");
        return db.queryForList("""
                select e.sid,s.sname,s.stuid,e.scid,e.status,e.checked_at checked,e.note,e.revision,ci.classname
                from attendance_entry e join student s on e.sid=s.sid join classinfo ci on ci.classid=s.classid
                where e.session_id=? order by s.stuid
                """,id);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> scores(String login,int tcid) {
        int term=terms.current().id(),tid=data.teacher(login);
        require(db.queryForObject("select count(*) from tch_course where tcid=? and term_id=? and tid=? and is_del=0",
                Integer.class,tcid,term,tid)==1,"仅可计算本人教学班的出勤分");
        return db.queryForList("""
                select e.scid,s.stuid,s.sname,count(*) total,sum(e.status='EXCUSED') excused,
                  sum(e.status in ('PRESENT','MANUAL')) attended,sum(e.status='REQUESTED') pending,
                  case when sum(e.status='REQUESTED')=0 then
                  round(100*sum(e.status in ('PRESENT','MANUAL'))/nullif(sum(e.status<>'EXCUSED'),0),2) end score
                from attendance_session a join attendance_entry e on e.session_id=a.id
                join student s on s.sid=e.sid
                where a.term_id=? and a.tcid=? and a.tid=? and a.ends_ms<=?
                group by e.scid,s.stuid,s.sname order by s.stuid
                """,term,tcid,tid,System.currentTimeMillis());
    }
}
