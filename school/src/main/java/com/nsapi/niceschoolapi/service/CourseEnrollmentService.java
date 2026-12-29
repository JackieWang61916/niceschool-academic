package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.academic.RegistrationRules;
import com.nsapi.niceschoolapi.academic.SeatQueue;
import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class CourseEnrollmentService {
    private final SelectCourseMapper courses;
    private final SectionService sections;
    private final TermService terms;
    private final ActivityService activity;
    private final RegistrationRules rules;
    private final SeatQueue queue;

    public CourseEnrollmentService(SelectCourseMapper courses, SectionService sections, TermService terms,
                                   ActivityService activity, RegistrationRules rules, SeatQueue queue) {
        this.rules=rules;
        this.queue=queue;
        this.courses = courses;
        this.sections = sections;
        this.terms = terms;
        this.activity = activity;
    }

    public String enroll(String login, Integer cid) { return enroll(login, cid, null); }

    public String enroll(String login, Integer cid, Integer tcid) {
        var term = terms.forWork();
        if (!term.enrollment()) return "当前学期未开放选退课";
        Integer sid = courses.studentId(login);
        if (sid == null || cid == null || courses.lockCourse(cid) == null) return "学生或课程不可用";
        if (!courses.lockEnrollments(sid, cid).isEmpty()) return "您已选择过该课程";
        if (!courses.canEnroll(cid, true)) return "该课程已满或未开放";
        var slot = sections.resolve(term.id(), sid, cid, tcid);
        if (slot == null) return "请选择有效且向本班开放的教学班";
        if (sections.rosterFrozen(slot.tcid())) return "教学班已安排考试，不能新增选课";
        String window=rules.window(term.id(),sid);
        if (window!=null) return window;
        String blocked=rules.check(term.id(),sid,cid,0);
        if (blocked!=null) return blocked;
        if (!sections.hasSeat(term.id(),slot,0)) return "该课程已满或未开放";
        if (sections.conflict(term.id(), sid, cid, slot)) return "与已选课程上课时间冲突";
        if (queue.head(queue.pool(term.id(),cid,slot.tcid()))!=null) return "已有候补学生，请加入候补队列";
        requireOne(courses.addCourse(sid, cid, slot.tcid(), term.id()));
        courses.refreshSeatCount(cid);
        queue.selected(term.id(),sid,cid);
        activity.notifyStudent(sid, "选课成功，课程编号 " + cid, "/home/timetable");
        return "已选择";
    }

    public String dropOwnCourse(String login, Integer cid) { return dropOwnCourse(login,cid,null); }

    public String dropOwnCourse(String login, Integer cid, Integer expectedScid) {
        if (!terms.forWork().enrollment()) return "当前学期未开放选退课";
        return dropLockedStudent(courses.studentId(login), cid, expectedScid);
    }

    public String dropCourse(Integer sid, Integer cid) { return dropCourse(sid,cid,null); }

    public String dropCourse(Integer sid, Integer cid, Integer expectedScid) {
        terms.forWork();
        return dropLockedStudent(courses.lockStudentId(sid), cid, expectedScid);
    }

    private String dropLockedStudent(Integer sid, Integer cid, Integer expectedScid) {
        if (sid == null || cid == null || courses.lockCourse(cid) == null) return "退课失败";
        Integer scid = ungradedEnrollment(sid, cid);
        if (scid == null) return "没有可退的选课记录";
        if (expectedScid!=null && !expectedScid.equals(scid)) return "原选课记录已变化，请刷新";
        if (courses.hasDraft(scid)) return "教师已录入成绩草稿，请联系教师核对后再退选";
        var previous=queue.previous(scid);
        requireOne(courses.removeCourse(scid));
        queue.released(previous);
        courses.refreshSeatCount(cid);
        activity.notifyStudent(sid, "已退选课程，课程编号 " + cid, "/home/timetable");
        return "退课成功";
    }

    public String transfer(Integer sid, Integer oldCid, Integer newCid) {
        return transfer(sid, oldCid, newCid, null);
    }

    public String transfer(Integer sid, Integer oldCid, Integer newCid, Integer tcid) {
        return transfer(sid,oldCid,newCid,tcid,null);
    }

    public String transfer(Integer sid, Integer oldCid, Integer newCid, Integer tcid, Integer expectedScid) {
        var term = terms.forWork();
        if (oldCid == null || newCid == null || (oldCid.equals(newCid) && tcid == null)) return "请选择不同的课程";
        if (sid == null || courses.lockStudentId(sid) == null) return "学生不存在";
        Integer first = courses.lockCourse(Math.min(oldCid, newCid));
        Integer second = courses.lockCourse(Math.max(oldCid, newCid));
        if (first == null || second == null) return "课程不存在";
        Integer scid = ungradedEnrollment(sid, oldCid);
        if (scid == null || (!oldCid.equals(newCid) && !courses.lockEnrollments(sid, newCid).isEmpty())) {
            return "原课程无法调换或目标课程已选";
        }
        if (expectedScid!=null && !expectedScid.equals(scid)) return "原选课记录已变化，请刷新";
        if (courses.hasDraft(scid)) return "教师已录入成绩草稿，请先核对成绩再换课";
        if (!oldCid.equals(newCid) && !courses.canEnroll(newCid, true)) return "目标课程已满或未开放";
        var slot = sections.resolve(term.id(), sid, newCid, tcid);
        if (slot == null) return "请选择有效且向本班开放的教学班";
        if (sections.rosterFrozen(slot.tcid())) return "教学班已安排考试，不能换入";
        if (!sections.hasSeat(term.id(),slot,scid)) return "目标课程已满或未开放";
        if (sections.conflict(term.id(), sid, oldCid, slot)) return "与学生其他课程冲突";
        String blocked=rules.check(term.id(),sid,newCid,scid);
        if (blocked!=null) return blocked;
        var previous=queue.previous(scid);
        var next=queue.pool(term.id(),newCid,slot.tcid());
        if (!previous.equals(next) && queue.head(next)!=null) return "该教学班正在按候补顺序递补";
        requireOne(courses.moveCourse(scid, newCid, slot.tcid()));
        queue.selected(term.id(),sid,newCid);
        if (!previous.equals(next)) queue.released(previous);
        courses.refreshSeatCount(oldCid);
        if (!oldCid.equals(newCid)) courses.refreshSeatCount(newCid);
        activity.notifyStudent(sid, "选课安排已变更，目标课程编号 " + newCid, "/home/timetable");
        return "换课成功";
    }

    private Integer ungradedEnrollment(Integer sid, Integer cid) {
        List<Integer> ids = courses.lockEnrollments(sid, cid);
        if (ids.size() != 1 || courses.hasExam(ids.get(0))) return null;
        return ids.get(0);
    }

    private static void requireOne(int changed) {
        if (changed != 1) throw new IllegalStateException("选课记录写入失败");
    }
}
