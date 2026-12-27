package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.nsapi.niceschoolapi.common.base.PageData;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.entity.*;
import com.nsapi.niceschoolapi.service.StudentExamService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

@Controller
@RequiresRoles(SchoolRoles.TEACHER)
public class StuExamController {
    @Autowired
    private StudentExamService studentExamService;
    @RequestMapping("selstudentExam")
    public String selCourses() {
        return PageController.APP;
    }
    @RequestMapping("selScs")
    @ResponseBody
    public Object selSc(Integer page, Integer limit, StuExamVO stuExamVO){
        stuExamVO.setTeacherLogin(MySysUser.loginName());
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(studentExamService.selScs(stuExamVO));
    }

    //下面是下拉框
    @RequestMapping("selDes")
    @ResponseBody
    public Object selDes(){
        List<DepartmentDB> departmentDBS = studentExamService.selDes();
        //System.out.println(departmentDBS);
        return departmentDBS;
    }
    @RequestMapping("selMas")
    @ResponseBody
    public Object selMas(Integer did){
        //System.out.println(did);
        List<MajorDB> majors = studentExamService.selMas(did);
        //System.out.println(majors);
        return majors;
    }
    @RequestMapping("selGrs")
    @ResponseBody
    public Object selGrs(Integer mid){
        //System.out.println(mid);
        List<GradeDB> gradeDBS = studentExamService.selGrs(mid);
        // System.out.println(gradeDBS);
        return gradeDBS;
    }
    @RequestMapping("selCls")
    @ResponseBody
    public Object selCls(Integer gid){
        List<ClassinfoDB> classinfoDBS = studentExamService.selClasss(gid);
        // System.out.println(classinfoDBS);
        return classinfoDBS;
    }
    @ResponseBody
    @SysLog("录入成绩")
    @PostMapping("selmessage")
    public String selmessage(StuExamVO exam) {
        return studentExamService.record(MySysUser.loginName(), exam);
    }

    @ResponseBody
    @SysLog("修改成绩")
    @PostMapping("saveupdate")
    public String saveupdate(StuExamVO exam) {
        return studentExamService.revise(MySysUser.loginName(), exam);
    }
}
