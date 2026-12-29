package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.entity.StuExamVO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class GradePublication {
    private final JdbcTemplate db;
    private final GradeJournal journal;
    private final StudentExamService exams;
    private final TermService terms;
    private final ActivityService activity;
    public GradePublication(JdbcTemplate db, GradeJournal journal, StudentExamService exams, TermService terms,
                            ActivityService activity) {
        this.db = db;
        this.journal = journal;
        this.exams = exams;
        this.terms = terms;
        this.activity = activity;
    }
    public record Revision(int seid, int version, int stime, String normal, String exam, Integer weight, String reason) {}
    public record Target(int seid, int version) {}
    public record Decision(List<Target> rows, boolean approve, String reason) {}
    private record Grade(int sid,int scid,int version,String state,int term,String teacher,String course) {}
    private record Proposal(int stime, BigDecimal normal,BigDecimal exam,BigDecimal total) {}
    private static final String SOURCE = """
            from stu_exam e join stu_course sc on sc.scid=e.scid and sc.sid=e.sid
            join academic_term a on a.term_id=sc.term_id join student s on s.sid=e.sid
            join course c on c.cid=sc.cid
            left join tch_course tc on tc.tcid=sc.tcid and tc.cid=sc.cid and tc.term_id=sc.term_id
            left join teacher t on t.tid=tc.tid
            """;

    public Map<String,Object> queue(Integer termId,String kind,String keyword,int page,int limit) {
        String from = SOURCE + """
                left join grade_correction p on p.seid=e.seid
                where e.is_del=0 and sc.is_del=0 and (e.publication='SUBMITTED' or p.seid is not null)
                """;
        List<Object> params = new ArrayList<>();
        if (termId!=null) { from+=" and sc.term_id=?"; params.add(termId); }
        if ("grade".equals(kind)) from+=" and p.seid is null";
        if ("correction".equals(kind)) from+=" and p.seid is not null";
        if (keyword!=null && !keyword.isBlank()) {
            from+=" and (s.stuid like ? or s.sname like ? or c.cname like ? or t.tname like ?)";
            String q = "%" + keyword.trim() + "%";
            params.addAll(List.of(q,q,q,q));
        }
        long total = db.queryForObject("select count(*) " + from, Long.class, params.toArray());
        int size = Math.min(100,Math.max(limit,1));
        params.add(size);
        params.add((Math.max(1L,page)-1)*size);
        return Map.of("code",0,"count",total,"data",db.queryForList("""
                select e.seid,e.grade_version as gradeVersion,e.normalexam,e.testexam,e.sumexam,e.stime,
                       a.name as termName,s.sname,s.stuid,c.cname,t.tname,sc.tcid,
                       p.reason,p.new_stime as newStime,p.new_normal as newNormal,p.new_exam as newExam,
                       p.new_total as newTotal,p.requested_at as requestedAt
                """ + from + " order by e.seid limit ? offset ?",params.toArray()));
    }

    private Grade lock(int seid,int version,String applicant) {
        String sql = "select sc.sid,e.scid,e.grade_version,e.publication,sc.term_id,t.tchid,c.cname " + SOURCE
                + " where e.seid=? and sc.is_del=0 and e.is_del=0 and s.stustate<>3";
        if (applicant!=null) sql += """
                 and tc.is_del=0 and t.is_del=0 and t.tchstate=0 and t.tchid=?
                 and exists(select 1 from tch_class cl where cl.tcid=tc.tcid and cl.tid=t.tid and cl.is_del=0)
                """;
        List<Grade> grades = db.query(sql+" for update",(r,i) -> new Grade(r.getInt(1),r.getInt(2),r.getInt(3),
                r.getString(4),r.getInt(5),r.getString(6),r.getString(7)),
                applicant==null ? new Object[]{seid} : new Object[]{seid,applicant});
        require(grades.size()==1,"找不到可操作的成绩记录");
        require(grades.get(0).version()==version,"成绩已被其他人处理，请刷新后重试");
        return grades.get(0);
    }

    private void checkPeriod(int seid,int scid,int stime) {
        require(stime>=1 && stime<=8,"无效的修读学期");
        require(db.queryForObject("select count(*) from stu_exam where scid=? and seid<>? and stime=? and is_del=0",
                Integer.class,scid,seid,stime)==0,"该修读学期已有成绩");
    }
    private String reason(String value,boolean required) {
        String note = value==null ? "" : value.strip();
        require(note.length()<=500 && (!required || !note.isEmpty()),"请填写 1 至 500 字的原因");
        return note.isEmpty() ? null : note;
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public String revise(String teacher, Revision update) {
        var term = terms.forWork();
        int id = update.seid();
        Grade row = lock(id,update.version(),teacher);
        checkPeriod(id,row.scid(),update.stime());
        var total = GradeWorkbook.weighted(update.normal(),update.exam(),update.weight());
        if (!"PUBLISHED".equals(row.state())) {
            require(term.id()==row.term() && term.grading(),"请在对应学期的成绩录入开放期间重新提交");
            var grade = new StuExamVO();
            grade.setSeid(id);
            grade.setStime(update.stime());
            grade.setNormalexam(Double.valueOf(update.normal()));
            grade.setTestexam(Double.valueOf(update.exam()));
            grade.setSumexam(total.doubleValue());
            String result = exams.revise(teacher,grade);
            require("修改成功".equals(result),result);
            activity.notifyRole(SchoolRoles.ADMIN,"有成绩重新提交，请复核","/home/approvals");
            return "成绩已重新提交";
        }
        String note = reason(update.reason(),true);
        require(db.queryForObject("select count(*) from grade_correction where seid=?",Integer.class,id)==0,
                "已有待审核的更正申请");
        db.update("""
                insert into grade_correction(seid,requested_by,reason,new_stime,new_normal,new_exam,new_total)
                values(?,?,?,?,?,?,?)
                """,id,teacher,note,update.stime(),new BigDecimal(update.normal()),new BigDecimal(update.exam()),total);
        db.update("update stu_exam set grade_version=grade_version+1 where seid=?",id);
        db.update("""
                insert into grade_history(term_id,scid,seid,actor,action_name,reason,
                from_stime,from_normal,from_exam,from_total,to_stime,to_normal,to_exam,to_total)
                select ?,e.scid,e.seid,p.requested_by,'申请更正',p.reason,e.stime,e.normalexam,e.testexam,e.sumexam,
                p.new_stime,p.new_normal,p.new_exam,p.new_total from stu_exam e
                join grade_correction p on p.seid=e.seid where e.seid=?
                """,row.term(),id);
        activity.notifyRole(SchoolRoles.ADMIN,"有新的成绩更正申请，请复核","/home/approvals");
        return "更正申请已提交，审核前保留原成绩";
    }

    /** Lock in id order. The whole selection is accepted or rolled back, including notices. */
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public int review(String actor, Decision decision) {
        require(decision.rows()!=null && !decision.rows().isEmpty() && decision.rows().size()<=100
                && decision.rows().stream().noneMatch(java.util.Objects::isNull),"请选择 1 至 100 条成绩");
        String note = reason(decision.reason(),!decision.approve());
        terms.forWork();
        List<Target> targets = decision.rows().stream().sorted(Comparator.comparingInt(Target::seid)).toList();
        for (Target target : targets) {
            int id = target.seid();
            Grade row = lock(id,target.version(),null);
            boolean correction = row.state().equals("PUBLISHED");
            boolean approve = decision.approve();
            String action;
            var before = journal.before(id);
            if (correction) {
                var proposals = db.query("""
                      select new_stime,new_normal,new_exam,new_total from grade_correction where seid=? for update
                      """,(r,i) -> new Proposal(r.getInt(1),r.getBigDecimal(2),r.getBigDecimal(3),r.getBigDecimal(4)),id);
                require(proposals.size()==1,"更正申请已处理，请刷新列表");
                var change = proposals.get(0);
                if (approve) {
                    checkPeriod(id,row.scid(),change.stime());
                    db.update("update stu_exam set stime=?,normalexam=?,testexam=?,sumexam=? where seid=?",
                            change.stime(),change.normal(),change.exam(),change.total(),id);
                }
                db.update("delete from grade_correction where seid=?",id);
                action = approve ? "批准更正" : "驳回更正";
            } else {
                require(row.state().equals("SUBMITTED"),"该成绩尚未提交或已被退回");
                action = approve ? "复核发布" : "退回成绩";
            }
            db.update("update stu_exam set grade_version=grade_version+1,publication=?,review_note=? where seid=?",
                    correction || approve ? "PUBLISHED" : "RETURNED", note,id);
            journal.append(id,before,actor,action,note);
            if (approve) activity.notifyStudent(row.sid(),"《" + row.course() + "》成绩已" + (correction ? "更正" : "发布"),
                    "/home/grades?stime=" + journal.before(id).stime());
            if (row.teacher()!=null) activity.notifyLogin(row.teacher(),"《" + row.course() + "》成绩复核结果：" + action,
                    "/home/grade-review?termId="+row.term());
        }
        return targets.size();
    }
}
