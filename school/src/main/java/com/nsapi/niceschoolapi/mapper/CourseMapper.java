package com.nsapi.niceschoolapi.mapper;

import com.nsapi.niceschoolapi.entity.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;


@Mapper
public interface CourseMapper {
    List<Course> selCourse(Course course);
    List<Course> selCourseAfter(@org.apache.ibatis.annotations.Param("course") Course course,
                                @org.apache.ibatis.annotations.Param("afterCid") Integer afterCid,
                                @org.apache.ibatis.annotations.Param("limit") int limit);
    List<Course> schedulesForCourses(@Param("ids") List<Integer> ids);
    List<DepartmentDB> selJson();
    List<WeeksDB> selWeeks();
    List<ScheduleDB> selSch();
    List<CourseTypeDB> selCoutu();
    int update(Course course);
    int archive(@Param("cid") Integer cid);
    int addcou(Course course);
    int delcou(Integer cid);
    int hfcou(Integer cid);
    int delercou(Integer cid);
}
