package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.github.pagehelper.PageInfo;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.entity.EvaluatelistinfoDB;
import com.nsapi.niceschoolapi.service.EvaluatelistService;
import org.apache.commons.lang3.StringUtils;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.Logical;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@Controller
@RequestMapping("appraise")
public class EvaluatelistController {
    private final EvaluatelistService evaluations;

    public EvaluatelistController(EvaluatelistService evaluations) {
        this.evaluations = evaluations;
    }

    @GetMapping("addevlist")
    @RequiresRoles(value = {SchoolRoles.STUDENT, SchoolRoles.ADMIN}, logical = Logical.OR)
    public String addevaluatelists() {
        return PageController.APP;
    }

    @GetMapping("evlistscontrol")
    @RequiresRoles(SchoolRoles.ADMIN)
    public String evlistcontrol() {
        return PageController.APP;
    }

    @PostMapping("addingevaluatelists")
    @RequiresRoles(value = {SchoolRoles.STUDENT, SchoolRoles.ADMIN}, logical = Logical.OR)
    @ResponseBody
    public boolean addingEvaluatelists(EvaluatelistinfoDB evaluation) {
        if (!SecurityUtils.getSubject().hasRole(SchoolRoles.ADMIN)) {
            evaluation.setEauthor(MySysUser.loginName());
        }
        return valid(evaluation) && evaluations.addEvaluatelists(evaluation) == 1;
    }

    @RequestMapping(value = "findallevaluatelists", method = {RequestMethod.GET, RequestMethod.POST})
    @RequiresRoles(SchoolRoles.ADMIN)
    @ResponseBody
    public Map<String, Object> findAll(EvaluatelistinfoDB filter,
                                       @RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "10") int limit) {
        PageHelperFacade.startPage(Math.max(page, 1), Math.max(limit, 1));
        PageInfo<EvaluatelistinfoDB> result = new PageInfo<>(evaluations.findAllEvaluatelists(filter));
        Map<String, Object> data = new HashMap<>();
        data.put("code", 0);
        data.put("msg", "");
        data.put("count", result.getTotal());
        data.put("data", result.getList());
        return data;
    }

    @PostMapping("deleteevaluatelists")
    @RequiresRoles(SchoolRoles.ADMIN)
    @ResponseBody
    public boolean deleteEvaluatelists(@RequestParam("eid") int eid) {
        return evaluations.deleteEvaluatelists(eid) == 1;
    }

    @PostMapping("editingevaluatelists")
    @RequiresRoles(SchoolRoles.ADMIN)
    @ResponseBody
    public boolean editEvaluatelists(EvaluatelistinfoDB evaluation) {
        return evaluation.getEid() != null && valid(evaluation) && evaluations.editEvaluatelists(evaluation) == 1;
    }

    private boolean valid(EvaluatelistinfoDB evaluation) {
        return StringUtils.isNotBlank(evaluation.getEtitle()) && StringUtils.isNotBlank(evaluation.getEcontent())
                && StringUtils.isNotBlank(evaluation.getEauthor()) && evaluation.getEauthor().length() <= 100;
    }
}
