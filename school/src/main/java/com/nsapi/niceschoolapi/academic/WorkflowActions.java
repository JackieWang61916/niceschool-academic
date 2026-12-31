package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.service.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;
import static com.nsapi.niceschoolapi.academic.FlowTemplates.*;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Component
public class WorkflowActions {
    public record Form(int term,String kind,int target,String reason,BigDecimal extra,
                       LessonChanges.Time from,LessonChanges.Time to) {}
    public record Subject(Integer student,Integer teacher,Integer department,int classId,String name,
                          int version,boolean cross,boolean high) {}
    public record Correction(String normal,String exam,int weight) {}
    private final JdbcTemplate db;
    private final Academics people;
    private final GradePublication grades;
    private final DegreeService degrees;
    private final LessonChanges lessons;
    private final SectionService sections;
    public WorkflowActions(JdbcTemplate db,Academics people,GradePublication grades,DegreeService degrees,
                           LessonChanges lessons,SectionService sections) {
        this.db=db; this.people=people; this.grades=grades; this.degrees=degrees; this.lessons=lessons; this.sections=sections;
    }

    public Map<String,Object> options(String login,boolean teacher) {
        if (teacher) {
            int tid=people.teacher(login);
            return Map.of("lessons",db.queryForList("""
                    select distinct a.tcid id,concat(c.cname,' #',a.tcid) name,a.wid dayNo,a.schid period,
                        a.room,a.first_week firstWeek,a.last_week lastWeek,a.parity from academic_slot a
                    join course c on a.cid=c.cid join academic_term t on a.term_id=t.term_id and t.is_current=1
                    where a.tid=? and a.is_del=0 and a.task_id is not null order by a.tcid,a.wid,a.schid
                    """,tid),"rooms",db.queryForList("select name from teaching_room where enabled=1 order by name",String.class));
        }
        int sid=people.student(login);
        return Map.of("grades",db.queryForList("""
                select e.seid id,concat(c.cname,' · ',t.name,' · ',e.sumexam,' 分') name
                from stu_exam e join stu_course s on s.scid=e.scid and s.sid=e.sid
                join course c on c.cid=s.cid join academic_term t on t.term_id=s.term_id
                where e.sid=? and s.is_del=0 and e.is_del=0 and e.publication='PUBLISHED' order by e.seid desc
                """,sid),"sections",db.queryForList("""
                select tc.tcid id,concat(c.cname,' · ',t.tname,' #',tc.tcid) name
                from tch_course tc join course c on c.cid=tc.cid join teacher t on t.tid=tc.tid
                join academic_term a on tc.term_id=a.term_id and a.is_current=1
                where tc.is_del=0 and c.is_del=0 and c.cstate=0 and t.is_del=0 and t.tchstate=0 order by c.cname
                """),"reviews",db.queryForList("""
                select review_id id,concat('预审 #',review_id,' · ',earned,' 学分') name from degree_review
                where sid=? and state in ('INCOMPLETE','RETURNED') and review_id=(select max(review_id) from degree_review where sid=?)
                """,sid,sid));
    }

