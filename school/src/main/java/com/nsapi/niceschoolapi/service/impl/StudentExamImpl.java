package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.entity.*;
import com.nsapi.niceschoolapi.mapper.StuExamMapper;
import com.nsapi.niceschoolapi.service.StudentExamService;
import com.nsapi.niceschoolapi.service.GradeJournal;
import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.apache.shiro.authz.UnauthorizedException;

import jakarta.annotation.Resource;
import java.util.List;


@Service
public class StudentExamImpl implements StudentExamService {
@Resource
private StuExamMapper stuExamMapper;
    @Resource private GradeJournal journal;
    @Resource private TermService terms;
    @Resource private JdbcTemplate db;

    @Override
    public List<DepartmentDB> selDes() {
        return stuExamMapper.selDes();
    }

    @Override
    public List<MajorDB> selMas(Integer did) {
        return stuExamMapper.selMas(did);
    }

    @Override
    public List<GradeDB> selGrs(Integer mid) {
        return stuExamMapper.selGrs(mid);
    }

    @Override
    public List<ClassinfoDB> selClasss(Integer gid) {
        return stuExamMapper.selClasss(gid);
    }

    @Override
    public List<StuExamVO> selScs(StuExamVO stuExamVO) {
        return stuExamMapper.selScs(stuExamVO);
    }

    @Override
    @Transactional
    public String record(String teacherLogin, StuExamVO exam) {
        exam.setSeid(null);
        return save(teacherLogin, exam, false);
    }

    @Override
    @Transactional
    public String revise(String teacherLogin, StuExamVO exam) {
        if (exam.getSeid() == null) {
            return "缺少成绩记录";
        }
        return save(teacherLogin, exam, true);
    }

    private String save(String teacherLogin, StuExamVO exam, boolean revising) {
        if (exam.getStime() == null || exam.getStime() < 1 || exam.getStime() > 8
                || !validScore(exam.getNormalexam()) || !validScore(exam.getTestexam())
                || !validScore(exam.getSumexam())) {
            return "学期或成绩超出有效范围";
        }
        var term = terms.forWork();
        if (!term.grading()) return "成绩录入未开放";
        exam.setTeacherLogin(teacherLogin);
        // Resolve the enrollment from the persisted exam on revision. The same row
        // lock serializes submissions for a student's course across all its teachers.
        Integer scid = stuExamMapper.lockTeachingEnrollment(exam);
        if (scid == null) {
            throw new UnauthorizedException();
        }
        exam.setScid(scid);
        if (revising && "PUBLISHED".equals(db.queryForObject(
                "select publication from stu_exam where seid=?",String.class,exam.getSeid()))) {
            return "已发布成绩须提交更正申请";
        }
        if (stuExamMapper.hasTermExam(exam)) {
            return "请不要重复导入成绩";
        }
        var before = revising ? journal.before(exam.getSeid()) : null;
        int changed = revising ? stuExamMapper.updateExam(exam) : stuExamMapper.add(exam);
        if (changed == 0) {
            throw new UnauthorizedException();
        }
        if (revising) journal.append(exam.getSeid(),before,teacherLogin,"修改成绩",null);
        else journal.recorded(scid,exam.getStime(),teacherLogin);
        db.update("delete from grade_draft where term_id=? and scid=? and stime=?",term.id(),scid,exam.getStime());
        return revising ? "修改成功" : "添加成功";
    }

    private boolean validScore(Double value) {
        return value != null && value >= 0 && value <= 100 && java.math.BigDecimal.valueOf(value).stripTrailingZeros().scale()<=2;
    }
}
