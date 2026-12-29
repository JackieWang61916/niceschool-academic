package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/academic/sections")
@RequiresRoles(SchoolRoles.ADMIN)
public class TeachingController {
    private final TeachingPlan plan;
    public TeachingController(TeachingPlan plan) { this.plan=plan; }

    @GetMapping
    public Map<String,Object> board() { return plan.board(); }

    @PostMapping
    @SysLog("新建教学任务")
    public ResponseEntity create(@RequestBody TeachingPlan.Request input) {
        return ResponseEntity.success("教学任务已创建，排课发布后学生可选").setAny("id",plan.create(input));
    }

    @PostMapping("/place")
    @SysLog("发布教学安排")
    public ResponseEntity place(@RequestBody List<TeachingPlan.Placement> items) {
        plan.place(items);
        return ResponseEntity.success("已发布 "+items.size()+" 个教学班");
    }

    @PostMapping("/room")
    @SysLog("维护教学资源")
    public ResponseEntity room(@RequestBody TeachingPlan.Room room) {
        plan.room(room);
        return ResponseEntity.success("教室资源已保存");
    }

    @PostMapping("/withdraw")
    @SysLog("撤销教学任务")
    public ResponseEntity withdraw(@RequestBody TeachingPlan.Withdrawal input) {
        plan.withdraw(input);
        return ResponseEntity.success("教学任务已撤销");
    }
}
