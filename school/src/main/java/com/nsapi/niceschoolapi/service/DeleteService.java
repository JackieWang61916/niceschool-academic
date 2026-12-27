package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.entity.TeacherDB;

public interface DeleteService {
    default boolean withdrawStudent(String studentLogin, String reason) { return withdrawStudent(studentLogin, reason, null); }
    boolean withdrawStudent(String studentLogin, String reason, Integer expectedTerm);
    default boolean retireTeacher(TeacherDB teacher) { return retireTeacher(teacher,null); }
    boolean retireTeacher(TeacherDB teacher, Integer expectedTerm);
}
