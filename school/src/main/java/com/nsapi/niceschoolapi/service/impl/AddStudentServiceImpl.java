package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import com.nsapi.niceschoolapi.entity.StudentVO;
import com.nsapi.niceschoolapi.academic.CurriculumService;
import com.nsapi.niceschoolapi.mapper.AddStudentMapper;
import com.nsapi.niceschoolapi.service.AddStudentService;
import com.nsapi.niceschoolapi.service.SectionService;
import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AddStudentServiceImpl implements AddStudentService {
    private final SectionService sections;
    private final TermService terms;
    private final AddStudentMapper records;
    private final SchoolAccountRegistration accounts;
    private final SelectCourseMapper courses;
    private final CurriculumService plans;

    public AddStudentServiceImpl(AddStudentMapper records, SchoolAccountRegistration accounts, SelectCourseMapper courses,
                                 SectionService sections, TermService terms, CurriculumService plans) {
        this.plans = plans;
        this.sections = sections;
        this.terms = terms;
        this.records = records;
        this.accounts = accounts;
        this.courses = courses;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public String register(StudentVO student, String initialPassword) {
        var term = terms.forWork();
        String roleId = records.lockRoleId();
        if (roleId == null) {
            throw new IllegalArgumentException("系统缺少有效的学生角色");
        }
        StudentVO hierarchy = records.classHierarchy(student.getClassid());
        if (hierarchy == null || hierarchy.getGname() == null || hierarchy.getGname().length() < 4) {
            throw new IllegalArgumentException("所选班级或年级无效");
        }
        String year = hierarchy.getGname().substring(0, 4);
        records.initializeSequence("student", year);
        int nextNumber = records.lockNextNumber("student", year);
        String login = SchoolAccountRegistration.formatNumber(year, nextNumber, 4);
        records.advanceSequence("student", year);
        student.setSid(Integer.valueOf(login));
        student.setStuid(login);
        records.addStudent(student);
        // Planned cohorts receive courses via their term offerings, never all courses of an entire school.
        boolean planned = plans.assignOnEntry(student.getSid(), hierarchy.getGid());
        java.util.List<Integer> requiredCourses = planned ? java.util.List.of() : records.requiredCourses(hierarchy.getDid());
        if (!requiredCourses.isEmpty()) {
            if (records.addRequiredCourses(student.getSid(), hierarchy.getDid()) != requiredCourses.size()) {
                throw new IllegalArgumentException("该班级的必修课程名额不足");
            }
            courses.refreshSeatCounts(requiredCourses);
            sections.linkPending(term.id(), student.getSid(), null);
        }
        records.selecteClassinfo(student.getClassid());
        records.selecteGrade(hierarchy.getGid());
        records.selecteMajor(hierarchy.getMid());
        records.selecteDepartment(hierarchy.getDid());
        accounts.create(roleId, login, student.getSname(), student.getSphone(), initialPassword);
        return login;
    }
}
