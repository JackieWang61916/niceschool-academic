package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.academic.RegistrationRules;
import com.nsapi.niceschoolapi.academic.SeatQueue;
import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import com.nsapi.niceschoolapi.common.metrics.EnrollmentTiming;
import static com.nsapi.niceschoolapi.common.metrics.EnrollmentTiming.Phase.*;
import org.springframework.transaction.annotation.Propagation;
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
    private final EnrollmentTiming timing;

    public CourseEnrollmentService(SelectCourseMapper courses, SectionService sections, TermService terms,
                                   ActivityService activity, RegistrationRules rules, SeatQueue queue, EnrollmentTiming timing) {
        this.timing=timing;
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
        return enrollLocked(term,lockStudent(login),cid,tcid);
    }

    private Integer lockStudent(String login) {
        long started=System.nanoTime();
        try { return courses.studentId(login); }
        finally { timing.elapsed(STUDENT_LOCK,started); }
    }

    /** EnrollmentCommands already owns the term and student locks when checking an idempotency key. */
    @Transactional(propagation=Propagation.MANDATORY)
    public String applyLocked(TermService.Term term,int sid,Integer cid,Integer reference,boolean drop) {
        if (!term.enrollment()) return "当前学期未开放选退课";
        return drop?dropLockedStudent(sid,cid,reference):enrollLocked(term,sid,cid,reference);
    }

    private String enrollLocked(TermService.Term term,Integer sid,Integer cid,Integer tcid) {
        return allocate(term,sid,cid,tcid,null);
    }

    /** Only the closing allocation transaction may consume a reserved pool. */
    @Transactional(propagation=Propagation.MANDATORY)
    public String allocate(TermService.Term term,Integer sid,Integer cid,Integer tcid,Integer roundId) {
        if (sid==null || cid==null) return "学生或课程不可用";
        long checks=System.nanoTime();
        if (!courses.lockEnrollments(sid,cid).isEmpty()) return "您已选择过该课程";
        var slot=sections.resolve(term.id(),sid,cid,tcid);
        if (slot==null) {
            if (courses.lockCourse(cid)==null) return "学生或课程不可用";
            return courses.canEnroll(cid,true)?"请选择有效且向本班开放的教学班":"该课程已满或未开放";
        }
        if (!java.util.Objects.equals(roundId,slot.roundId())) return "教学班名额已划入志愿轮次，请刷新后查看";
        if (!slot.open()) return "该课程已满或未开放";
        if (sections.rosterFrozen(slot.tcid())) return "教学班已安排考试，不能新增选课";
        String window=roundId==null?rules.window(term.id(),sid):null;
        if (window!=null && !rules.exceptional(term.id(),sid,slot.tcid())) return window;
        String blocked=rules.check(term.id(),sid,cid,0,slot.tcid());
        if (blocked!=null) return blocked;
        boolean available=sections.hasSeat(term.id(),slot,0);
        timing.elapsed(CHECKS,checks);
        // Reject using committed occupancy, never the cached cselcount. A positive result is not a reservation.
        if (!available) return "该课程已满或未开放";
        boolean conflict=sections.conflict(term.id(),sid,cid,slot);
        var pool=new SeatQueue.Pool(term.id(),cid,slot.task()==null?0:slot.tcid());
        if (slot.task()!=null) {
            long start=System.nanoTime();
            sections.lockPool(slot.task());
            timing.elapsed(SECTION_LOCK,start);
            if (!sections.hasSeat(term.id(),slot,0)) return "该课程已满或未开放";
        }
        // Keep this lock for the denormalized total and course changes. Take it before the FK insert
        // to avoid two concurrent sections upgrading shared course locks to exclusive locks.
        long start=System.nanoTime();
        var edition=courses.lockOpenEdition(cid);
        timing.elapsed(COURSE_LOCK,start);
        if (edition==null) return "该课程已满或未开放";
        timing.untilCommit();
        if (edition!=slot.edition()) {
            blocked=rules.check(term.id(),sid,cid,0,slot.tcid());
            if (blocked!=null) return blocked;
        }
        if (slot.task()==null && !sections.hasSeat(term.id(),slot,0)) return "该课程已满或未开放";
        if (conflict) return "与已选课程上课时间冲突";
        if (queue.head(pool)!=null) return "已有候补学生，请加入候补队列";
        requireOne(courses.addCourse(sid,cid,slot.tcid(),term.id()));
        synchronizeCount(cid);
        queue.selected(term.id(),sid,cid);
        activity.notifyStudent(sid,"选课成功，课程编号 "+cid,"/home/timetable");
        return "已选择";
    }

    private void synchronizeCount(int cid) {
        long start=System.nanoTime();
        courses.refreshSeatCount(cid);
        timing.elapsed(COUNT_SYNC,start);
    }

    public String dropOwnCourse(String login, Integer cid) { return dropOwnCourse(login,cid,null); }

    public String dropOwnCourse(String login, Integer cid, Integer expectedScid) {
        if (!terms.forWork().enrollment()) return "当前学期未开放选退课";
        return dropLockedStudent(lockStudent(login),cid,expectedScid);
    }

    public String dropCourse(Integer sid, Integer cid) { return dropCourse(sid,cid,null); }

    public String dropCourse(Integer sid, Integer cid, Integer expectedScid) {
        terms.forWork();
        return dropLockedStudent(courses.lockStudentId(sid), cid, expectedScid);
    }

    private String dropLockedStudent(Integer sid, Integer cid, Integer expectedScid) {
        if (sid == null || cid == null) return "退课失败";
        Integer scid = ungradedEnrollment(sid, cid);
        if (scid == null) return courses.lockCourse(cid)==null?"退课失败":"没有可退的选课记录";
        if (expectedScid!=null && !expectedScid.equals(scid)) return "原选课记录已变化，请刷新";
        if (courses.hasDraft(scid)) return "教师已录入成绩草稿，请联系教师核对后再退选";
        var previous=queue.previous(scid);
        long start=System.nanoTime();
        if (courses.lockCourse(cid)==null) return "退课失败";
        timing.elapsed(COURSE_LOCK,start);
        timing.untilCommit();
        requireOne(courses.removeCourse(scid));
        queue.released(previous);
        synchronizeCount(cid);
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
        var slot=sections.resolve(term.id(),sid,newCid,tcid);
        if (slot!=null) sections.lockPool(slot.task());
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
        if (slot == null) return "请选择有效且向本班开放的教学班";
        if (slot.roundId()!=null) return "志愿分配期间暂不能换入";
        if (sections.rosterFrozen(slot.tcid())) return "教学班已安排考试，不能换入";
        if (!sections.hasSeat(term.id(),slot,scid)) return "目标课程已满或未开放";
        if (sections.conflict(term.id(), sid, oldCid, slot)) return "与学生其他课程冲突";
        String blocked=rules.check(term.id(),sid,newCid,scid,slot.tcid());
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
