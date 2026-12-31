package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import com.nsapi.niceschoolapi.service.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class AcademicAffairs {
    public record Application(String type,int target,String reason) {}
    public record Decision(int id,int revision,boolean approve,String note) {}
    public record Cancel(int id,int revision) {}
    public record Grant(int department,int teacher,String responsibility,boolean enabled) {}
    private record Student(int sid,int classId,int did,int status,String login) {}
    private record File(int id,int sid,int term,String type,int target,int original,int source,int destination,
                        String step,String reason,String state,int revision) {}
    private record Target(String label,int department) {}
    private final FlowTemplates templates;
    private static final String SCOPE="""
            ((a.step_name='INSTRUCTOR' and exists(select 1 from tch_course tc
               where tc.cid=a.target_id and tc.term_id=a.term_id and tc.tid=:teacher and tc.is_del=0))
             or (a.step_name in ('FACULTY','RECEIVING','ADVISER') and exists(
                select 1 from academic_reviewer r where r.tid=:teacher
                and r.did=case when a.step_name='RECEIVING' then a.to_department else a.from_department end
                and r.responsibility=case when a.step_name='RECEIVING' then 'FACULTY' else a.step_name end)))
            """;
    private final JdbcTemplate db;
    private final NamedParameterJdbcTemplate named;
    private final TermService terms;
    private final Academics data;
    private final StudentService students;
    private final StudentStatusService status;
    private final CurriculumService plans;
    private final CreditLedger credits;
    private final ExamOffice exams;
    private final ActivityService activity;

    public AcademicAffairs(JdbcTemplate db,NamedParameterJdbcTemplate named,TermService terms,Academics data,
                           StudentService students,StudentStatusService status,CurriculumService plans,
                           CreditLedger credits,ExamOffice exams,ActivityService activity,FlowTemplates templates) {
        this.templates=templates;
        this.db=db; this.named=named; this.terms=terms; this.data=data; this.students=students;
        this.status=status; this.plans=plans; this.credits=credits; this.exams=exams; this.activity=activity;
    }

    private Student student(int sid) {
        var rows=db.query("""
            select s.sid,s.classid,m.did,s.stustate,s.stuid from student s join classinfo c on s.classid=c.classid
            join grade g on g.gid=c.gid join major m on g.mid=m.mid where s.sid=? and s.is_del=0
            """,(r,i)->new Student(r.getInt(1),r.getInt(2),r.getInt(3),r.getInt(4),r.getString(5)),sid);
        require(rows.size()==1,"学生或学籍不可用");
        return rows.get(0);
    }

    private File lock(int id,int revision) {
        var list=db.query("""
                select case_id,sid,term_id,case_type,target_id,original_class,from_department,to_department,
                       step_name,reason,state,revision from academic_case where case_id=? for update
                """,(r,i)->new File(r.getInt(1),r.getInt(2),r.getInt(3),r.getString(4),r.getInt(5),r.getInt(6),
                r.getInt(7),r.getInt(8),r.getString(9),r.getString(10),r.getString(11),r.getInt(12)),id);
        require(list.size()==1 && list.get(0).state().equals("PENDING") && list.get(0).revision()==revision,
                "申请已处理或版本发生变化，请刷新");
        return list.get(0);
    }

    private Target validate(Student student,String type,int target,int term) {
        require(student.status()==("RESUME".equals(type)?1:0),"当前学籍状态不支持该申请");
        if ("SUSPEND".equals(type) || "RESUME".equals(type)) {
            require(target==0,"该事项不需要指定对象");
            return new Target("SUSPEND".equals(type)?"保留学籍":"恢复在读",student.did());
        }
        if ("TRANSFER".equals(type)) {
            var groups=db.query("""
                select concat(m.mname,' · ',g.gname,' · ',c.classname),m.did from classinfo c join grade g on g.gid=c.gid
                join major m on m.mid=g.mid where c.classid=? and c.is_del=0 and g.is_del=0 and m.is_del=0
                """,(r,i)->new Target(r.getString(1),r.getInt(2)),target);
            require(groups.size()==1 && target!=student.classId(),"请指定不同的目标班级");
            return groups.get(0);
        }
        if ("WAIVER".equals(type)) {
            var names=db.queryForList("""
                select c.cname from course c where c.cid=? and c.is_del=0 and exists(
                  select 1 from tch_course t where t.cid=c.cid and t.term_id=? and t.is_del=0)
                """,String.class,target,term);
            require(names.size()==1,"当前学期须有教师承担此课程");
            require(!credits.completed(student.sid()).contains(target),"该课程已通过或已认定");
            require(db.queryForObject("select count(*) from stu_course where sid=? and cid=? and term_id=? and is_del=0",
                    Integer.class,student.sid(),target,term)==0,"该课程已在修，请先处理本学期选课");
            return new Target(names.get(0),student.did());
        }
        require("DEFER".equals(type),"申请类型无效");
        var names=db.queryForList("""
            select c.cname from exam_seat x join exam_session e on x.exam_id=e.exam_id
            join tch_course t on t.tcid=e.tcid join course c on c.cid=t.cid
            where e.exam_id=? and x.sid=? and e.term_id=? and e.active=1 and x.attendance='ASSIGNED'
            and e.exam_kind in ('REGULAR','RETAKE') and e.begins_at>?
            and not exists(select 1 from stu_exam z where z.scid=x.scid and z.is_del=0)
            """,String.class,target,student.sid(),term,java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")));
        require(names.size()==1,"考试无效、已经开始或已有成绩");
        return new Target(names.get(0)+" · 考试 #"+target,student.did());
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public int submit(String login,Application input) {
        require(input.type()!=null && FlowTemplates.CLASSIC.contains(input.type()),"请选择事项类型");
        int term=terms.forWork().id();
        Student person=student(data.id("select sid from student where stuid=? and is_del=0 for update",login,"学籍不可用"));
        var target=validate(person,input.type(),input.target(),term);
        require(db.queryForObject("""
                select count(*) from academic_case where sid=? and case_type=? and target_id=? and live=1
                """,Integer.class,person.sid(),input.type(),input.target())==0,"已有相同申请正在处理中");
        var path=templates.current(input.type()).steps().stream().map(FlowTemplates.Stage::role).toList();
        int id=data.create("""
            insert into academic_case(sid,term_id,case_type,target_id,target_name,original_class,from_department,to_department,reason,step_name,path_snapshot)
            values(?,?,?,?,?,?,?,?,?,?,?)
            """,person.sid(),term,input.type(),input.target(),target.label(),person.classId(),person.did(),target.department(),
                Academics.text(input.reason(),500,"申请理由"),path.get(0),String.join(",",path));
        event(id,login,"APPLICANT","SUBMITTED","");
        notifyReviewers(id);
        return id;
    }

    @Transactional
    public void cancel(String login,Cancel request) {
        File file=lock(request.id(),request.revision());
        require(file.sid()==data.student(login),"只能撤回本人申请");
        finish(file,"CANCELLED",file.step());
        event(file.id(),login,file.step(),"CANCELLED","本人撤回");
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void decide(String actor,boolean registrar,Decision request) {
        int term=terms.forChange().id();
        File file=lock(request.id(),request.revision());
        require(registrar=="REGISTRAR".equals(file.step()),"当前节点与所选审批身份不符");
        if (!registrar) {
            int teacher=data.teacher(actor);
            require(named.queryForObject("select count(*) from academic_case a where a.case_id=:id and "+SCOPE,
                    Map.of("id",file.id(),"teacher",teacher),Integer.class)==1,"没有此项审批权限");
        }
        data.id("select sid from student where sid=? for update",file.sid(),"学生不存在");
        Student student=student(file.sid());
        require(!actor.equals(student.login()),"不能审核自己的申请");
        String note=Academics.text(request.note(),500,"处理意见");
        String state="REJECTED",next=file.step();
        if (request.approve()) {
            require(student.classId()==file.original() && student.did()==file.source(),"学生组织归属已变化，请退回重提");
            require(term==file.term(),"申请已跨学期，请退回后重新提交");
            Target now=validate(student,file.type(),file.target(),term);
            require(now.department()==file.destination(),"接收学院已变更，请退回重提");
            String route=db.queryForObject("select path_snapshot from academic_case where case_id=?",String.class,file.id());
            List<String> path=route==null?FlowTemplates.original(file.type()):List.of(route.split(","));
            int pos=path.indexOf(file.step());
            require(pos>=0,"申请流程无效");
            if (pos+1==path.size()) {
                apply(file,actor);
                state="APPROVED";
            } else {
                state="PENDING";
                next=path.get(pos+1);
            }
        }
        finish(file,state,next);
        event(file.id(),actor,file.step(),request.approve()?"APPROVED":"REJECTED",note);
        if (state.equals("PENDING")) notifyReviewers(file.id());
        String outcome=switch (state) {case "APPROVED" -> "审批通过"; case "REJECTED" -> "已退回"; default -> "已转下一环节";};
        activity.notifyStudent(file.sid(),"申请 #"+file.id()+" "+outcome,"/home/requests");
    }

    private void apply(File file,String actor) {
        if (file.type().equals("DEFER")) { exams.defer(file.sid(),file.target(),actor); return; }
        if (file.type().equals("WAIVER")) {
            require(db.update("""
                    insert into credit_recognition(sid,cid,credits,reason,reviewer)
                    select ?,cid,ccredit,?,? from course where cid=? and is_del=0
                    """,file.sid(),file.reason(),actor,file.target())==1,"课程已变更");
            return;
        }
        var row=students.selStudentId(file.sid()).get(0);
        if (file.type().equals("TRANSFER")) row.setClassid(file.target());
        else row.setStustate(file.type().equals("SUSPEND")?1:0);
        String result=status.update(row);
        if (!"修改成功！".equals(result)) throw new WorkflowException(result);
        if (file.type().equals("TRANSFER")) {
            var current=plans.assigned(file.sid());
            List<Integer> target=db.queryForList("""
                    select p.plan_id from curriculum p join classinfo c on c.gid=p.gid
                    where c.classid=? and p.state='PUBLISHED'
                    """,Integer.class,file.target());
            if (current!=null && current.gid()!=data.id("select gid from classinfo where classid=?",file.target(),"目标无效"))
                require(target.size()==1,"请先为接收专业年级发布培养方案");
            if (target.size()==1 && (current==null || current.id()!=target.get(0)))
                plans.assign(file.sid(),target.get(0),actor,"转专业申请 #"+file.id());
        }
    }

    private void event(int id,String actor,String step,String result,String note) {
        db.update("insert into academic_case_event(case_id,actor,step_name,decision,note) values(?,?,?,?,?)",
                id,actor,step,result,note);
    }

    private void finish(File file,String state,String next) {
        require(db.update("""
                update academic_case set step_name=?,state=?,revision=revision+1,live=?
                where case_id=? and revision=? and live=1
                """,next,state,"PENDING".equals(state)?1:null,file.id(),file.revision())==1,"请重新加载审批记录");
    }

    private void notifyReviewers(int id) {
        String step=db.queryForObject("select step_name from academic_case where case_id=?",String.class,id);
        if ("REGISTRAR".equals(step)) activity.notifyRole("管理员","待终审的学籍或教学申请 #"+id,"/home/requests");
        else {
            for (String login:db.queryForList("""
                    select distinct t.tchid from teacher t join academic_case a on a.case_id=?
                    where t.is_del=0 and t.tchstate=0 and
                    """+SCOPE.replace(":teacher","t.tid"),String.class,id))
                activity.notifyLogin(login,"待处理的教学申请 #"+id,"/home/requests");
        }
    }

    @Transactional
    public void grant(Grant grant) {
        require("FACULTY".equals(grant.responsibility()) || "ADVISER".equals(grant.responsibility()),"请选择审核职责");
        data.id("select did from department where did=? and is_del=0 for update",grant.department(),"学院无效");
        if (grant.enabled()) {
            data.id("select tid from teacher where tid=? and is_del=0 and tchstate=0",grant.teacher(),"教师不可用");
            require(db.update("insert ignore into academic_reviewer(did,tid,responsibility) values(?,?,?)",
                    grant.department(),grant.teacher(),grant.responsibility())==1,"该授权已经存在");
        } else db.update("delete from academic_reviewer where did=? and tid=? and responsibility=?",
                grant.department(),grant.teacher(),grant.responsibility());
    }

    public Map<String,Object> board(String mode,String login,int page) {
        Map<String,Object> result=new LinkedHashMap<>();
        String where;
        Map<String,Object> args=new HashMap<>();
        args.put("login",login);
        String actionable;
        switch (mode) {
            case "student" -> {
                int sid=data.student(login);
                args.put("student",sid);
                where="a.sid=:student";
                actionable="a.live=1";
                result.put("groups",data.choices("""
                        select c.classid,concat(d.dname,' · ',m.mname,' · ',g.gname,' · ',c.classname)
                        from classinfo c join grade g on c.gid=g.gid join major m on g.mid=m.mid
                        join department d on m.did=d.did where c.is_del=0 and g.is_del=0 and m.is_del=0
                        order by m.mname,g.gname,c.classname
                        """));
                result.put("courses",data.courses());
                result.put("exams",exams.tickets(login));
                result.put("studentStatus",student(sid).status());
                var configured=new HashMap<String,List<String>>();
                for (String kind:FlowTemplates.CLASSIC) configured.put(kind,
                        templates.current(kind).steps().stream().map(FlowTemplates.Stage::role).toList());
                result.put("paths",configured);
            }
            case "teacher" -> {
                args.put("teacher",data.teacher(login));
                actionable="a.live=1 and "+SCOPE;
                where="(("+actionable+") or exists(select 1 from academic_case_event h where h.case_id=a.case_id and h.actor=:login))";
            }
            case "registrar" -> {
                where="1=1";
                actionable="a.live=1 and a.step_name='REGISTRAR'";
                result.put("departments",data.choices("select did,dname from department where is_del=0 order by did"));
                result.put("teachers",data.choices("select tid,concat(tname,' · ',tchid) from teacher where is_del=0 and tchstate=0"));
                result.put("grants",db.queryForList("""
                     select r.did,r.tid,d.dname,t.tname,r.responsibility from academic_reviewer r
                     join department d on r.did=d.did join teacher t on r.tid=t.tid order by r.did,r.responsibility
                     """));
            }
            default -> throw new WorkflowException("未知身份");
        }
        result.put("count",named.queryForObject("select count(*) from academic_case a where "+where,args,Long.class));
        args.put("offset",Math.max(0L,page-1L)*20);
        var rows=named.queryForList("""
            select a.case_id as id,a.case_type as kind,a.target_name as subject,a.reason,a.step_name as step,
                   a.state,a.revision,a.path_snapshot as pathSnapshot,a.submitted_at as submitted,s.stuid,s.sname,d.dname,
                   case when
            """+actionable+"""
             then 1 else 0 end as actionable
             from academic_case a join student s on a.sid=s.sid join department d on d.did=a.from_department where
            """+where+" order by actionable desc,a.case_id desc limit 20 offset :offset",args);
        result.put("rows",rows);
        result.put("events",rows.isEmpty()?List.of():named.queryForList("""
                select case_id as caseId,step_name as step,decision,note,recorded_at as moment,actor
                from academic_case_event where case_id in (:ids) order by event_id
                """,Map.of("ids",rows.stream().map(r->r.get("id")).toList())));
        return result;
    }
}
