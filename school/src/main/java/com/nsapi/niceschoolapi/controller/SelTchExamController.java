package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.config.MySysUser;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.Logical;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.github.pagehelper.PageInfo;
import com.nsapi.niceschoolapi.entity.LayuiResult;
import com.nsapi.niceschoolapi.entity.SelTchExamVO;
import com.nsapi.niceschoolapi.service.SelTchExamService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;
import java.util.Map;

@Controller
@RequiresRoles(value = {SchoolRoles.ADMIN, SchoolRoles.TEACHER}, logical = Logical.OR)
public class SelTchExamController {
    @Autowired
    private SelTchExamService selTchExamService;

    @RequestMapping("/tchExam")
    public String tchExam() {
        return PageController.APP;
    }

    @RequestMapping("/selTchExam")
    @ResponseBody
    public LayuiResult<Map> selTchExam(SelTchExamVO selTchExamVO, Integer page, Integer limit){
        boolean allTeachers = SecurityUtils.getSubject().hasRole(SchoolRoles.ADMIN);
        PageHelperFacade.startPage(page, limit);
        List<Map> selTchExam = selTchExamService.selTchExam(selTchExamVO, allTeachers, MySysUser.loginName());
        PageInfo pageInfo = new PageInfo(selTchExam);
        LayuiResult<Map> result = new LayuiResult<>();
        result.setCode(0);
        result.setMsg( "");
        //将全部数据的条数作为count传给前台（一共多少条）
        result.setCount((int) pageInfo.getTotal());
        //将分页后的数据返回（每页要显示的数据）
        result.setData(pageInfo.getList());
        return result;
    }
}
