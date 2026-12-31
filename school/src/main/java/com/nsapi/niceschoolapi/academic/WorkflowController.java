package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.UnauthorizedException;
import org.apache.shiro.authz.annotation.Logical;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/academic/workflows")
@RequiresRoles(value={SchoolRoles.ADMIN,SchoolRoles.TEACHER,SchoolRoles.STUDENT},logical=Logical.OR)
public class WorkflowController {
    private final WorkflowService service;
    private final FlowTemplates templates;
    public WorkflowController(WorkflowService service,FlowTemplates templates) {
        this.service=service; this.templates=templates;
    }
    private String login() { return MySysUser.loginName(); }
    private void requireRole(String role) {
        String name=switch (role) {
            case "admin" -> SchoolRoles.ADMIN;
            case "teacher" -> SchoolRoles.TEACHER;
            case "student" -> SchoolRoles.STUDENT;
            default -> throw new UnauthorizedException();
        };
        SecurityUtils.getSubject().checkRole(name);
    }
    @GetMapping public Map<String,Object> board(@RequestParam String role,@RequestParam(defaultValue="1") int page) {
        requireRole(role);
        return service.page(login(),role,page);
    }
    @GetMapping("/{id}") public Map<String,Object> detail(@PathVariable int id) {
        return service.detail(login(),SecurityUtils.getSubject().hasRole(SchoolRoles.ADMIN),id);
    }
    @PostMapping @SysLog("发起教务事项")
    public ResponseEntity submit(@RequestBody WorkflowActions.Form form) {
        boolean teacher=form.kind()!=null && FlowTemplates.TEACHING.contains(form.kind());
        requireRole(teacher?"teacher":"student");
        return ResponseEntity.success("已提交，进度可在办事大厅查看").setAny("id",service.submit(login(),form,teacher));
    }
    @PostMapping("/decision") @SysLog("处理教务事项")
    public ResponseEntity decision(@RequestBody WorkflowService.Decision input) {
        service.decide(login(),input);
        return ResponseEntity.success("操作已记录");
    }
    @PostMapping("/template") @SysLog("发布审批流程")
    public ResponseEntity publish(@RequestBody FlowTemplates.Definition input) {
        requireRole("admin");
        templates.publish(input,login());
        return ResponseEntity.success("新版本已生效，已有申请继续原流程");
    }
}
