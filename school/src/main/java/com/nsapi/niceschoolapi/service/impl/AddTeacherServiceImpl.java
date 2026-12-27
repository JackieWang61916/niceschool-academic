package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.entity.TeacherDB;
import com.nsapi.niceschoolapi.mapper.AddTEacherMapper;
import com.nsapi.niceschoolapi.service.AddTeacherService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AddTeacherServiceImpl implements AddTeacherService {
    private final AddTEacherMapper records;
    private final SchoolAccountRegistration accounts;

    public AddTeacherServiceImpl(AddTEacherMapper records, SchoolAccountRegistration accounts) {
        this.records = records;
        this.accounts = accounts;
    }

    @Override
    @Transactional
    public String register(TeacherDB teacher, String initialPassword) {
        String roleId = records.lockRoleId();
        if (roleId == null) {
            throw new IllegalArgumentException("系统缺少有效的教师角色");
        }
        String year = String.valueOf(java.time.LocalDate.now().getYear());
        records.initializeSequence("teacher", year);
        int nextNumber = records.lockNextNumber("teacher", year);
        String login = SchoolAccountRegistration.formatNumber(year, nextNumber, 3);
        records.advanceSequence("teacher", year);
        teacher.setTid(Integer.valueOf(login));
        teacher.setTchid(login);
        records.addTeacher(teacher);
        accounts.create(roleId, login, teacher.getTname(), teacher.getTphone(), initialPassword);
        return login;
    }
}
