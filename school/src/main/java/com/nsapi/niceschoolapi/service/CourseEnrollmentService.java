package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class CourseEnrollmentService {
    private final SelectCourseMapper courses;

    public CourseEnrollmentService(SelectCourseMapper courses) {
        this.courses = courses;
    }

    public String enroll(String studentLogin, Integer cid) {
        Integer sid = courses.studentId(studentLogin);
        if (sid == null || cid == null || courses.lockCourse(cid) == null) {
            return "学生或课程不可用";
        }
        if (!courses.lockEnrollments(sid, cid).isEmpty()) {
            return "您已选择过该课程";
        }
        if (courses.addCourseIfAvailable(sid, cid) != 1) {
            return "该课程已满或未开放";
        }
        courses.refreshSeatCount(cid);
        return "已选择";
    }

    public String dropOwnCourse(String studentLogin, Integer cid) {
        return dropLockedStudent(courses.studentId(studentLogin), cid);
    }

    public String dropCourse(Integer sid, Integer cid) {
        return dropLockedStudent(courses.lockStudentId(sid), cid);
    }

    private String dropLockedStudent(Integer sid, Integer cid) {
        if (sid == null || cid == null || courses.lockCourse(cid) == null) {
            return "退课失败";
        }
        Integer scid = ungradedEnrollment(sid, cid);
        if (scid == null) {
            return "没有可退的选课记录";
        }
        requireOne(courses.removeCourse(scid));
        courses.refreshSeatCount(cid);
        return "退课成功";
    }

    public String transfer(Integer sid, Integer oldCid, Integer newCid) {
        if (oldCid == null || newCid == null || oldCid.equals(newCid)) {
            return "请选择不同的课程";
        }
        if (courses.lockStudentId(sid) == null) {
            return "学生不存在";
        }
        // Lock course rows in the same order for transfers in either direction.
        Integer first = courses.lockCourse(Math.min(oldCid, newCid));
        Integer second = courses.lockCourse(Math.max(oldCid, newCid));
        if (first == null || second == null) {
            return "课程不存在";
        }
        Integer scid = ungradedEnrollment(sid, oldCid);
        if (scid == null || !courses.lockEnrollments(sid, newCid).isEmpty()) {
            return "原课程无法调换或目标课程已选";
        }
        if (!courses.canEnroll(newCid, true)) {
            return "目标课程已满或未开放";
        }
        requireOne(courses.moveCourse(scid, newCid));
        courses.refreshSeatCount(newCid);
        courses.refreshSeatCount(oldCid);
        return "换课成功";
    }

    private Integer ungradedEnrollment(Integer sid, Integer cid) {
        List<Integer> ids = courses.lockEnrollments(sid, cid);
        if (ids.size() != 1 || courses.hasExam(ids.get(0))) {
            return null;
        }
        return ids.get(0);
    }

    private static void requireOne(int changed) {
        if (changed != 1) {
            throw new IllegalStateException("选课记录写入失败");
        }
    }
}
