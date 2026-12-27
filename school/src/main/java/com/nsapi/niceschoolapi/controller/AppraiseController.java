package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.github.pagehelper.PageInfo;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.entity.EvaluateListDB;
import com.nsapi.niceschoolapi.service.AppraiseService;
import org.apache.shiro.authz.annotation.Logical;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("appraise")
public class AppraiseController {
    private final AppraiseService appraiseService;

    public AppraiseController(AppraiseService appraiseService) {
        this.appraiseService = appraiseService;
    }

    @GetMapping("seltch")
    @RequiresRoles(SchoolRoles.STUDENT)
    public String seltch() {
        return PageController.APP;
    }

    @GetMapping("evlistcontrol")
    @RequiresRoles(SchoolRoles.ADMIN)
    public String evListControl() {
        return PageController.APP;
    }

    @SysLog("新增教评题目")
    @PostMapping("addoneev")
    @RequiresRoles(SchoolRoles.ADMIN)
    @ResponseBody
    public boolean addOneEv(EvaluateListDB question) {
        return appraiseService.addOneEv(question) == 1;
    }

    @SysLog("删除教评题目")
    @PostMapping("deleteoneev")
    @RequiresRoles(SchoolRoles.ADMIN)
    @ResponseBody
    public boolean deleteOneEv(@RequestParam("elid") int elid) {
        return appraiseService.deleteOneEv(elid) == 1;
    }

    @SysLog("修改教评题目")
    @PostMapping("editoneev")
    @RequiresRoles(SchoolRoles.ADMIN)
    @ResponseBody
    public boolean editOneEv(EvaluateListDB question) {
        return appraiseService.editOneEv(question) == 1;
    }

    @RequestMapping(value = "findalltch", method = {RequestMethod.GET, RequestMethod.POST})
    @RequiresRoles(SchoolRoles.STUDENT)
    @ResponseBody
    public Map<String, Object> findalltch() {
        return tableData(appraiseService.findAllTch(MySysUser.loginName()));
    }

    @RequestMapping(value = "findalltm", method = {RequestMethod.GET, RequestMethod.POST})
    @RequiresRoles(value = {SchoolRoles.ADMIN, SchoolRoles.STUDENT}, logical = Logical.OR)
    @ResponseBody
    public Map<String, Object> findalltm(@RequestParam(value = "page", required = false) Integer page,
                                        @RequestParam(value = "limit", required = false) Integer limit) {
        if (page != null && limit != null) {
            PageHelperFacade.startPage(Math.max(1, page), Math.max(1, limit));
        }
        return tableData(appraiseService.findAllTM());
    }

    @RequestMapping(value = "selonestate", method = {RequestMethod.GET, RequestMethod.POST})
    @RequiresRoles(SchoolRoles.STUDENT)
    @ResponseBody
    public boolean selOneState(@RequestParam("tchid") String tchid) {
        return appraiseService.alreadyEvaluated(MySysUser.loginName(), tchid);
    }

    @PostMapping("addoneappraise")
    @RequiresRoles(SchoolRoles.STUDENT)
    @ResponseBody
    public boolean addOneAppraise(@RequestParam("tchid") String tchid, @RequestParam("erexam") int score,
                                  @RequestParam(required=false) Integer termId) {
        return appraiseService.submit(MySysUser.loginName(), tchid, score,termId);
    }

    private Map<String, Object> tableData(List<?> rows) {
        PageInfo<?> page = new PageInfo<>(rows);
        Map<String, Object> data = new HashMap<>();
        data.put("code", 0);
        data.put("msg", "");
        data.put("count", page.getTotal());
        data.put("data", page.getList());
        return data;
    }
}
