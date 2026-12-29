package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.academic.EnrollmentCommands;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.nsapi.niceschoolapi.common.base.PageData;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.service.DropCourseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
@RequiresRoles(SchoolRoles.STUDENT)
public class DropCourseController {
    @Autowired
    private EnrollmentCommands commands;

    @Autowired
    private DropCourseService dropCourseService;
    @RequestMapping("seledCourse")
    public String seledCourse() {
        return PageController.APP;
    }

    @RequestMapping("seld")
    @ResponseBody
    public Object sel(Integer page, Integer limit, String cname){

        String login = MySysUser.loginName();

        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(dropCourseService.seledCourse(cname, login));
    }
    @SysLog("退课")
    @PostMapping("dropcou")
    @ResponseBody
    public String dropcou(Integer cid, Integer scid, String nonce, Integer termId) {
        return commands.command(MySysUser.loginName(),cid,scid,true,nonce,termId);
    }
}
