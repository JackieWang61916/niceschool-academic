package com.nsapi.niceschoolapi.mapper;

import com.nsapi.niceschoolapi.entity.TeacherDB;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AddTEacherMapper {
    String lockRoleId();
    int initializeSequence(@Param("role") String role, @Param("year") String year);
    int lockNextNumber(@Param("role") String role, @Param("year") String year);
    int advanceSequence(@Param("role") String role, @Param("year") String year);
    int addTeacher(TeacherDB teacher);
}
