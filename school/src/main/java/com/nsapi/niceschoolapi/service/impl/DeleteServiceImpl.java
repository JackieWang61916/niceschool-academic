package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import java.util.List;
import com.nsapi.niceschoolapi.entity.TeacherDB;
import com.nsapi.niceschoolapi.mapper.DeleteMapper;
import com.nsapi.niceschoolapi.service.DeleteService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class DeleteServiceImpl implements DeleteService {
    private final DeleteMapper records;
    private final SelectCourseMapper courses;

    public DeleteServiceImpl(DeleteMapper records, SelectCourseMapper courses) {
        this.records = records;
        this.courses = courses;
    }

    @Override
    public boolean withdrawStudent(String studentLogin, String reason) {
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
    public boolean retireTeacher(TeacherDB teacher) {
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
