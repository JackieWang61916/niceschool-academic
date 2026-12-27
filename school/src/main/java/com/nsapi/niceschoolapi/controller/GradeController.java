package com.nsapi.niceschoolapi.controller;

import org.apache.shiro.authz.annotation.Logical;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.entity.LayuiResult;
import com.nsapi.niceschoolapi.service.GradeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

@Controller
public class GradeController {
    @Autowired
    private GradeService gradeService;

    @RequiresRoles(SchoolRoles.STUDENT)
    @RequestMapping("/selectGrade")
    public String pageSelgrade() {
        return PageController.APP;
    }

    //  根据学期查看成绩
    @RequiresRoles(SchoolRoles.STUDENT)
    @RequestMapping("selGrade")
    @ResponseBody
    public LayuiResult<Map> selGrade(Integer stime){
        String stuid = MySysUser.loginName();
        LayuiResult<Map> result = new LayuiResult<>();
        result.setData(gradeService.selGrade(stuid, stime));
        return result;
    }

    @RequiresRoles(value = {SchoolRoles.ADMIN, SchoolRoles.TEACHER}, logical = Logical.OR)
    @RequestMapping("/selExam")
    public String selExam() {
        return PageController.APP;
    }
}
