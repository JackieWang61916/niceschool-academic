package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.RequestParam;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.entity.*;
import com.nsapi.niceschoolapi.service.AddStudentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Date;

@Controller
@RequiresRoles(SchoolRoles.ADMIN)

//使用它标记的类就是一个SpringMVC Controller 对象。分发处理器将会扫描使用了该注解的类的方法
public class AddStudentController {
    @Autowired
    private AddStudentService addStudentService;

    @RequiresPermissions("sys:user:add")
    @RequestMapping("/addStudentPage")
    public String selPolitics() {
        return PageController.APP;
    }

    @RequiresPermissions("sys:user:add")
    @SysLog("新增学生")
    @PostMapping("addStudent")
    @ResponseBody
    public ResponseEntity addStudent(StudentVO student, @RequestParam String initialPassword,
                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @RequestParam Date birthday,
                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @RequestParam Date tertime) {
        student.setSbirthday(birthday);
        student.setEntertime(tertime);
        try {
            String login = addStudentService.register(student, initialPassword);
            return ResponseEntity.success("建档成功，登录账号为" + login);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.failure(ex.getMessage());
        }
    }
}
