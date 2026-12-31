package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.Logical;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/academic/allocation")
public class BallotController {
    private final BallotService service;
    public BallotController(BallotService service) { this.service=service; }
    @GetMapping @RequiresRoles(value={SchoolRoles.ADMIN,SchoolRoles.STUDENT},logical=Logical.OR)
    public Map<String,Object> page() {
        return service.page(MySysUser.loginName(),SecurityUtils.getSubject().hasRole(SchoolRoles.ADMIN));
    }
    @PostMapping @RequiresRoles(SchoolRoles.ADMIN) @SysLog("创建志愿轮次")
    public ResponseEntity create(@RequestBody BallotService.Create input) {
        return ResponseEntity.success("已开放志愿填报").setAny("id",service.create(input,MySysUser.loginName()));
    }
    @PostMapping("/action") @RequiresRoles(SchoolRoles.ADMIN) @SysLog("志愿分配管理")
    public ResponseEntity action(@RequestBody BallotService.Action input) {
        service.act(input,MySysUser.loginName());
        return ResponseEntity.success("轮次已更新");
    }
    @PostMapping("/vote") @RequiresRoles(SchoolRoles.STUDENT) @SysLog("提交选课志愿")
    public ResponseEntity vote(@RequestBody BallotService.Vote input) {
        service.vote(MySysUser.loginName(),input);
        return ResponseEntity.success("志愿已保存");
    }
}
