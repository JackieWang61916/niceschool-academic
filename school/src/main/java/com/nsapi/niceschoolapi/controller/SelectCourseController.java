package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.academic.EnrollmentCommands;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.github.pagehelper.PageInfo;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.entity.CourseTypeDB;
import com.nsapi.niceschoolapi.entity.SelectCourseVo;
import com.nsapi.niceschoolapi.service.SelectCourseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.HashMap;
import java.util.List;
import java.util.Map;


@Controller
@RequiresRoles(SchoolRoles.STUDENT)
@RequestMapping("course")
public class SelectCourseController {
    @Autowired
    private EnrollmentCommands commands;

    @Autowired
    private SelectCourseService selectCourseService;
    @RequestMapping("sel")
    public String sel() {
        return PageController.APP;
    }
    //查询开设课程
    @RequestMapping("selectCourse")
    @ResponseBody
    public Object index(Integer page, Integer limit, SelectCourseVo selectCourseVo){
        selectCourseVo.setStuid(MySysUser.loginName());
        PageHelperFacade.startPage(page, limit);
        List<SelectCourseVo> listAll = selectCourseService.sel(selectCourseVo);
        PageInfo pageInfo = new PageInfo(listAll);
        Map<String, Object> tableData = new HashMap<String, Object>();
        tableData.put("code", 0);
        //tableData.put("msg", "");
        //将全部数据的条数作为count传给前台（一共多少条）
        tableData.put("count", pageInfo.getTotal());
        //将分页后的数据返回（每页要显示的数据）
        tableData.put("data", pageInfo.getList());
        return tableData;
    }

    @ResponseBody
    @RequestMapping("seltype")
    public Map<String, Object> selType() {
        List<CourseTypeDB> types = selectCourseService.selType();
        Map<String, Object> response = new HashMap<>();
        response.put("code", 0);
        response.put("data", types);
        return response;
    }

    @ResponseBody
    @SysLog("选课")
    @PostMapping("selcourse")
    public String selcourse(Integer cid, Integer tcid, String nonce, Integer termId) {
        return commands.command(MySysUser.loginName(),cid,tcid,false,nonce,termId);
    }
}
