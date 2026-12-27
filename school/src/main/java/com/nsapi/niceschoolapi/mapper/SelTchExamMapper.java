package com.nsapi.niceschoolapi.mapper;

import org.apache.ibatis.annotations.Param;
import com.nsapi.niceschoolapi.entity.SelTchExamVO;

import java.util.List;
import java.util.Map;


public interface SelTchExamMapper {
    List<Map> selTchExam(@Param("filter") SelTchExamVO filter, @Param("allTeachers") boolean allTeachers,
                         @Param("teacherLogin") String teacherLogin);
}
