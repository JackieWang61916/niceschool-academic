package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.entity.StudentDB;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
public class StudentStatusService {
    private final JdbcTemplate db;
    private final StudentService students;
    private final TermService terms;
    private final SectionService sections;
    public StudentStatusService(JdbcTemplate db, StudentService students, TermService terms, SectionService sections) {
        this.db = db;
        this.students = students;
        this.terms = terms;
        this.sections = sections;
    }

    @Transactional
    public String update(StudentDB update) {
        if (update.getStustate() == null || (update.getStustate()!=0 && update.getStustate()!=1)) {
            return "离校请通过办理退学流程处理，不能直接修改学籍。";
        }
        var term = terms.forWork();
        var old = db.queryForList("select classid from student where sid=? and stustate in (0,1) and is_del=0 for update",
                Integer.class, update.getSid());
        if (old.size()!=1 || update.getClassid()==null) return "学生状态已变化，请重新核对。";
        Integer previous = old.get(0);
        if (!Objects.equals(previous, update.getClassid())) {
            var groups = db.queryForList("""
                select c.classid,c.gid,m.mid,m.did from classinfo c join grade g on g.gid=c.gid
                join major m on m.mid=g.mid join department d on d.did=m.did
                where c.classid in (?,?) and c.is_del=0 and g.is_del=0 and m.is_del=0 and d.is_del=0
                order by c.classid for update
                """, previous, update.getClassid());
            if (groups.size()!=2) return "所选班级不可用。";
            if (db.queryForObject("""
                    select exists(select 1 from stu_course sc join tch_course tc on tc.tcid=sc.tcid
                    where sc.sid=? and sc.term_id=? and sc.is_del=0 and tc.open_to_all=0 and not exists
                    (select 1 from tch_class cl where cl.tcid=tc.tcid and cl.classid=? and cl.is_del=0))
                    """,Boolean.class, update.getSid(), term.id(), update.getClassid())) {
                return "当前教学班不接收目标班级，请先处理本学期选课关系。";
            }
            for (var group : groups) {
                int delta = Objects.equals(previous, group.get("classid")) ? -1 : 1;
                db.update("update classinfo set ccount=greatest(0,cast(ccount as decimal(20,0))+?) where classid=?",delta,group.get("classid"));
                if (!Objects.equals(groups.get(0).get("gid"),groups.get(1).get("gid")))
                    db.update("update grade set gcount=greatest(0,cast(gcount as decimal(20,0))+?) where gid=?",delta,group.get("gid"));
                if (!Objects.equals(groups.get(0).get("mid"),groups.get(1).get("mid")))
                    db.update("update major set mcount=greatest(0,cast(mcount as decimal(20,0))+?) where mid=?",delta,group.get("mid"));
                if (!Objects.equals(groups.get(0).get("did"),groups.get(1).get("did")))
                    db.update("update department set dcount=greatest(0,cast(dcount as decimal(20,0))+?) where did=?",delta,group.get("did"));
            }
        }
        if (students.updateStudent(update) != 1) throw new IllegalStateException("学生状态已变化");
        if (update.getStustate()==0) sections.linkPending(term.id(), update.getSid(), null);
        return "修改成功！";
    }
}
