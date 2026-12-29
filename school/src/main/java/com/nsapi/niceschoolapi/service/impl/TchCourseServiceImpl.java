package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.entity.*;
import com.nsapi.niceschoolapi.mapper.TchCourseMapper;
import com.nsapi.niceschoolapi.service.TchCourseService;
import com.nsapi.niceschoolapi.service.TermService;
import com.nsapi.niceschoolapi.service.SectionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;


@Service
public class TchCourseServiceImpl implements TchCourseService {
    private final TchCourseMapper tchCourseMapper;

    private final TermService terms;
    private final SectionService sections;
    public TchCourseServiceImpl(TchCourseMapper tchCourseMapper, TermService terms, SectionService sections) {
        this.terms = terms;
        this.sections = sections;
        this.tchCourseMapper = tchCourseMapper;
    }

    //查询全部教师
    @Override
    public List<TeacherDB> findAllTch(TeacherDB teacherDB) {
        return tchCourseMapper.findAllTch(teacherDB);
    }

    //查询全部教师姓名
    @Override
    public List<TeacherDB> findAllTchByName() {
        return tchCourseMapper.findAllTchByName();
    }

    //通过学院查询全部课程
    @Override
    public List<TchCourseVO> findAllCourseByDepartmentName(TchCourseVO tchCourseVO) { return tchCourseMapper.findAllCourseByDepartmentName(tchCourseVO); }

    //查询级联班级
    @Override
    public List<ClassinfoDB> findTchCourseClassName(ClassinfoDB classinfoDB) { return tchCourseMapper.findTchCourseClassName(classinfoDB); }

    //查询周
    @Override
    public List<WeeksDB> findAllWeeks() {
        return tchCourseMapper.findAllWeeks();
    }

    //查询节段
    @Override
    public List<ScheduleDB> findAllSchedule() {
        return tchCourseMapper.findAllSchedule();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean assign(TchCourseVO assignment) {
        var term = terms.forChange();
        com.nsapi.niceschoolapi.common.exception.WorkflowException.require(
                assignment.getTermId()==null || assignment.getTermId()==term.id(),"学期已切换，请刷新后重新排课");
        assignment.setTermId(term.id());
        if (assignment.getRoom() != null) {
            String room = assignment.getRoom().strip();
            if (room.length() > 60) return false;
            assignment.setRoom(room.isEmpty() ? null : room);
        }
        // Both resources have a row to lock even when their timetable is still empty.
        if (tchCourseMapper.lockActiveTeacher(assignment.getTid()) == null
                || tchCourseMapper.lockActiveClass(assignment) == null
                || tchCourseMapper.hasConflict(assignment)) {
            return false;
        }
        if (tchCourseMapper.addOneTchCourse(assignment) == 0) {
            return false;
        }
        if (tchCourseMapper.addOneTchClass(assignment) != 1) {
            throw new IllegalStateException("无法保存授课班级");
        }
        sections.linkPending(term.id(), null, assignment.getCid());
        return true;
    }

    //查询指定老师教授所有课程
    @Override
    public List<TchCourseVO> findCourseByTch(TchCourseVO tchCourseVO) { return tchCourseMapper.findCourseByTch(tchCourseVO); }
    //删除教师授课及班级
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean removeAssignment(Integer classAssignmentId) {
        terms.forChange();
        Integer tcid = tchCourseMapper.lockAssignedCourse(classAssignmentId);
        if (tcid == null || sections.managed(tcid) || sections.hasStudents(tcid) || tchCourseMapper.removeClassAssignment(classAssignmentId) != 1) {
            return false;
        }
        tchCourseMapper.retireUnusedAssignment(tcid);
        return true;
    }

}
