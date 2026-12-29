package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.service.ActivityService;
import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class ExamOffice {
    public record Arrange(int term,int section,String kind,LocalDateTime start,LocalDateTime end,
                          List<String> rooms,List<Integer> proctors) {}
    public record Candidate(int sid,int scid,String number,String name) {}
    public record Hall(String room,int tid,String teacher,List<Candidate> students) {}
    public record Layout(List<Hall> halls,int candidates) {}
    public record Score(int exam,int sid,int revision,BigDecimal score) {}
    public record Review(int exam,int sid,int revision,boolean approve,String note) {}
    public record Cancel(int exam) {}

    private final JdbcTemplate db;
    private final Academics data;
    private final TermService terms;
    private final ActivityService activity;
    private final TeachingPlan resources;

    public ExamOffice(JdbcTemplate db,Academics data,TermService terms,ActivityService activity,TeachingPlan resources) {
        this.db=db; this.data=data; this.terms=terms; this.activity=activity; this.resources=resources;
    }

    private static LocalDateTime now() { return LocalDateTime.now(ZoneId.of("Asia/Shanghai")); }

    public Map<String,Object> office() {
        var term=terms.current();
        var sections=data.choices("""
                select t.tcid,concat(c.cname,' · ',p.tname,' · #',t.tcid) from tch_course t
                join course c on c.cid=t.cid join teacher p on p.tid=t.tid
                where t.term_id=? and t.is_del=0 order by c.cname,t.tcid
                """,term.id());
        var exams=db.queryForList("""
                select e.exam_id as id,e.tcid,c.cname,e.exam_kind as kind,e.begins_at as starts,e.ends_at as ends,
                h.room,t.tname,count(x.sid) as quantity from exam_session e join tch_course tc on e.tcid=tc.tcid
                join course c on c.cid=tc.cid join exam_hall h on h.exam_id=e.exam_id
                join teacher t on t.tid=h.proctor join exam_seat x on x.exam_id=e.exam_id and x.room=h.room
                where e.term_id=? and e.active=1
                group by e.exam_id,e.tcid,c.cname,e.exam_kind,e.begins_at,e.ends_at,h.room,t.tname order by e.begins_at,h.room
                """,term.id());
        var reviews=db.queryForList("""
                select e.exam_id as exam,e.exam_kind as kind,c.cname,s.sname,s.stuid,s.sid,x.score,x.revision
                from exam_session e join exam_seat x on e.exam_id=x.exam_id join student s on x.sid=s.sid
                join tch_course tc on tc.tcid=e.tcid join course c on c.cid=tc.cid
                where e.active=1 and x.publication='SUBMITTED' order by e.exam_id,x.sid
                """);
        return Map.of("term",term,"sections",sections,"sessions",exams,"rooms",resources.rooms(),"reviews",reviews,
                "teachers",data.choices("select tid,concat(tname,' · ',tchid) from teacher where is_del=0 and tchstate=0 order by tid"));
    }

    private List<Candidate> candidates(Arrange input) {
        String filter=switch (input.kind()) {
            case "REGULAR" -> "";
            case "MAKEUP" -> """
                    and exists(select 1 from stu_exam e where e.scid=sc.scid and e.is_del=0
                                and e.publication='PUBLISHED' and e.sumexam<coalesce(p.pass_mark,60))
                    and not exists(select 1 from stu_exam e where e.scid=sc.scid and e.is_del=0
                                    and e.publication='PUBLISHED' and e.sumexam>=coalesce(p.pass_mark,60))
                    """;
            case "DEFERRED" -> """
                    and exists(select 1 from exam_seat x join exam_session b on b.exam_id=x.exam_id
                                where x.scid=sc.scid and b.active=1 and x.attendance='DEFERRED')
                    """;
            case "RETAKE" -> """
                    and exists(select 1 from stu_exam e join stu_course before_sc on e.scid=before_sc.scid
                      where before_sc.sid=sc.sid and before_sc.cid=sc.cid and before_sc.term_id<>sc.term_id
                       and before_sc.is_del=0 and e.is_del=0 and e.publication='PUBLISHED' and e.sumexam<coalesce(p.pass_mark,60))
                    """;
            default -> throw new com.nsapi.niceschoolapi.common.exception.WorkflowException("考试类型无效");
        };
        return db.query("""
                select s.sid,sc.scid,s.stuid,s.sname from stu_course sc join student s on s.sid=sc.sid
                left join student_curriculum sp on sp.sid=s.sid left join curriculum p on p.plan_id=sp.plan_id
                where sc.tcid=? and sc.term_id=? and sc.is_del=0 and s.is_del=0 and s.stustate=0
                """ + filter + " order by s.stuid,s.sid",
                (r,i)->new Candidate(r.getInt(1),r.getInt(2),r.getString(3),r.getString(4)),input.section(),input.term());
    }

    @Transactional(readOnly=true)
    public Layout preview(Arrange input) {
        require(terms.current().id()==input.term(),"学期已切换，请刷新");
        require(input.kind()!=null && input.start()!=null && input.end()!=null && input.end().isAfter(input.start())
                && Duration.between(input.start(),input.end()).compareTo(Duration.ofHours(6))<=0
                && input.start().toLocalDate().equals(input.end().toLocalDate()),"请设置同一天内且不超过 6 小时的考试");
        require(input.rooms()!=null && input.proctors()!=null && input.rooms().size()<=200 && input.proctors().size()<=200,
                "每次可指定最多 200 个考场和监考教师");
        require(db.queryForObject("select count(*) from tch_course where is_del=0 and term_id=? and tcid=?",
                Integer.class,input.term(),input.section())==1,"无效教学班");
        require(db.queryForObject("select count(*) from exam_session where tcid=? and exam_kind=? and active=1",
                Integer.class,input.section(),input.kind())==0,"该教学班已有同类型考试");
        var candidates=candidates(input);
        require(!candidates.isEmpty(),"该教学班没有符合条件的考生");
        Set<Integer> occupiedStudents=new HashSet<>(db.queryForList("""
                select x.sid from exam_seat x join exam_session e on x.exam_id=e.exam_id
                where e.active=1 and x.attendance='ASSIGNED' and e.begins_at<? and e.ends_at>?
                """,Integer.class,input.end(),input.start()));
        require(candidates.stream().noneMatch(s->occupiedStudents.contains(s.sid())),"部分考生已有同一时段的考试");
        Set<String> occupiedRooms=new HashSet<>();
        Set<Integer> busyTeachers=new HashSet<>();
        db.query("""
                select h.room,h.proctor from exam_hall h join exam_session e on e.exam_id=h.exam_id
                where e.active=1 and e.begins_at<? and e.ends_at>?
                """,r->{occupiedRooms.add(r.getString(1));busyTeachers.add(r.getInt(2));},input.end(),input.start());
        var rooms=resources.rooms().stream().filter(r->r.enabled() && !occupiedRooms.contains(r.name())
                && (input.rooms().isEmpty() || input.rooms().contains(r.name())))
                .sorted(Comparator.comparingInt(TeachingPlan.Room::capacity).reversed().thenComparing(TeachingPlan.Room::name))
                .toList();
        List<Academics.Choice> teachers=data.choices("""
                select t.tid,t.tname from teacher t left join exam_hall h on h.proctor=t.tid
                left join exam_session e on h.exam_id=e.exam_id and e.active=1 and e.term_id=?
                where t.is_del=0 and t.tchstate=0 group by t.tid,t.tname order by count(e.exam_id),t.tid
                """,input.term()).stream().filter(t->!busyTeachers.contains(t.id())
                && (input.proctors().isEmpty() || input.proctors().contains(t.id()))).toList();
        List<Hall> result=new ArrayList<>();
        int index=0;
        for (var room:rooms) {
            if (index==candidates.size()) break;
            require(result.size()<teachers.size(),"可用监考教师不足或监考时间冲突");
            int end=Math.min(index+room.capacity(),candidates.size());
            var teacher=teachers.get(result.size());
            result.add(new Hall(room.name(),teacher.id(),teacher.name(),List.copyOf(candidates.subList(index,end))));
            index=end;
        }
        require(index==candidates.size(),"考场座位不足或考场时间冲突，仍缺 "+(candidates.size()-index)+" 个座位");
        return new Layout(result,candidates.size());
    }

    public record Publish(Arrange request,Layout expected) {}

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public int publish(Publish input,String actor) {
        var q=input.request();
        require(q!=null && terms.forChange().id()==q.term(),"学期已切换，请刷新");
        var layout=preview(q);
        require(layout.equals(input.expected()),"考生或考场安排已改变，请重新预览");
        int id=data.create("insert into exam_session(term_id,tcid,exam_kind,begins_at,ends_at,created_by) values(?,?,?,?,?,?)",
                q.term(),q.section(),q.kind(),q.start(),q.end(),actor);
        for (var hall:layout.halls()) {
            db.update("insert into exam_hall(exam_id,room,proctor) values(?,?,?)",id,hall.room(),hall.tid());
            int number=0;
            for (var person:hall.students()) {
                db.update("insert into exam_seat(exam_id,sid,scid,room,seat_no) values(?,?,?,?,?)",
                        id,person.sid(),person.scid(),hall.room(),++number);
                activity.notifyStudent(person.sid(),"考试安排已发布，请查看准考证","/home/exam-desk");
            }
        }
        return id;
    }

    @Transactional
    public void cancel(int id) {
        int term=terms.forChange().id();
        require(db.queryForObject("""
                select count(*) from exam_seat where exam_id=? and (publication<>'EMPTY' or attendance<>'ASSIGNED')
                """,Integer.class,id)==0,"已有成绩或异动，不能取消考试");
        require(db.update("update exam_session set active=null where exam_id=? and active=1 and term_id=? and begins_at>?",
                id,term,now())==1,"仅可取消未开始的考试");
        db.queryForList("select sid from exam_seat where exam_id=?",Integer.class,id)
                .forEach(sid->activity.notifyStudent(sid,"考试安排已取消，请查看最新通知","/home/exam-desk"));
    }

    public List<Map<String,Object>> tickets(String login) {
        return db.queryForList("""
                select e.exam_id as exam,e.exam_kind as kind,e.begins_at as starts,e.ends_at as ends,
                    s.stuid,s.sname,c.cname,h.room,x.seat_no as seat,x.attendance,a.name as term,
                    case when x.publication='PUBLISHED' then x.score end as score
                from exam_session e join exam_seat x on e.exam_id=x.exam_id
                join exam_hall h on x.exam_id=h.exam_id and x.room=h.room
                join student s on s.sid=x.sid join tch_course tc on tc.tcid=e.tcid join course c on tc.cid=c.cid
                join academic_term a on a.term_id=e.term_id
                where e.active=1 and x.sid=? order by e.begins_at desc,e.exam_id
                """,data.student(login));
    }

    public Map<String,Object> teaching(String login) {
        int tid=data.teacher(login);
        var duties=db.queryForList("""
                select e.exam_id as exam,e.exam_kind as kind,e.begins_at as starts,e.ends_at as ends,c.cname,h.room,
                    (select count(*) from exam_seat x where x.exam_id=e.exam_id and x.room=h.room
                     and x.attendance='ASSIGNED') as quantity
                from exam_session e join exam_hall h on h.exam_id=e.exam_id join tch_course tc on tc.tcid=e.tcid
                join course c on c.cid=tc.cid where h.proctor=? and e.active=1 order by e.begins_at desc
                """,tid);
        var roster=db.queryForList("""
                select e.exam_id as exam,e.exam_kind as kind,c.cname,s.sname,s.stuid,s.sid,x.score,x.publication,x.revision,
                       x.feedback,e.ends_at as ends from exam_session e join exam_seat x on e.exam_id=x.exam_id
                join student s on x.sid=s.sid join tch_course tc on tc.tcid=e.tcid join course c on c.cid=tc.cid
                where e.active=1 and tc.tid=? and e.exam_kind in ('MAKEUP','DEFERRED')
                  and x.attendance='ASSIGNED' order by e.begins_at desc,x.sid
                """,tid);
        return Map.of("duties",duties,"roster",roster);
    }

    @Transactional
    public void submit(String actor,Score input) {
        int tid=data.teacher(actor);
        var current=terms.forWork();
        require(current.grading(),"成绩录入尚未开放");
        int term=current.id();
        var score=Academics.amount(input.score(),100,"补缓考成绩");
        require(db.queryForObject("""
                select count(*) from exam_session e join tch_course t on t.tcid=e.tcid join academic_term a on a.term_id=e.term_id
                where e.exam_id=? and e.active=1 and e.exam_kind in ('MAKEUP','DEFERRED') and t.tid=?
                 and e.ends_at<=? and e.term_id=? and a.grading_open=1
                """,Integer.class,input.exam(),tid,now(),term)==1,"请核对授课关系、学期、成绩开关与考试结束时间");
        require(db.update("""
                update exam_seat set score=?,publication='SUBMITTED',revision=revision+1,feedback=null
                where exam_id=? and sid=? and revision=? and publication in ('EMPTY','RETURNED') and attendance='ASSIGNED'
                """,score,input.exam(),input.sid(),input.revision())==1,"成绩已提交或版本有变化");
        record(input.exam(),input.sid(),actor,"提交",null);
        activity.notifyRole("管理员","补缓考成绩待复核","/home/exam-office");
    }

    @Transactional
    public void review(String actor,Review input) {
        terms.forWork();
        String reason=input.approve()?null:Academics.text(input.note(),300,"退回原因");
        require(db.update("""
                update exam_seat set publication=?,feedback=?,revision=revision+1
                where exam_id=? and sid=? and revision=? and publication='SUBMITTED'
                """,input.approve()?"PUBLISHED":"RETURNED",reason,input.exam(),input.sid(),input.revision())==1,
                "该成绩已被其他人处理");
        record(input.exam(),input.sid(),actor,input.approve()?"通过":"退回",reason);
        if (input.approve()) activity.notifyStudent(input.sid(),"补缓考成绩已发布","/home/exam-desk");
    }

    private void record(int exam,int sid,String actor,String action,String note) {
        db.update("""
                insert into exam_change(exam_id,sid,actor,action_name,score,reason)
                select exam_id,sid,?,?,score,? from exam_seat where exam_id=? and sid=?
                """,actor,action,note,exam,sid);
    }

    @Transactional
    public void defer(int sid,int exam,String actor) {
        terms.forChange();
        require(db.update("""
                update exam_seat set attendance='DEFERRED',revision=revision+1
                where sid=? and exam_id=? and attendance='ASSIGNED' and exists (
                  select 1 from exam_session e where e.exam_id=? and e.active=1
                  and e.exam_kind in ('REGULAR','RETAKE') and e.begins_at>?)
                """,sid,exam,exam,now())==1,"只能为本人尚未开始的正常考试或重修考试办理缓考");
        record(exam,sid,actor,"批准缓考",null);
    }
}
