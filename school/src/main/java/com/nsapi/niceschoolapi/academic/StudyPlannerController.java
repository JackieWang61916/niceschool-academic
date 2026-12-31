package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/academic/planner")
@RequiresRoles(SchoolRoles.STUDENT)
public class StudyPlannerController {
    private final StudyPlanner planner;
    public StudyPlannerController(StudyPlanner planner) { this.planner=planner; }
    @GetMapping public Map<String,Object> page() { return planner.page(MySysUser.loginName()); }
    @PostMapping("/cart") public ResponseEntity save(@RequestBody StudyPlanner.Cart cart) {
        planner.save(MySysUser.loginName(),cart);
        return ResponseEntity.success("已保存选课清单");
    }
    @PostMapping("/preview") public Map<String,Object> preview(@RequestBody StudyPlanner.Request request) {
        return planner.preview(MySysUser.loginName(),request);
    }
    @PostMapping("/submit") @SysLog("提交选课方案")
    public ResponseEntity submit(@RequestBody StudyPlanner.Submit request) {
        return ResponseEntity.success(planner.submit(MySysUser.loginName(),request));
    }
}
