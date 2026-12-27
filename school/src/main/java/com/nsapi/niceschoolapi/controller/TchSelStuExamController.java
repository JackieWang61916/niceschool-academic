package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.github.pagehelper.PageInfo;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.entity.LayuiResult;
import com.nsapi.niceschoolapi.entity.TchSelStuExamVO;
import com.nsapi.niceschoolapi.service.TchSelStuExamService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;
import java.util.Map;

@Controller
@RequiresRoles(SchoolRoles.TEACHER)
public class TchSelStuExamController {
    @Autowired
    private TchSelStuExamService tchSelStuExamService;

    @RequestMapping("/tchSelExam")
    public String tchSelExam() {
        return PageController.APP;
    }

    @RequestMapping("/tchSelStuExam")
    @ResponseBody
    public LayuiResult<Map> tchSelStuExam(TchSelStuExamVO tchSelStuExamVO, Integer page, Integer limit){
        PageHelperFacade.startPage(page, limit);
        String tid=MySysUser.loginName();
        tchSelStuExamVO.setTeacherLogin(tid);
        List<Map> listAll = tchSelStuExamService.tchSelStuExam(tchSelStuExamVO);
        PageInfo pageInfo = new PageInfo(listAll);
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
