package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.entity.*;

import java.util.List;


public interface CourseService {
    List<Course> selCourse(Course course);
    List<Course> selCourseAfter(Course course, Integer afterCid, int limit);
    List<DepartmentDB> selJson();
    List<CourseTypeDB> selCoutu();
    List<WeeksDB> selWeeks();
    List<ScheduleDB> selSch();
    int update(Course course);
    int addcou(Course course);
    int delcou(Integer cid);
    int hfcou(Integer cid);
    int delercou(Integer cid);
}
