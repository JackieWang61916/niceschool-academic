package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.RequestParam;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.entity.TeacherDB;
import com.nsapi.niceschoolapi.service.AddTeacherService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Date;

@Controller
@RequiresRoles(SchoolRoles.ADMIN)
public class AddTeacherController {
    @Autowired
    private AddTeacherService addTeacherService;

    @RequiresPermissions("sys:user:add")
    @RequestMapping("/addTeacherPage")
    public String addTeacherPage() {
        return PageController.APP;
    }

    @RequiresPermissions("sys:user:add")
    @SysLog("新增教师")
    @PostMapping("addTeacher")
    @ResponseBody
    public ResponseEntity addTeacher(TeacherDB teacher, @RequestParam String initialPassword,
                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @RequestParam Date birthday,
                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @RequestParam Date tertime) {
        teacher.setTbirthday(birthday);
        teacher.setEntertime(tertime);
        try {
            String login = addTeacherService.register(teacher, initialPassword);
            return ResponseEntity.success("建档成功，登录账号为" + login);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.failure(ex.getMessage());
        }
    }
}
