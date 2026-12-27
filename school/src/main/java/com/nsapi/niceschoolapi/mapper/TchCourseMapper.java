package com.nsapi.niceschoolapi.mapper;

import com.nsapi.niceschoolapi.entity.*;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;


@Mapper
public interface TchCourseMapper {
    //查询全部教师
    List<TeacherDB> findAllTch(TeacherDB teacherDB);
    //查询全部教师姓名
    List<TeacherDB> findAllTchByName();
    //通过专业查询全部课程
    List<TchCourseVO> findAllCourseByDepartmentName(TchCourseVO tchCourseVO);
    //查询级联班级
    List<ClassinfoDB> findTchCourseClassName(ClassinfoDB classinfoDB);
    //查询周
    List<WeeksDB> findAllWeeks();
    //查询节段
    List<ScheduleDB> findAllSchedule();
    //添加教师授课表记录并返回新数据id
    int addOneTchCourse(TchCourseVO tchCourseVO);
    //添加教师授班表记录
    int addOneTchClass(TchCourseVO tchCourseVO);
    Integer lockActiveTeacher(Integer tid);
    Integer lockActiveClass(TchCourseVO assignment);
    boolean hasConflict(TchCourseVO assignment);
    //查询指定老师教授所有课程
    List<TchCourseVO> findCourseByTch(TchCourseVO tchCourseVO);
    //删除教师授课及班级
    Integer lockAssignedCourse(Integer tcsid);
    int removeClassAssignment(Integer tcsid);
    int retireUnusedAssignment(Integer tcid);
}
