package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.entity.TeacherDB;

public interface AddTeacherService {
    String register(TeacherDB teacher, String initialPassword);
}
