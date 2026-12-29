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
public class CurriculumController {
    private final Academics data;
    private final CurriculumService plans;
    private final CreditLedger ledger;

    public CurriculumController(Academics data, CurriculumService plans, CreditLedger ledger) {
        this.data=data;
        this.plans=plans;
        this.ledger=ledger;
    }

    @GetMapping("/programs")
    @RequiresRoles(SchoolRoles.ADMIN)
    public Map<String,Object> list() {
        return Map.of("plans",plans.list(),"cohorts",data.cohorts(),"courses",data.courses());
    }

    @GetMapping("/programs/{id}")
    @RequiresRoles(SchoolRoles.ADMIN)
    public CurriculumService.Detail detail(@PathVariable int id) { return plans.detail(id); }

    @PostMapping("/programs")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("提交培养方案")
    public ResponseEntity create(@RequestBody CurriculumService.Draft draft) {
        return ResponseEntity.success("方案已提交审核").setAny("id",plans.create(draft, MySysUser.loginName()));
    }

    @PostMapping("/programs/review")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("审核培养方案")
    public ResponseEntity review(@RequestBody CurriculumService.Decision decision) {
        plans.decide(decision,MySysUser.loginName());
        return ResponseEntity.success(decision.approve()?"培养方案已发布":"方案已退回");
    }

    @PostMapping("/programs/bind")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("调整学生培养方案")
    public ResponseEntity bind(@RequestBody CurriculumService.Binding binding) {
        plans.bind(binding, MySysUser.loginName());
        return ResponseEntity.success("学生培养方案已更新");
    }

    @GetMapping("/progress")
    @RequiresRoles(SchoolRoles.STUDENT)
    public CreditLedger.Progress progress() {
        return ledger.progress(data.student(MySysUser.loginName()));
    }
}
