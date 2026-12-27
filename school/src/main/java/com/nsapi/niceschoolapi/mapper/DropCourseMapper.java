package com.nsapi.niceschoolapi.mapper;

import com.nsapi.niceschoolapi.entity.Course;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;


@Mapper
public interface DropCourseMapper {
    //多个参数传递需要加@param注解传递
    List<Course> seledCourse(@Param("cname") String cname, @Param("login") String login);
}
