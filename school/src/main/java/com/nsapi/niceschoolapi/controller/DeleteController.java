package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.entity.LayuiResult;
import com.nsapi.niceschoolapi.service.DeleteService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

@Controller
@RequiresRoles(SchoolRoles.ADMIN)
public class DeleteController {
    @Autowired
    private DeleteService deleteService;

    @RequestMapping("/insertDropout")
    public String insertDropout() {
        return PageController.APP;
    }

    @RequiresPermissions("sys:user:lock")
    @SysLog("办理退学")
    @PostMapping("delStudent")
    @ResponseBody
    public LayuiResult<Map> delStudent(String stuid,String drreason,Integer expectedTerm){
        LayuiResult<Map> result = new LayuiResult<>();
        if (drreason == null || drreason.isBlank()) {
            result.setMsg("请输入退学原因");
            return result;
        }
        boolean withdrawn = deleteService.withdrawStudent(stuid, drreason, expectedTerm);
        result.setMsg(withdrawn ? "操作成功" : "没有可退学的学生记录");
        return result;
    }
}
