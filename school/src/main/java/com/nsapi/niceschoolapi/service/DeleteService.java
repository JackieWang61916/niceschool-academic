package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.entity.TeacherDB;

public interface DeleteService {
    boolean withdrawStudent(String studentLogin, String reason);
    boolean retireTeacher(TeacherDB teacher);
}
