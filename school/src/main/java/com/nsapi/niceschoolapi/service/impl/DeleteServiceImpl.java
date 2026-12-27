package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import java.util.List;
import com.nsapi.niceschoolapi.entity.TeacherDB;
import com.nsapi.niceschoolapi.mapper.DeleteMapper;
import com.nsapi.niceschoolapi.service.DeleteService;
import com.nsapi.niceschoolapi.service.TermService;
import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class DeleteServiceImpl implements DeleteService {
    private final DeleteMapper records;
    private final TermService terms;
    private final SelectCourseMapper courses;

    public DeleteServiceImpl(DeleteMapper records, SelectCourseMapper courses, TermService terms) {
        this.terms = terms;
        this.records = records;
        this.courses = courses;
    }

    private void lockPeriod(Integer expected) {
        var term = terms.forChange();
        WorkflowException.require(expected==null || expected==term.id(),"当前学期已切换，请重新核对影响范围");
    }

    @Override
    public boolean withdrawStudent(String studentLogin, String reason, Integer expectedTerm) {
        lockPeriod(expectedTerm);
        if (records.deleteStudent(studentLogin) == 0) {
            return false;
        }
        records.insertDropout(studentLogin, reason);
        List<Integer> enrolled = records.studentCourseIds(studentLogin);
        enrolled.forEach(courses::lockCourse);
        records.deleteStuCourse(studentLogin);
        enrolled.forEach(courses::refreshSeatCount);
        records.deleteStuExam(studentLogin);
        records.deleteEvaluateRecord(studentLogin);
        records.deleteClassinfo(studentLogin);
        records.deleteGrade(studentLogin);
        records.deleteMajor(studentLogin);
        records.deleteDepartment(studentLogin);
        records.deleteUser(studentLogin);
        return true;
    }

    @Override
    public boolean retireTeacher(TeacherDB teacher, Integer expectedTerm) {
        lockPeriod(expectedTerm);
        if (records.deleteTeacher(teacher) == 0) {
            return false;
        }
        Integer tid = teacher.getTid();
        records.deleteTchCourse(tid);
        records.deleteTchClass(tid);
        records.deleteTchExam(tid);
        records.deleteTeaRecord(tid);
        records.lockTeacherAccount(tid);
        return true;
    }
}
