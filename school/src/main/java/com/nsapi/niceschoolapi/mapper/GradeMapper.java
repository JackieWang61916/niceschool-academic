package com.nsapi.niceschoolapi.mapper;

import com.nsapi.niceschoolapi.entity.TchExamDB;
import com.nsapi.niceschoolapi.entity.TeacherDB;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;


@Mapper
public interface GradeMapper {
    //  查询学生个人信息
    List<Map> selStudentMessage(String stuid);
    //  查询学生成绩信息
    List<Map> selGrade(Map<String, Object> map);
    List<Map> selTeachingGrades(@Param("stuid") String stuid, @Param("stime") Integer stime,
                                @Param("teacherLogin") String teacherLogin);
    //  查询教师个人信息
    List<TeacherDB> selTea(Integer tid);

    //  查询学分
    java.math.BigDecimal selCcredit(String stuid);
}
