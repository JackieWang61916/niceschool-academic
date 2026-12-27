package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.github.pagehelper.PageInfo;
import com.nsapi.niceschoolapi.entity.LayuiResult;
import com.nsapi.niceschoolapi.entity.SelAllExamVO;
import com.nsapi.niceschoolapi.service.SelAllExamService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;
import java.util.Map;

@Controller
@RequiresRoles(SchoolRoles.ADMIN)
public class SelStuAllExamController {
    @Autowired
    private SelAllExamService selAllExamService;
    @RequestMapping("/selStuAllExam")
    public String selStuAllExam() {
        return PageController.APP;
    }
    @RequestMapping("/selAllExam")
    @ResponseBody
    public LayuiResult<Map> selAllExam(SelAllExamVO selAllExamVO, Integer page, Integer limit){
        PageHelperFacade.startPage(page, limit);
        List<Map> exam = selAllExamService.selAllExam(selAllExamVO);
        PageInfo pageInfo = new PageInfo(exam);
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
