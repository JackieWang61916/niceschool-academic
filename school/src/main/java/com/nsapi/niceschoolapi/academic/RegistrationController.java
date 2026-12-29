package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/academic")
public class RegistrationController {
    private final RegistrationRules rules;
    private final SeatQueue queue;
    private final EnrollmentCommands commands;

    public RegistrationController(RegistrationRules rules,SeatQueue queue, EnrollmentCommands commands) {
        this.rules=rules;
        this.queue=queue;
        this.commands=commands;
    }

    @GetMapping("/rounds")
    @RequiresRoles(SchoolRoles.ADMIN)
    public Map<String,Object> monitor() { return rules.monitor(); }

    @PostMapping("/rounds")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("新增选课轮次")
    public ResponseEntity create(@RequestBody RegistrationRules.Round round) {
        return ResponseEntity.success("已保存选课轮次").setAny("id",rules.create(round));
    }

    @PostMapping("/rounds/switch")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("切换选课轮次")
    public ResponseEntity toggle(@RequestBody RegistrationRules.Toggle toggle) {
        rules.toggle(toggle);
        return ResponseEntity.success("轮次已更新");
    }

    @GetMapping("/waitlist")
    @RequiresRoles(SchoolRoles.STUDENT)
    public Map<String,Object> mine() { return queue.mine(MySysUser.loginName()); }

    @PostMapping("/waitlist")
    @RequiresRoles(SchoolRoles.STUDENT)
    @SysLog("候补排队")
    public ResponseEntity join(@RequestBody SeatQueue.Join request) {
        commands.admit(MySysUser.loginName());
        queue.join(MySysUser.loginName(),request);
        return ResponseEntity.success("已进入候补队列，递补结果会发送到通知中心");
    }

    @PostMapping("/waitlist/cancel")
    @RequiresRoles(SchoolRoles.STUDENT)
    @SysLog("取消候补")
    public ResponseEntity cancel(@RequestBody SeatQueue.Cancel request) {
        queue.cancel(MySysUser.loginName(),request.ticket());
        return ResponseEntity.success("已取消候补");
    }
}
