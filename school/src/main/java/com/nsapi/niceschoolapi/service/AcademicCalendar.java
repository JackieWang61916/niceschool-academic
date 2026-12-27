package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class AcademicCalendar {
    private final JdbcTemplate db;
    private final TermService terms;
    private final ActivityService activity;

    public AcademicCalendar(JdbcTemplate db, TermService terms, ActivityService activity) {
        this.db = db;
        this.terms = terms;
        this.activity = activity;
    }

    public record Change(Integer id, int revision, String name, LocalDate start, LocalDate end,
                         boolean enrollment, boolean grading, boolean survey) {}
    public record Switch(int currentId, int currentRevision, int id, int revision) {}
    public record Choice(int id,String name,boolean current) {}

    public List<Choice> options() {
        return db.query("select term_id,name,is_current from academic_term order by is_current desc,starts_on desc,term_id desc",
                (r,i) -> new Choice(r.getInt(1),r.getString(2),r.getBoolean(3)));
    }

    public List<Map<String,Object>> list() {
        return db.queryForList("""
            select a.term_id as id,a.name,a.starts_on as startDate,a.ends_on as endDate,a.is_current as isCurrent,
                a.enrollment_open as enrollment,a.grading_open as grading,a.survey_open as survey,a.revision,
                (select count(*) from tch_course tc where tc.term_id=a.term_id and tc.is_del=0) sections,
                (select count(*) from stu_course sc where sc.term_id=a.term_id and sc.is_del=0) enrollments,
                (select count(*) from stu_exam e join stu_course sc on e.scid=sc.scid
                   where sc.term_id=a.term_id and e.is_del=0 and e.publication='SUBMITTED') pending,
                (select count(*) from grade_draft d where d.term_id=a.term_id
                   and (d.normal_text<>'' or d.exam_text<>'')) drafts
            from academic_term a order by a.is_current desc,a.starts_on desc,a.term_id desc
            """);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void save(Change change) {
        var current = terms.forChange();
        String name = change.name()==null ? "" : change.name().strip();
        require(!name.isEmpty() && name.length()<=70,"请输入 1 至 70 字的学期名称");
        boolean legacy = Integer.valueOf(1).equals(change.id()) && change.start()==null && change.end()==null;
        require(legacy || change.start()!=null && change.end()!=null && !change.end().isBefore(change.start()),
                "请填写完整日期，结束日期不能早于开始日期");
        int id = change.id() == null ? 0 : change.id();
        require(db.queryForObject("select count(*) from academic_term where name=? and term_id<>?",
                Integer.class,name,id)==0,"学期名称已存在");
        if (change.id()==null) {
            db.update("""
                insert into academic_term(name,starts_on,ends_on,enrollment_open,grading_open,survey_open)
                values(?,?,?,?,?,?)
                """,name,change.start(),change.end(),change.enrollment(),change.grading(),change.survey());
        } else {
            require(db.update("""
                update academic_term set name=?,starts_on=?,ends_on=?,enrollment_open=?,grading_open=?,survey_open=?,revision=revision+1
                where term_id=? and revision=?
                """,name,change.start(),change.end(),change.enrollment(),change.grading(),change.survey(),id,change.revision())==1,
                "学期设置已变化，请刷新后重试");
            if (id==current.id()) announce(name + " 的校历或业务开放时间已更新，请查看工作台");
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void activate(Switch change) {
        int current = terms.forChange().id();
        require(current == change.currentId() && current != change.id(), "当前学期已变化，请先刷新");
        List<String> names = db.queryForList("select name from academic_term where term_id=? and revision=? for update",
                String.class,change.id(),change.revision());
        require(names.size()==1,"目标学期已变化，请刷新后重试");
        require(db.update("""
                update academic_term set is_current=null,revision=revision+1 where term_id=? and revision=?
                """,current,change.currentRevision())==1,"当前学期设置已变化，请刷新后重试");
        require(db.update("update academic_term set is_current=1,revision=revision+1 where term_id=?",change.id())==1,
                "切换失败，请刷新后重试");
        db.update("""
                update course c set cselcount=(select count(*) from stu_course sc
                    where sc.cid=c.cid and sc.term_id=? and sc.is_del=0)
                """,change.id());
        announce("已切换到" + names.get(0) + "，请核对选课、授课和教评安排");
    }
    private void announce(String message) {
        for (String role : List.of(SchoolRoles.STUDENT,SchoolRoles.TEACHER,SchoolRoles.ADMIN))
            activity.notifyRole(role,message,"/home");
    }
}
