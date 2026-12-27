package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.entity.StudentVO;

public interface AddStudentService {
    String register(StudentVO student, String initialPassword);
}
