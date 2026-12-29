package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.entity.TchExamDB;
import com.nsapi.niceschoolapi.entity.TeacherDB;
import com.nsapi.niceschoolapi.mapper.GradeMapper;
import com.nsapi.niceschoolapi.service.GradeService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


@Service
@Transactional
public class GradeServiceImpl implements GradeService {
    @Resource
    private GradeMapper gradeMapper;
    @Resource
    private com.nsapi.niceschoolapi.academic.CreditLedger credits;
    @Resource
    private com.nsapi.niceschoolapi.academic.Academics data;

    //  查询学生个人信息
    @Override
    public List<Map> selStudentMessage(String stuid) {
        return gradeMapper.selStudentMessage(stuid);
    }

    //  查询学生成绩信息
    @Override
    public List<Map> selGrade(String stuid, Integer stime) {
        Map<String,Object> map = new HashMap<>();
        map.put("stime",stime);
        map.put("stuid",stuid);
        return gradeMapper.selGrade(map);
    }


    @Override
    public List<Map> selTeachingGrades(String stuid, Integer stime, String teacherLogin) {
        return gradeMapper.selTeachingGrades(stuid, stime, teacherLogin);
    }

    //  查询教师个人信息
    @Override
    public List<TeacherDB> selTea(Integer tid) {
        return gradeMapper.selTea(tid);
    }

    //  查询学分
    @Override
    public java.math.BigDecimal selCcredit(String stuid) {
        return credits.progress(data.student(stuid)).earned();
    }
}
