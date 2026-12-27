package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.entity.Course;

import java.util.List;


public interface DropCourseService {
    List<Course> seledCourse(String cname, String login);
}
