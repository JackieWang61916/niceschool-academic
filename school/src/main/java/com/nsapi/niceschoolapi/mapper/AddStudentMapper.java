package com.nsapi.niceschoolapi.mapper;

import com.nsapi.niceschoolapi.entity.StudentVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface AddStudentMapper {
    String lockRoleId();
    int initializeSequence(@Param("role") String role, @Param("year") String year);
    int lockNextNumber(@Param("role") String role, @Param("year") String year);
    int advanceSequence(@Param("role") String role, @Param("year") String year);
    StudentVO classHierarchy(Integer classid);
    int addStudent(StudentVO student);
    List<Integer> requiredCourses(Integer did);
    int addStuCourse(@Param("sid") Integer sid, @Param("cid") Integer cid);
    int addRequiredCourses(@Param("sid") Integer sid, @Param("did") Integer did);
    int selecteClassinfo(Integer classid);
    int selecteGrade(Integer gid);
    int selecteMajor(Integer mid);
    int selecteDepartment(Integer did);
}
