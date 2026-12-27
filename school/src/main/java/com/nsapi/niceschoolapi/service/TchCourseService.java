package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.entity.*;

import java.util.List;


public interface TchCourseService {
    //查询全部教师
    List<TeacherDB> findAllTch(TeacherDB teacherDB);
    //查询全部教师姓名
    List<TeacherDB> findAllTchByName();
    //通过学院查询全部课程
    List<TchCourseVO> findAllCourseByDepartmentName(TchCourseVO tchCourseVO);
    //查询级联班级
    List<ClassinfoDB> findTchCourseClassName(ClassinfoDB classinfoDB);
    //查询周
    List<WeeksDB> findAllWeeks();
    //查询节段
    List<ScheduleDB> findAllSchedule();
    boolean assign(TchCourseVO assignment);
    //查询指定老师教授所有课程
    List<TchCourseVO> findCourseByTch(TchCourseVO tchCourseVO);
    //删除教师授课及班级
    boolean removeAssignment(Integer classAssignmentId);
}
