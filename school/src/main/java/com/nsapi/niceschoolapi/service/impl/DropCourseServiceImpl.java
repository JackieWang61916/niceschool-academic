package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.entity.Course;
import com.nsapi.niceschoolapi.mapper.DropCourseMapper;
import com.nsapi.niceschoolapi.service.DropCourseService;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.List;


@Service
public class DropCourseServiceImpl implements DropCourseService {
    @Resource
    private DropCourseMapper dropCourseMapper;
    @Override
    public List<Course> seledCourse(String cname, String login) {
        return dropCourseMapper.seledCourse(cname,login);
    }
}