    public Subject validate(String login,Form f) {
        require(supported(f.kind) && !CLASSIC.contains(f.kind),"请从对应入口提交申请");
        Academics.text(f.reason,500,"申请原因");
        if (TEACHING.contains(f.kind)) {
            int tid=people.id("select tid from teacher where tchid=? and is_del=0 and tchstate=0",login,"授课身份已失效");
            Integer did=null;
            int version=0;
            if (f.kind.equals("ROOM")) require(f.target==0,"借用申请无需指定课程");
            else {
                var ids=db.queryForList("""
                        select c.did,q.revision from tch_course t join course c on c.cid=t.cid
                        join teaching_task q on q.task_id=t.task_id where t.tid=? and t.tcid=? and t.term_id=? and t.is_del=0
                        """,tid,f.target,f.term);
                require(ids.size()==1,"请核对授课关系");
                did=((Number)ids.get(0).get("did")).intValue();
                version=((Number)ids.get(0).get("revision")).intValue();
            }
            return new Subject(null,tid,did,0,lessons.validate(f.term,tid,f.kind,f.target,f.from,f.to),version,false,false);
        }
        var student=db.queryForList("""
                select s.sid,s.classid,m.did from student s join classinfo b on b.classid=s.classid
                join grade g on g.gid=b.gid join major m on m.mid=g.mid
                where s.stuid=? and s.is_del=0 and s.stustate=0
                """,login);
        require(student.size()==1,"在读学生才能提交");
        int sid=((Number)student.get(0).get("sid")).intValue();
        int did=((Number)student.get(0).get("did")).intValue();
        int group=((Number)student.get(0).get("classid")).intValue();
        if (f.kind.equals("GRADE")) {
            var rows=db.query("""
                    select tc.tid,c.cname,e.grade_version,e.sumexam from stu_exam e
                    join stu_course s on s.scid=e.scid and s.sid=e.sid join course c on c.cid=s.cid
                    join tch_course tc on tc.tcid=s.tcid and tc.is_del=0
                    where e.sid=? and e.seid=? and e.publication='PUBLISHED' and e.is_del=0 and s.is_del=0
                      and not exists(select 1 from grade_correction p where p.seid=e.seid)
                    """,(r,i)->new Subject(sid,r.getInt(1),did,group,r.getString(2)+" · "+r.getBigDecimal(4)+" 分",
                    r.getInt(3),false,false),sid,f.target);
            require(rows.size()==1,"成绩不可复查或已有更正申请");
            return rows.get(0);
        }
        if (PERMITS.contains(f.kind)) {
            var rows=db.query("""
                    select tc.tid,c.cname,c.edition,c.did,c.ccredit from tch_course tc join course c on c.cid=tc.cid
                    where tc.tcid=? and tc.term_id=? and tc.is_del=0 and c.is_del=0 and c.cstate=0
                    """,(r,i)->new Subject(sid,r.getInt(1),did,group,r.getString(2)+" #"+f.target,
                    r.getInt(3),r.getInt(4)!=did,r.getBigDecimal(5).compareTo(BigDecimal.valueOf(3))>=0),f.target,f.term);
            require(rows.size()==1 && !sections.rosterFrozen(f.target),"教学班已撤销、停开或锁定考务名单");
            if (f.kind.equals("EXTRA"))
                require(Academics.amount(f.extra,12,"追加学分").signum()>0,"追加学分须大于零");
            require(db.queryForObject("select count(*) from study_permit where sid=? and term_id=? and tcid=? and kind=?",
                    Integer.class,sid,f.term,f.target,f.kind)==0,"已有此项授权");
            return rows.get(0);
        }
        if (f.kind.equals("RECONSIDER")) {
            require(db.queryForObject("""
                    select count(*) from degree_review where sid=? and review_id=? and state in ('INCOMPLETE','RETURNED')
                    and review_id=(select max(review_id) from degree_review where sid=?)
                    """,Integer.class,sid,f.target,sid)==1,"只能复议最近一次未通过的预审");
            return new Subject(sid,null,did,group,"毕业预审 #"+f.target,0,false,false);
        }
        require(f.kind.equals("DELAY") && f.target==0 && db.queryForObject(
                "select count(*) from graduation_delay where sid=? and term_id=?",Integer.class,sid,f.term)==0,"已办理本学期延期");
        return new Subject(sid,null,did,group,"本学期暂缓毕业归档",0,false,false);
    }

    public void apply(int id,Form f,Subject subject,String registrar,Correction correction) {
        if (TEACHING.contains(f.kind)) lessons.apply(id,f.term,subject.teacher,f.kind,f.target,f.from,f.to);
        else if (PERMITS.contains(f.kind)) db.update("insert into study_permit values(?,?,?,?,?,?)",
                subject.student,f.term,f.target,f.kind,f.kind.equals("EXTRA")?f.extra:BigDecimal.ZERO,id);
        else if ("DELAY".equals(f.kind)) db.update("insert into graduation_delay values(?,?,?)",subject.student,f.term,id);
        else if ("RECONSIDER".equals(f.kind)) degrees.preflight(new DegreeService.Batch(List.of(subject.student)),registrar);
        else if ("GRADE".equals(f.kind) && correction!=null) {
            String login=db.queryForObject("select tchid from teacher where tid=?",String.class,subject.teacher);
            var period=db.queryForObject("select stime from stu_exam where seid=?",Integer.class,f.target);
            grades.revise(login,new GradePublication.Revision(f.target,subject.version,period,
                    correction.normal,correction.exam,correction.weight,f.reason));
            grades.review(registrar,new GradePublication.Decision(
                    List.of(new GradePublication.Target(f.target,subject.version+1)),true,"成绩复查 #"+id));
        }
    }
}
