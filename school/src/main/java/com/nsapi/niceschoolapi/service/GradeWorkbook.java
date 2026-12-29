package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.entity.StuExamVO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class GradeWorkbook {
    private final JdbcTemplate db;
    private final TermService terms;
    private final StudentExamService exams;

    public GradeWorkbook(JdbcTemplate db, TermService terms, StudentExamService exams) {
        this.db = db;
        this.terms = terms;
        this.exams = exams;
    }

    public record Entry(int scid, int tcid, String normal, String exam, Integer weight, int revision) {}
    public record Batch(int termId, int stime, List<Entry> rows) {}
    public record Result(int scid, String status, int revision, String message) {}

    public static BigDecimal weighted(String normal, String exam, Integer weight) {
        require(weight!=null && weight>=0 && weight<=100, "请填写 0 至 100 的平时成绩占比");
        return score(normal).multiply(BigDecimal.valueOf(weight))
                .add(score(exam).multiply(BigDecimal.valueOf(100 - weight)))
                .movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal score(String value) {
        require(value != null && value.matches("[0-9]{1,3}(\\.[0-9]{1,2})?"), "分数需为 0 至 100，最多两位小数");
        BigDecimal score = new BigDecimal(value);
        require(score.compareTo(BigDecimal.valueOf(100)) <= 0, "分数不能超过 100");
        return score;
    }

    // Each call enters a separate transaction through the Spring proxy. A rejected row cannot
    // roll back other students' grades. The enrollment lock is shared with the legacy endpoints.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result write(String login, int termId, int stime, Entry item, boolean submit) {
        var term = terms.forWork();
        require(term.id() == termId, "学期已经切换，请刷新名单");
        require(term.grading(), "成绩录入未开放");
        var owners = db.queryForList("""
              select t.tid from stu_course sc join student s on s.sid=sc.sid and s.is_del=0 and s.stustate=0
              join tch_course tc on sc.tcid=tc.tcid and tc.cid=sc.cid and tc.term_id=sc.term_id and tc.is_del=0
              join teacher t on t.tid=tc.tid and t.is_del=0 and t.tchstate=0
              where sc.scid=? and sc.term_id=? and tc.tcid=? and sc.is_del=0 and t.tchid=?
                and exists(select 1 from tch_class cl where cl.tcid=tc.tcid and cl.tid=t.tid and cl.is_del=0)
              for update
              """, Integer.class, item.scid(),termId,item.tcid(),login);
        require(owners.size()==1, "授课或选课关系已变化，请刷新名单");
        if (db.queryForObject("select count(*) from stu_exam where scid=? and stime=? and is_del=0",
                Integer.class, item.scid(), stime)>0) {
            return new Result(item.scid(), "duplicate", item.revision(), "已有成绩，请到成绩查询中核对");
        }
        require(db.queryForObject("""
                select count(*) from exam_seat x join exam_session es on x.exam_id=es.exam_id
                where x.scid=? and x.attendance='DEFERRED' and es.active=1
                """,Integer.class,item.scid())==0,"该生已获准缓考，请在考务页面录入缓考成绩");
        int teacher = owners.get(0);
        var revisions = db.queryForList("""
                select revision from grade_draft where term_id=? and tcid=? and scid=? and stime=? and tid=? for update
                """,Integer.class,termId,item.tcid(),item.scid(),stime,teacher);
        int version = revisions.isEmpty() ? 0 : revisions.get(0);
        require(version == item.revision(), "草稿已在其他窗口更新，请保留本次输入后重新加载");
        String normal = item.normal() == null ? "" : item.normal().trim();
        String exam = item.exam() == null ? "" : item.exam().trim();
        if (submit) {
            BigDecimal total = weighted(normal, exam, item.weight());
            var grade = new StuExamVO();
            grade.setScid(item.scid());
            grade.setStime(stime);
            grade.setNormalexam(Double.valueOf(normal));
            grade.setTestexam(Double.valueOf(exam));
            grade.setSumexam(total.doubleValue());
            String result = exams.record(login,grade);
            require("添加成功".equals(result), result);
            return new Result(item.scid(),"submitted",0,"已提交");
        }
        require(normal.length()<=32 && exam.length()<=32,"草稿内容过长");
        require(item.weight()==null || (item.weight()>=0 && item.weight()<=100), "成绩占比无效");
        if (version == 0) {
            db.update("""
                insert into grade_draft(term_id,tcid,scid,stime,tid,normal_text,exam_text,weight,revision)
                values(?,?,?,?,?,?,?,?,1)
                """,termId,item.tcid(),item.scid(),stime,teacher,normal,exam,item.weight());
        } else {
            db.update("""
                update grade_draft set normal_text=?, exam_text=?, weight=?, revision=revision+1, updated_at=current_timestamp
                where term_id=? and tcid=? and scid=? and stime=? and tid=?
                """,normal,exam,item.weight(),termId,item.tcid(),item.scid(),stime,teacher);
        }
        return new Result(item.scid(), "draft", version + 1, "草稿已保存");
    }
}
